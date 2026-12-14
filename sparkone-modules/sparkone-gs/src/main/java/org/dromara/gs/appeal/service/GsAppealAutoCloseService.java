package org.dromara.gs.appeal.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.appeal.GsAppealStatus;
import org.dromara.gs.appeal.domain.GsAppeal;
import org.dromara.gs.appeal.mapper.GsAppealMapper;
import org.dromara.gs.audit.domain.GsAuditLog;
import org.dromara.gs.audit.mapper.GsAuditLogMapper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 自动结案：裁定时间早于截止点且仍为已驳回、已改分的工单，按当前状态条件更新为已关闭并写审计（操作人为空）。
 * 跨租户扫描，逐租户逐条在独立事务里处理，单条异常不影响其他
 *
 * @author jin
 */
@Slf4j
@Service
public class GsAppealAutoCloseService {

    public static final String REASON = "裁定后 7 天未确认，系统自动结案";
    private static final int BATCH = 500;

    private final GsAppealMapper appealMapper;
    private final GsAuditLogMapper auditLogMapper;
    private final TransactionTemplate tx;

    public GsAppealAutoCloseService(GsAppealMapper appealMapper, GsAuditLogMapper auditLogMapper,
                                    PlatformTransactionManager transactionManager) {
        this.appealMapper = appealMapper;
        this.auditLogMapper = auditLogMapper;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /**
     * @param days 裁定超过多少天算超时（默认 7）
     * @return 自动关闭的条数
     */
    public int closeStale(int days) {
        Date cutoff = new Date(System.currentTimeMillis() - days * 24L * 3600 * 1000);
        List<GsAppeal> found = TenantHelper.ignore(() -> appealMapper.selectList(new LambdaQueryWrapper<GsAppeal>()
            .select(GsAppeal::getTenantId, GsAppeal::getAppealId, GsAppeal::getStatus)
            .in(GsAppeal::getStatus, Set.of(GsAppealStatus.REJECTED, GsAppealStatus.ADJUSTED))
            .le(GsAppeal::getDecidedTime, cutoff).orderByAsc(GsAppeal::getDecidedTime).last("limit " + BATCH)));
        int total = 0;
        for (GsAppeal a : found) {
            try {
                Integer n = TenantHelper.dynamic(a.getTenantId(), () -> tx.execute(s -> closeOne(a)));
                total += n == null ? 0 : n;
            } catch (Exception e) {
                log.warn("申诉 {} 自动结案失败：{}", a.getAppealId(), e.getMessage());
            }
        }
        return total;
    }

    private int closeOne(GsAppeal a) {
        Date now = new Date();
        int rows = appealMapper.update(null, new LambdaUpdateWrapper<GsAppeal>()
            .eq(GsAppeal::getAppealId, a.getAppealId()).eq(GsAppeal::getStatus, a.getStatus())
            .set(GsAppeal::getStatus, GsAppealStatus.CLOSED).set(GsAppeal::getCloseReason, REASON)
            .set(GsAppeal::getClosedTime, now));
        if (rows == 0) {
            return 0;
        }
        GsAuditLog l = new GsAuditLog();
        l.setBizType(GsAuditLogService.BIZ_APPEAL);
        l.setBizId(a.getAppealId());
        l.setAction("auto_close");
        l.setBeforeValue(QuestionnaireJson.write(Map.of("status", a.getStatus())));
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", GsAppealStatus.CLOSED);
        l.setAfterValue(QuestionnaireJson.write(after));
        l.setReason(REASON);
        l.setOperTime(now);
        auditLogMapper.insert(l);
        return 1;
    }
}
