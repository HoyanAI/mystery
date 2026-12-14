package org.dromara.gs.audit.mapper;

import org.dromara.common.mybatis.core.mapper.BaseMapperPlus;
import org.dromara.gs.audit.domain.GsAuditLog;

/**
 * 审计日志 Mapper。租户级表，租户条件由框架自动加
 *
 * @author jin
 */
public interface GsAuditLogMapper extends BaseMapperPlus<GsAuditLog, GsAuditLog> {
}
