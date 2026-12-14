package org.dromara.gs.invitation.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.dromara.common.mybatis.core.mapper.BaseMapperPlus;
import org.dromara.gs.invitation.domain.GsAdmission;

/**
 * GsAdmission Mapper。租户级表，租户条件由框架自动加
 *
 * @author jin
 */
public interface GsAdmissionMapper extends BaseMapperPlus<GsAdmission, GsAdmission> {

    /**
     * 对 (轮次, 访问员) 加事务级咨询锁，串行化同一人同一轮的准入标记，避免并发插入撞唯一索引让事务作废。必须在事务内调用
     */
    @Select("select 1 from (select pg_advisory_xact_lock(hashtext(#{key}))) t")
    Integer lockKey(@Param("key") String key);
}
