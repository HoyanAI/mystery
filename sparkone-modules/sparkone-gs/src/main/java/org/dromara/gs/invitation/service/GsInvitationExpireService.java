package org.dromara.gs.invitation.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.invitation.GsInvitationStatus;
import org.dromara.gs.invitation.domain.GsInvitation;
import org.dromara.gs.invitation.mapper.GsInvitationMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 邀请过期：已发出且过了过期时间的邀请转为已过期。
 * 忽略租户只读查出 (租户, 邀请)，再逐租户切换上下文、一个租户一个事务地条件更新。
 * 定时任务与开发环境的手工触发接口共用本服务
 *
 * @author jin
 */
@Slf4j
@Service
public class GsInvitationExpireService {

    /** 单次最多处理的邀请数，剩余的留给下一轮 */
    static final int BATCH_LIMIT = 2000;

    private final GsInvitationMapper invitationMapper;
    private final GsInvitationService invitationService;
    private final TransactionTemplate tx;

    public GsInvitationExpireService(GsInvitationMapper invitationMapper, GsInvitationService invitationService,
                                     PlatformTransactionManager transactionManager) {
        this.invitationMapper = invitationMapper;
        this.invitationService = invitationService;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * 处理所有租户到期的邀请
     *
     * @return 转为已过期的邀请数
     */
    public int expireDue() {
        Date now = new Date();
        Supplier<List<GsInvitation>> query = () -> invitationMapper.selectList(new LambdaQueryWrapper<GsInvitation>()
            .select(GsInvitation::getTenantId, GsInvitation::getInvitationId)
            .eq(GsInvitation::getStatus, GsInvitationStatus.SENT)
            .lt(GsInvitation::getExpireTime, now)
            .orderByAsc(GsInvitation::getExpireTime)
            .last("limit " + BATCH_LIMIT));
        List<GsInvitation> found = TenantHelper.ignore(query);
        Map<String, List<Long>> byTenant = new LinkedHashMap<>();
        for (GsInvitation inv : found) {
            byTenant.computeIfAbsent(inv.getTenantId(), k -> new ArrayList<>()).add(inv.getInvitationId());
        }
        int total = 0;
        for (Map.Entry<String, List<Long>> e : byTenant.entrySet()) {
            try {
                Integer n = TenantHelper.dynamic(e.getKey(), () -> tx.execute(s -> expireInTenant(e.getValue(), now)));
                total += n == null ? 0 : n;
            } catch (Exception ex) {
                log.error("租户 {} 邀请过期处理失败", e.getKey(), ex);
            }
        }
        return total;
    }

    private int expireInTenant(List<Long> ids, Date now) {
        // 在租户上下文里重新读取，状态与过期时间以此刻为准
        List<GsInvitation> due = invitationMapper.selectList(new LambdaQueryWrapper<GsInvitation>()
            .in(GsInvitation::getInvitationId, ids)
            .eq(GsInvitation::getStatus, GsInvitationStatus.SENT)
            .lt(GsInvitation::getExpireTime, now));
        int n = 0;
        for (GsInvitation inv : due) {
            if (invitationService.transit(inv, GsInvitationStatus.EXPIRED, "邀请过期")) {
                n++;
            }
        }
        return n;
    }
}
