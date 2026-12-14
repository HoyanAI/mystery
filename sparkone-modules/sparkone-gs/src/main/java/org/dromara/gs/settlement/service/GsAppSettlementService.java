package org.dromara.gs.settlement.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.dromara.gs.common.VisitorScope;
import org.dromara.gs.review.domain.GsSettlementItem;
import org.dromara.gs.review.mapper.GsSettlementItemMapper;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.settlement.domain.vo.GsAppSettlementVo;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.system.domain.SysTenant;
import org.dromara.system.mapper.SysTenantMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 访问员端：本人在所有租户的结算。访问员没有租户，条目查询必须经 {@link VisitorScope} 带上本人条件；
 * 门店与轮次名称只按本人条目引用到的编号批量查，且在跨租户范围里只做这一次查询；品牌名来自已排除租户过滤的 sys_tenant
 *
 * @author jin
 */
@Service
public class GsAppSettlementService {

    /** 最多返回的条目数 */
    static final int LIMIT = 500;

    private final GsSettlementItemMapper itemMapper;
    private final GsTaskMapper taskMapper;
    private final GsRoundMapper roundMapper;
    private final SysTenantMapper tenantMapper;

    public GsAppSettlementService(GsSettlementItemMapper itemMapper, GsTaskMapper taskMapper,
                                  GsRoundMapper roundMapper, SysTenantMapper tenantMapper) {
        this.itemMapper = itemMapper;
        this.taskMapper = taskMapper;
        this.roundMapper = roundMapper;
        this.tenantMapper = tenantMapper;
    }

    public GsAppSettlementVo mine() {
        Long visitorId = VisitorScope.requireVisitorId();
        GsAppSettlementVo vo = new GsAppSettlementVo();
        // 金额合计覆盖全部条目，不受条数上限影响
        for (Map<String, Object> m : VisitorScope.crossTenant(() -> itemMapper.totalsOfVisitor(visitorId))) {
            BigDecimal total = ((BigDecimal) m.get("total")).setScale(2);
            if ("pending".equals(m.get("status"))) {
                vo.setPendingTotal(total);
            } else if ("exported".equals(m.get("status"))) {
                vo.setExportedTotal(total);
            }
        }
        List<GsSettlementItem> items = VisitorScope.listOwned(itemMapper, new LambdaQueryWrapper<GsSettlementItem>()
            .orderByDesc(GsSettlementItem::getItemId).last("limit " + LIMIT), GsSettlementItem::getVisitorId);
        if (items.isEmpty()) {
            return vo;
        }
        Set<Long> taskIds = items.stream().map(GsSettlementItem::getTaskId).collect(Collectors.toSet());
        Set<Long> roundIds = items.stream().map(GsSettlementItem::getRoundId).collect(Collectors.toSet());
        Set<String> tenantIds = items.stream().map(GsSettlementItem::getTenantId).collect(Collectors.toSet());
        Map<Long, GsTask> tasks = VisitorScope.crossTenant(() -> taskMapper.selectList(new LambdaQueryWrapper<GsTask>()
                .select(GsTask::getTaskId, GsTask::getStoreName).in(GsTask::getTaskId, taskIds)))
            .stream().collect(Collectors.toMap(GsTask::getTaskId, Function.identity()));
        Map<Long, GsRound> rounds = VisitorScope.crossTenant(() -> roundMapper.selectList(new LambdaQueryWrapper<GsRound>()
                .select(GsRound::getRoundId, GsRound::getRoundName).in(GsRound::getRoundId, roundIds)))
            .stream().collect(Collectors.toMap(GsRound::getRoundId, Function.identity()));
        Map<String, String> brands = new HashMap<>();
        for (SysTenant t : tenantMapper.selectList(new LambdaQueryWrapper<SysTenant>()
            .select(SysTenant::getTenantId, SysTenant::getCompanyName).in(SysTenant::getTenantId, tenantIds))) {
            brands.put(t.getTenantId(), t.getCompanyName() == null ? "" : t.getCompanyName());
        }
        for (GsSettlementItem i : items) {
            GsAppSettlementVo.Row row = new GsAppSettlementVo.Row();
            row.setItemId(i.getItemId());
            row.setBrandName(brands.get(i.getTenantId()));
            GsTask t = tasks.get(i.getTaskId());
            row.setStoreName(t == null ? null : t.getStoreName());
            GsRound r = rounds.get(i.getRoundId());
            row.setRoundName(r == null ? null : r.getRoundName());
            row.setAmount(i.getAmount());
            row.setKind(i.getKind());
            row.setStatus(i.getStatus());
            row.setReason(i.getReason());
            row.setExportedTime(i.getExportedTime());
            row.setCreateTime(i.getCreateTime());
            vo.getItems().add(row);
        }
        return vo;
    }
}
