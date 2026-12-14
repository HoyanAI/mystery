package org.dromara.gs.attachment.mapper;

import org.dromara.common.mybatis.core.mapper.BaseMapperPlus;
import org.dromara.gs.attachment.domain.GsAttachment;

/**
 * GsAttachment Mapper。租户级表，租户条件由框架自动加；访问员端查询必须经 VisitorScope 或在任务所属租户里执行
 *
 * @author jin
 */
public interface GsAttachmentMapper extends BaseMapperPlus<GsAttachment, GsAttachment> {
}
