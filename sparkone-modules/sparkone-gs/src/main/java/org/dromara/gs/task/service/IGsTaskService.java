package org.dromara.gs.task.service;

import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.task.domain.bo.GsPriceBo;
import org.dromara.gs.task.domain.bo.GsTaskBo;
import org.dromara.gs.task.domain.vo.GsPriceResultVo;
import org.dromara.gs.task.domain.vo.GsTaskDetailVo;
import org.dromara.gs.task.domain.vo.GsTaskVo;
import org.dromara.gs.task.domain.vo.GsDispatchPageVo;

import java.util.Map;

/**
 * 单店任务服务
 *
 * @author jin
 */
public interface IGsTaskService {

    /** 任务分页列表 */
    TableDataInfo<GsTaskVo> selectPage(GsTaskBo bo, PageQuery pageQuery);

    /** 当前用户可审批的调价数，沿用任务列表的筛选条件。 */
    long pendingPriceCount(GsTaskBo bo);

    /** 按项目或轮次统计任务状态，指定轮次时可按有效邀请细分待分配。 */
    Map<String, Long> selectStatusCounts(Long projectId, Long roundId, boolean dispatchProgress);

    /** 派店工作台的执行中轮次任务。 */
    TableDataInfo<GsTaskVo> selectDispatchPage(Long roundId, boolean onlyUnassigned, String city, String keyword, PageQuery pageQuery);

    GsDispatchPageVo selectDispatchStagePage(Long roundId, String stage, String city, String keyword, PageQuery pageQuery);

    /** 任务详情（含调价记录与审计日志） */
    GsTaskDetailVo selectById(Long taskId);

    /** 调价：不超过比例直接生效，超过生成待审批记录 */
    GsPriceResultVo adjustPrice(Long taskId, GsPriceBo bo);

    /** 审批通过 */
    void approve(Long adjustId, String remark);

    /** 审批驳回 */
    void reject(Long adjustId, String remark);

    /** 取消任务 */
    void cancel(Long taskId, String reason);

    /** 撤回任务 */
    void withdraw(Long taskId, String reason);
}
