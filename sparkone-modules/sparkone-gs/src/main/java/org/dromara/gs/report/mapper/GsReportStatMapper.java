package org.dromara.gs.report.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 报告汇总的聚合查询。都在数据库里聚合：每个任务取最新报告版本（distinct on），按分组表达式统计。
 * <p>
 * 租户条件：框架的租户拦截器会自动加；SQL 里仍显式写了 {@code tenant_id = #{tenantId}}（调用方传品牌租户编号），
 * 两者叠加无副作用，这样即使拦截器因没有租户上下文而放行，也不会跨租户统计。
 * {@code keyExpr}、{@code labelExpr}、{@code regionExpr}、{@code codeExpr}、{@code groupBy} 只来自
 * {@code GsReportService} 里按维度写死的白名单表达式，不接收任何用户输入。
 *
 * @author jin
 */
public interface GsReportStatMapper {

    /**
     * 汇总：未取消的任务按分组统计任务数、放行数、已放行最新版本总分平均、合格数。
     * 返回列：k、label、region、store_code、task_count、released_count、avg_total、pass_count
     *
     * @param storeIds 门店范围，null 表示不限（员工）
     */
    @Select("<script>"
        + "select ${keyExpr} as k, ${labelExpr} as label, ${regionExpr} as region, ${codeExpr} as store_code,"
        + " count(*) as task_count,"
        + " count(*) filter (where t.status = 'released') as released_count,"
        + " avg(rv.total) filter (where t.status = 'released') as avg_total,"
        + " count(*) filter (where t.status = 'released' and rv.total >= #{passLine}) as pass_count"
        + " from gs_task t"
        + " left join (select distinct on (v.task_id) v.task_id, v.total from gs_report_version v"
        + "   where v.tenant_id = #{tenantId}"
        + "   and v.task_id in (select x.task_id from gs_task x where x.tenant_id = #{tenantId} and x.round_id = #{roundId})"
        + "   order by v.task_id, v.version_no desc) rv on rv.task_id = t.task_id"
        + " where t.tenant_id = #{tenantId} and t.round_id = #{roundId} and t.status != 'cancelled'"
        + "<if test='storeIds != null'> and t.store_id in"
        + " <foreach collection='storeIds' item='sid' open='(' separator=',' close=')'>#{sid}</foreach></if>"
        + "<if test='groupBy != null'> group by ${groupBy}</if>"
        + "</script>")
    List<Map<String, Object>> summary(@Param("tenantId") String tenantId, @Param("roundId") Long roundId,
                                      @Param("passLine") BigDecimal passLine, @Param("storeIds") Collection<Long> storeIds,
                                      @Param("keyExpr") String keyExpr, @Param("labelExpr") String labelExpr,
                                      @Param("regionExpr") String regionExpr, @Param("codeExpr") String codeExpr,
                                      @Param("groupBy") String groupBy);

    /**
     * 某个模块在已放行任务最新报告版本里的平均分；没有数据返回 null
     */
    @Select("<script>"
        + "select avg((rv.module_scores ->> #{moduleKey})::numeric) as avg_score"
        + " from gs_task t"
        + " join (select distinct on (v.task_id) v.task_id, v.module_scores from gs_report_version v"
        + "   where v.tenant_id = #{tenantId}"
        + "   and v.task_id in (select x.task_id from gs_task x where x.tenant_id = #{tenantId} and x.round_id = #{roundId})"
        + "   order by v.task_id, v.version_no desc) rv on rv.task_id = t.task_id"
        + " where t.tenant_id = #{tenantId} and t.round_id = #{roundId} and t.status = 'released'"
        + "<if test='storeIds != null'> and t.store_id in"
        + " <foreach collection='storeIds' item='sid' open='(' separator=',' close=')'>#{sid}</foreach></if>"
        + "</script>")
    BigDecimal moduleAverage(@Param("tenantId") String tenantId, @Param("roundId") Long roundId,
                             @Param("storeIds") Collection<Long> storeIds, @Param("moduleKey") String moduleKey);
}
