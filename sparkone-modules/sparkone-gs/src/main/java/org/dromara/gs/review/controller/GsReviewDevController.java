package org.dromara.gs.review.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.dictation.service.GsMockSpeechService;
import org.dromara.gs.review.ai.GsMockAiScorer;
import org.springframework.context.annotation.Profile;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 开发环境工具：切换模拟 AI、模拟语音服务的成功与失败状态，仅 dev profile 注册（生产没有这个接口）。
 * 只在 {@code gs.ai.mode=mock} 时对判定有影响
 *
 * @author jin
 */
@Profile("dev")
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/review/dev")
public class GsReviewDevController extends BaseController {

    private final GsMockAiScorer mockAiScorer;
    private final GsMockSpeechService mockSpeechService;

    @Data
    public static class AiModeBo {
        /** ok 或 fail */
        @NotBlank(message = "模式不能为空")
        private String mode;
    }

    /**
     * 切换模拟 AI 状态
     */
    @SaCheckPermission("gs:review:judge")
    @PostMapping("/ai-mode")
    public R<Map<String, String>> aiMode(@Validated @RequestBody AiModeBo bo) {
        if (!"ok".equals(bo.getMode()) && !"fail".equals(bo.getMode())) {
            throw new ServiceException("模式只能是 ok 或 fail");
        }
        mockAiScorer.setFailing("fail".equals(bo.getMode()));
        return R.ok(Map.of("mode", bo.getMode()));
    }

    /**
     * 切换模拟语音服务（转写与整理）状态，只在 {@code gs.speech.mode=mock} 时对口述有影响
     */
    @SaCheckPermission("gs:review:judge")
    @PostMapping("/speech-mode")
    public R<Map<String, String>> speechMode(@Validated @RequestBody AiModeBo bo) {
        if (!"ok".equals(bo.getMode()) && !"fail".equals(bo.getMode())) {
            throw new ServiceException("模式只能是 ok 或 fail");
        }
        mockSpeechService.setFailing("fail".equals(bo.getMode()));
        return R.ok(Map.of("mode", bo.getMode()));
    }
}
