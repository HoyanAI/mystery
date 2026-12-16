package org.dromara.gs.task.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.dromara.common.mybatis.core.mapper.BaseMapperPlus;
import org.dromara.gs.task.domain.GsTask;

/**
 * GsTask Mapper。租户级表，租户条件由框架自动加
 *
 * @author jin
 */
public interface GsTaskMapper extends BaseMapperPlus<GsTask, GsTask> {

    /**
     * 串行化同一品牌、项目、访问员的承接确认。两参数锁空间独立于准入的一参数锁。
     * 必须在事务内、准入锁和任务行锁之前调用。
     */
    @Select("select 1 from (select pg_advisory_xact_lock(hashtext('gs_assignment'), hashtext(#{key}))) t")
    Integer lockProjectAssignment(@Param("key") String key);
}
