package org.dromara.gs.mail.service;

import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.mail.domain.bo.GsMailBo;
import org.dromara.gs.mail.domain.vo.GsMailVo;

/**
 * 邮件记录查询服务
 *
 * @author jin
 */
public interface IGsMailLogService {

    /** 分页查询当前品牌租户的邮件记录 */
    TableDataInfo<GsMailVo> selectPage(GsMailBo bo, PageQuery pageQuery);
}
