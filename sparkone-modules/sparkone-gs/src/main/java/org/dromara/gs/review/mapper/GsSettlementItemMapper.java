package org.dromara.gs.review.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.dromara.common.mybatis.core.mapper.BaseMapperPlus;
import org.dromara.gs.review.domain.GsSettlementItem;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * GsSettlementItem Mapper。租户级表，租户条件由框架自动加；手写 SQL 里仍显式带租户条件
 *
 * @author jin
 */
public interface GsSettlementItemMapper extends BaseMapperPlus<GsSettlementItem, GsSettlementItem> {

    /**
     * 把待结算条目转为已出表并写入批次。带 {@code status = 'pending'} 条件：并发的另一个请求会在行锁上等待，
     * 醒来后条件不再成立，同一条目只会进一个批次。roundId 为空表示不限轮次
     *
     * @return 实际转换的行数
     */
    @Update("<script>"
        + "update gs_settlement_item set status = 'exported', batch_id = #{batchId}, exported_time = #{now}, update_time = #{now}"
        + " where tenant_id = #{tenantId} and status = 'pending'"
        + "<if test='roundId != null'> and round_id = #{roundId}</if>"
        + "</script>")
    int markExported(@Param("tenantId") String tenantId, @Param("roundId") Long roundId,
                     @Param("batchId") Long batchId, @Param("now") Date now);

    /** 待结算条目的汇总：item_count、visitor_count、total_amount。roundId 为空表示不限轮次 */
    @Select("<script>"
        + "select count(*) as item_count, count(distinct visitor_id) as visitor_count,"
        + " coalesce(sum(amount), 0) as total_amount"
        + " from gs_settlement_item where tenant_id = #{tenantId} and status = 'pending'"
        + "<if test='roundId != null'> and round_id = #{roundId}</if>"
        + "</script>")
    Map<String, Object> pendingSummary(@Param("tenantId") String tenantId, @Param("roundId") Long roundId);

    /** 访问员本人各状态的金额合计：status、total。调用方必须在 VisitorScope.crossTenant 里调用，只按本人编号汇总 */
    @Select("select status, coalesce(sum(amount), 0) as total from gs_settlement_item"
        + " where visitor_id = #{visitorId} group by status")
    List<Map<String, Object>> totalsOfVisitor(@Param("visitorId") Long visitorId);
}
