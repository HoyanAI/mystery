package org.dromara.gs.visitor.service;

import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.visitor.domain.bo.GsVisitorBo;
import org.dromara.gs.visitor.domain.vo.GsVisitorVo;
import org.dromara.gs.visitor.domain.vo.GsVisitorStatusResultVo;

import java.util.List;

/**
 * 访问员后台管理服务（平台级数据，不受租户切换影响）
 *
 * @author jin
 */
public interface IGsVisitorService {

    /** 分页查询 */
    TableDataInfo<GsVisitorVo> selectPage(GsVisitorBo bo, PageQuery pageQuery);

    /** 查询全部（导出用） */
    List<GsVisitorVo> selectList(GsVisitorBo bo);

    /** 详情，不存在时抛出业务异常 */
    GsVisitorVo selectById(Long visitorId);

    /** 审核通过 */
    void approve(Long visitorId);

    /** 驳回，必须填写原因 */
    void reject(Long visitorId, String reason);

    /** 在正常与停用之间切换，已拉黑的不能用它修改 */
    GsVisitorStatusResultVo changeStatus(Long visitorId, String status, boolean confirmReturnedTasks);
}
