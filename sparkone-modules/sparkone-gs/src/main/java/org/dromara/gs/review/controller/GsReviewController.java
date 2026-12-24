package org.dromara.gs.review.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.review.domain.bo.GsJudgementBo;
import org.dromara.gs.review.domain.bo.GsReleaseBatchBo;
import org.dromara.gs.review.domain.bo.GsReturnBo;
import org.dromara.gs.review.domain.bo.GsReviewQueryBo;
import org.dromara.gs.review.domain.bo.GsStepBo;
import org.dromara.gs.review.domain.vo.GsBatchReleaseVo;
import org.dromara.gs.review.domain.vo.GsReportVersionVo;
import org.dromara.gs.review.domain.vo.GsReviewDetailVo;
import org.dromara.gs.review.domain.vo.GsReviewResultVo;
import org.dromara.gs.review.domain.vo.GsReviewTaskVo;
import org.dromara.gs.review.service.GsReleaseService;
import org.dromara.gs.review.service.GsReviewService;
import org.dromara.gs.round.domain.vo.GsRoundOptionVo;
import org.dromara.gs.round.service.GsRoundOptionsService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 审核工作台（后台）。员工需先切换到品牌租户
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/review")
public class GsReviewController extends BaseController {

    private final GsReviewService reviewService;
    private final GsReleaseService releaseService;
    private final GsRoundOptionsService optionsService;

    /**
     * 审核列表：评分中、待重评与待 QC 的任务
     */
    @SaCheckPermission("gs:review:list")
    @GetMapping("/tasks")
    public TableDataInfo<GsReviewTaskVo> list(GsReviewQueryBo bo, PageQuery pageQuery) {
        return reviewService.list(bo, pageQuery);
    }

    /** 当前品牌共享的 QC 退回和访问员补正待复核答卷数。 */
    @SaCheckPermission({"gs:review:list", "gs:review:judge"})
    @GetMapping("/pending-return-count")
    public R<Long> pendingReturnCount() {
        return R.ok(reviewService.pendingReturnCount());
    }

    /** 审核工作台和 QC 的轮次筛选。 */
    @SaCheckPermission("gs:review:list")
    @GetMapping("/round-options")
    public TableDataInfo<GsRoundOptionVo> roundOptions(@RequestParam(required = false) String keyword, PageQuery pageQuery) {
        return optionsService.reviewRounds(keyword, pageQuery);
    }

    /**
     * 审核详情
     *
     * @param taskId 任务编号
     * @param draft  仅查看当前承接人的草稿
     */
    @SaCheckPermission("gs:review:query")
    @GetMapping("/tasks/{taskId}")
    public R<GsReviewDetailVo> detail(@PathVariable Long taskId, @RequestParam(defaultValue = "false") boolean draft) {
        return R.ok(draft ? reviewService.draftDetail(taskId) : reviewService.detail(taskId));
    }

    /**
     * 保存 CK 判定，返回最新详情
     *
     * @param taskId 任务编号
     */
    @SaCheckPermission("gs:review:judge")
    @Log(title = "审核判定", businessType = BusinessType.UPDATE)
    @PutMapping("/tasks/{taskId}/judgements")
    public R<GsReviewDetailVo> judgements(@PathVariable Long taskId, @Validated @RequestBody GsJudgementBo bo) {
        return R.ok(reviewService.saveJudgements(taskId, bo));
    }

    /**
     * 审核通过
     *
     * @param taskId 任务编号
     */
    @SaCheckPermission("gs:review:pass")
    @Log(title = "审核通过", businessType = BusinessType.UPDATE)
    @PostMapping("/tasks/{taskId}/pass")
    public R<GsReviewResultVo> pass(@PathVariable Long taskId, @Validated @RequestBody GsStepBo bo) {
        return R.ok(reviewService.pass(taskId, bo.getStep()));
    }

    /**
     * 审核退回（访问员或前面的步骤）
     *
     * @param taskId 任务编号
     */
    @SaCheckPermission("gs:review:return")
    @Log(title = "审核退回", businessType = BusinessType.UPDATE)
    @PostMapping("/tasks/{taskId}/return")
    public R<GsReviewResultVo> returnTask(@PathVariable Long taskId, @Validated @RequestBody GsReturnBo bo) {
        return R.ok(reviewService.returnTask(taskId, bo));
    }

    /**
     * QC 放行（单个）
     *
     * @param taskId 任务编号
     */
    @SaCheckPermission("gs:review:release")
    @Log(title = "QC 放行", businessType = BusinessType.UPDATE)
    @PostMapping("/tasks/{taskId}/release")
    public R<GsReviewResultVo> release(@PathVariable Long taskId, @Validated @RequestBody GsStepBo bo) {
        return R.ok(releaseService.release(taskId, bo));
    }

    /**
     * 批量放行：只放行该轮里未被抽中且在 QC 步骤的任务
     */
    @SaCheckPermission("gs:review:release")
    @Log(title = "QC 批量放行", businessType = BusinessType.UPDATE)
    @PostMapping("/release-batch")
    public R<GsBatchReleaseVo> releaseBatch(@Validated @RequestBody GsReleaseBatchBo bo) {
        return R.ok(releaseService.releaseBatch(bo.getRoundId()));
    }

    /**
     * 报告版本（只读）
     *
     * @param taskId 任务编号
     */
    @SaCheckPermission("gs:review:query")
    @GetMapping("/tasks/{taskId}/reports")
    public R<List<GsReportVersionVo>> reports(@PathVariable Long taskId) {
        return R.ok(reviewService.reports(taskId));
    }
}
