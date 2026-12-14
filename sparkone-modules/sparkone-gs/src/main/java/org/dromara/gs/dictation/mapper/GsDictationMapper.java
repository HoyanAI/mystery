package org.dromara.gs.dictation.mapper;

import org.dromara.common.mybatis.core.mapper.BaseMapperPlus;
import org.dromara.gs.dictation.domain.GsDictation;

/**
 * GsDictation Mapper。租户级表，租户条件由框架自动加；访问员端查询必须经 VisitorScope 或在任务所属租户里执行
 *
 * @author jin
 */
public interface GsDictationMapper extends BaseMapperPlus<GsDictation, GsDictation> {
}
