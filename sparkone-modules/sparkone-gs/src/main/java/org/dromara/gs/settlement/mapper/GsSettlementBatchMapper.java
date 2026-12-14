package org.dromara.gs.settlement.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.dromara.common.mybatis.core.mapper.BaseMapperPlus;
import org.dromara.gs.settlement.domain.GsSettlementBatch;

/**
 * 工资表批次 Mapper。租户级表，租户条件由框架自动加，手写 SQL 里仍显式带租户条件
 *
 * @author jin
 */
public interface GsSettlementBatchMapper extends BaseMapperPlus<GsSettlementBatch, GsSettlementBatch> {

    /** 事务级咨询锁：串行化同一租户的批次生成（同一条目只进一个批次、批次号序号不冲突），事务结束自动释放 */
    @Select("select 1 from (select pg_advisory_xact_lock(hashtext(#{key}))) t")
    Integer lock(@Param("key") String key);

    /** 当天最大的批次号（按长度再按字典序，序号超过 3 位也正确） */
    @Select("select batch_no from gs_settlement_batch where tenant_id = #{tenantId} and batch_no like #{prefix} || '%'"
        + " order by length(batch_no) desc, batch_no desc limit 1")
    String lastBatchNo(@Param("tenantId") String tenantId, @Param("prefix") String prefix);
}
