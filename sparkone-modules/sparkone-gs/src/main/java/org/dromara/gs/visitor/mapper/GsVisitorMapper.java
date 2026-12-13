package org.dromara.gs.visitor.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.dromara.common.mybatis.core.mapper.BaseMapperPlus;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.domain.vo.GsVisitorVo;

/**
 * 访问员 Mapper。gs_visitor 是平台级表，不带租户条件
 *
 * @author jin
 */
public interface GsVisitorMapper extends BaseMapperPlus<GsVisitor, GsVisitorVo> {

    /**
     * 对身份证号哈希加事务级咨询锁，串行化同一身份证号的提交认证与拉黑，事务结束自动释放。必须在事务内调用
     */
    @Select("select 1 from (select pg_advisory_xact_lock(hashtext(#{hash}))) t")
    Integer lockIdCardHash(@Param("hash") String hash);
}
