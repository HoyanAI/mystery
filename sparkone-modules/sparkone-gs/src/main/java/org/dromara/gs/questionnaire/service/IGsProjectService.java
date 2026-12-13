package org.dromara.gs.questionnaire.service;

import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.questionnaire.domain.bo.GsProjectBo;
import org.dromara.gs.questionnaire.domain.vo.GsProjectVo;

import java.util.Collection;

/**
 * 项目服务。方法开头都要求当前是品牌租户
 *
 * @author jin
 */
public interface IGsProjectService {

    /** 分页查询 */
    TableDataInfo<GsProjectVo> selectPage(GsProjectBo bo, PageQuery pageQuery);

    /** 详情 */
    GsProjectVo selectById(Long projectId);

    /** 新增，状态固定为进行中 */
    void insert(GsProjectBo bo);

    /** 修改名称、合同信息、备注（状态走 updateStatus） */
    void update(GsProjectBo bo);

    /** 归档与恢复：0 进行中，1 已归档 */
    void updateStatus(Long projectId, String status);

    /** 删除，项目下有问卷时不能删 */
    void deleteByIds(Collection<Long> projectIds);
}
