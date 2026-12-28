package org.dromara.gs.exam.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.gs.exam.domain.bo.GsAppExamSubmitBo;
import org.dromara.gs.exam.domain.vo.GsAppExamPaperVo;
import org.dromara.gs.exam.domain.vo.GsAppExamResultVo;
import org.dromara.gs.exam.domain.vo.GsAppExamVo;
import org.dromara.gs.exam.service.GsAppExamService;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 访问员端：考试。路径里的 target 为 global（通识考试）或轮次编号（项目考试）
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/m/exams")
public class GsAppExamController {

    private final GsAppExamService examService;

    /** 本人当前相关的考试 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping
    public R<List<GsAppExamVo>> list() {
        return R.ok(examService.list());
    }

    /** 考试说明、培训材料和当前情况 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping("/{target}")
    public R<GsAppExamVo> overview(@PathVariable String target) {
        return R.ok(examService.overview(target));
    }

    /** 获取培训材料查看地址 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @PostMapping("/{target}/materials/{materialId}/open")
    public R<String> openMaterial(@PathVariable String target, @PathVariable Long materialId) {
        return R.ok("操作成功", examService.openMaterial(target, materialId));
    }

    /** 培训材料成功显示后的查看确认 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @PostMapping("/{target}/materials/{materialId}/viewed")
    public R<Void> confirmMaterialViewed(@PathVariable String target, @PathVariable Long materialId) {
        examService.confirmMaterialViewed(target, materialId);
        return R.ok();
    }

    /** 开考或继续考试，返回题目 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @PostMapping("/{target}/start")
    public R<GsAppExamPaperVo> start(@PathVariable String target) {
        return R.ok(examService.start(target));
    }

    /** 免考：通过过同版本试卷时直接取得本轮资格 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @PostMapping("/{target}/claim")
    public R<Void> claim(@PathVariable String target) {
        examService.claim(target);
        return R.ok();
    }

    /** 重新取考试中的题目 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping("/attempts/{attemptId}")
    public R<GsAppExamPaperVo> resume(@PathVariable Long attemptId) {
        return R.ok(examService.resume(attemptId));
    }

    /** 交卷，返回结果 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @PostMapping("/attempts/{attemptId}/submit")
    public R<GsAppExamResultVo> submit(@PathVariable Long attemptId, @Validated @RequestBody GsAppExamSubmitBo bo) {
        return R.ok(examService.submit(attemptId, bo.getAnswers()));
    }

    /** 某次考试的结果 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping("/attempts/{attemptId}/result")
    public R<GsAppExamResultVo> result(@PathVariable Long attemptId) {
        return R.ok(examService.resultOf(attemptId));
    }
}
