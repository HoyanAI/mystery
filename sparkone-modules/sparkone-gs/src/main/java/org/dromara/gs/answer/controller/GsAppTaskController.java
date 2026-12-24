package org.dromara.gs.answer.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.gs.answer.domain.bo.GsAnswerSaveBo;
import org.dromara.gs.answer.domain.vo.GsAnswerSaveResultVo;
import org.dromara.gs.answer.domain.vo.GsAppQuestionnaireVo;
import org.dromara.gs.answer.domain.vo.GsAppSheetVo;
import org.dromara.gs.answer.domain.vo.GsAppSubmitVo;
import org.dromara.gs.answer.domain.vo.GsAppTaskVo;
import org.dromara.gs.answer.service.GsAppAnswerService;
import org.dromara.gs.visitor.GsVisitorConstants;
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
 * 访问员端：任务、问卷、答卷
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/m/tasks")
public class GsAppTaskController {

    private final GsAppAnswerService answerService;

    /**
     * 本人承接的任务（跨租户）
     *
     * @param status ready、doing、returned、submitted，可空
     */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping
    public R<List<GsAppTaskVo>> list(@RequestParam(required = false) String status) {
        return R.ok(answerService.listTasks(status));
    }

    /** 任务详情与门店信息 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping("/{taskId}")
    public R<GsAppTaskVo> detail(@PathVariable Long taskId) {
        return R.ok(answerService.taskDetail(taskId));
    }

    /** 只下发当前待确认题 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping("/{taskId}/questionnaire")
    public R<GsAppQuestionnaireVo> questionnaire(@PathVariable Long taskId) {
        return R.ok(answerService.questionnaire(taskId));
    }

    /** 本人这份答卷，没有则返回空答卷 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping("/{taskId}/sheet")
    public R<GsAppSheetVo> sheet(@PathVariable Long taskId) {
        return R.ok(answerService.sheet(taskId));
    }

    /** 批量即时保存作答，返回逐项结果 saved、skipped、rejected */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @PutMapping("/{taskId}/answers")
    public R<GsAnswerSaveResultVo> saveAnswers(@PathVariable Long taskId, @Valid @RequestBody GsAnswerSaveBo bo) {
        return R.ok(answerService.saveAnswers(taskId, bo));
    }

    /** 确认本题，按已保存的作答决定下一题。 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @PostMapping("/{taskId}/advance")
    public R<Void> advance(@PathVariable Long taskId, @RequestParam Long versionId, @RequestParam String questionKey) {
        answerService.advance(taskId, versionId, questionKey);
        return R.ok();
    }

    /** 完成全部题目的确认后正式交卷 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @PostMapping("/{taskId}/submit")
    public R<GsAppSubmitVo> submit(@PathVariable Long taskId, @RequestParam(required = false) Long versionId) {
        GsAppSubmitVo vo = answerService.submit(taskId, versionId);
        if (vo.getMissing() != null && !vo.getMissing().isEmpty()) {
            return R.fail("还有 " + vo.getMissing().size() + " 项未完成", vo);
        }
        return R.ok(vo);
    }
}
