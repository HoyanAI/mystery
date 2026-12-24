package org.dromara.gs.task.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.task.domain.bo.GsPriceBo;
import org.dromara.gs.task.domain.bo.GsReasonBo;
import org.dromara.gs.task.domain.bo.GsRemarkBo;
import org.dromara.gs.task.domain.bo.GsTaskBo;
import org.dromara.gs.task.domain.vo.GsPriceResultVo;
import org.dromara.gs.task.domain.vo.GsTaskDetailVo;
import org.dromara.gs.task.domain.vo.GsTaskVo;
import org.dromara.gs.task.service.IGsTaskService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 单店任务（后台）。员工需先切换到品牌租户
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/task")
public class GsTaskController extends BaseController {

    private final IGsTaskService taskService;

    /**
     * 任务分页列表，按轮次、状态、城市、大区、门店编码、承接人和待调价审批筛选。
     */
    @SaCheckPermission("gs:task:list")
    @GetMapping("/list")
    public TableDataInfo<GsTaskVo> list(GsTaskBo bo, PageQuery pageQuery) {
        return taskService.selectPage(bo, pageQuery);
    }

    /** 当前品牌下符合任务筛选条件且本人可审批的调价数。 */
    @SaCheckPermission({"gs:task:list", "gs:task:priceApprove"})
    @GetMapping("/pending-price-count")
    public R<Long> pendingPriceCount(GsTaskBo bo) {
        return R.ok(taskService.pendingPriceCount(bo));
    }

    /** 项目工作台的任务状态统计。 */
    @SaCheckPermission("gs:task:list")
    @GetMapping("/status-counts")
    public R<Map<String, Long>> statusCounts(@RequestParam Long projectId, @RequestParam(required = false) Long roundId,
                                             @RequestParam(defaultValue = "false") boolean dispatchProgress) {
        return R.ok(taskService.selectStatusCounts(projectId, roundId, dispatchProgress));
    }

    /**
     * 任务详情，含调价记录与审计日志
     *
     * @param taskId 任务编号
     */
    @SaCheckPermission("gs:task:query")
    @GetMapping("/{taskId}")
    public R<GsTaskDetailVo> getInfo(@PathVariable Long taskId) {
        return R.ok(taskService.selectById(taskId));
    }

    /**
     * 调价。applied 为 true 表示已直接生效，false 表示进入待审批
     *
     * @param taskId 任务编号
     */
    @SaCheckPermission("gs:task:price")
    @Log(title = "单店任务调价", businessType = BusinessType.UPDATE)
    @PostMapping("/{taskId}/price")
    public R<GsPriceResultVo> price(@PathVariable Long taskId, @Validated @RequestBody GsPriceBo bo) {
        return R.ok(taskService.adjustPrice(taskId, bo));
    }

    /**
     * 调价审批通过
     *
     * @param adjustId 调价记录编号
     */
    @SaCheckPermission("gs:task:priceApprove")
    @Log(title = "调价审批", businessType = BusinessType.UPDATE)
    @PostMapping("/price/{adjustId}/approve")
    public R<Void> approve(@PathVariable Long adjustId, @Validated @RequestBody(required = false) GsRemarkBo bo) {
        taskService.approve(adjustId, bo == null ? null : bo.getRemark());
        return R.ok();
    }

    /**
     * 调价审批驳回
     *
     * @param adjustId 调价记录编号
     */
    @SaCheckPermission("gs:task:priceApprove")
    @Log(title = "调价审批", businessType = BusinessType.UPDATE)
    @PostMapping("/price/{adjustId}/reject")
    public R<Void> reject(@PathVariable Long adjustId, @Validated @RequestBody(required = false) GsRemarkBo bo) {
        taskService.reject(adjustId, bo == null ? null : bo.getRemark());
        return R.ok();
    }

    /**
     * 取消任务（放行前任一状态）
     *
     * @param taskId 任务编号
     */
    @SaCheckPermission("gs:task:cancel")
    @Log(title = "单店任务取消", businessType = BusinessType.UPDATE)
    @PostMapping("/{taskId}/cancel")
    public R<Void> cancel(@PathVariable Long taskId, @Validated @RequestBody GsReasonBo bo) {
        taskService.cancel(taskId, bo.getReason());
        return R.ok();
    }

    /**
     * 撤回任务（待准入、待执行、执行中回到待分配）
     *
     * @param taskId 任务编号
     */
    @SaCheckPermission("gs:task:withdraw")
    @Log(title = "单店任务撤回", businessType = BusinessType.UPDATE)
    @PostMapping("/{taskId}/withdraw")
    public R<Void> withdraw(@PathVariable Long taskId, @Validated @RequestBody GsReasonBo bo) {
        taskService.withdraw(taskId, bo.getReason());
        return R.ok();
    }
}
