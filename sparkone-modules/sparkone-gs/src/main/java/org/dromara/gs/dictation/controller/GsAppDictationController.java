package org.dromara.gs.dictation.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.ratelimiter.annotation.RateLimiter;
import org.dromara.gs.dictation.domain.bo.GsDictationOrganizeBo;
import org.dromara.gs.dictation.domain.vo.GsDictationSubmitVo;
import org.dromara.gs.dictation.domain.vo.GsDictationVo;
import org.dromara.gs.dictation.service.GsDictationService;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 访问员端：开放题口述（录音上传、转写结果、重新整理）。
 * 上传是 multipart，由 Spring 解析；上限见 spring.servlet.multipart（50 MB），业务上限 20 MB 在服务里校验
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/m/dictations")
public class GsAppDictationController {

    private final GsDictationService dictationService;

    /** 上传录音，异步转写与整理。每个访问员每分钟最多 5 次 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @RateLimiter(key = "#{T(org.dromara.common.satoken.utils.LoginHelper).getUserId()}", time = 60, count = 5)
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<GsDictationSubmitVo> upload(@RequestParam Long taskId, @RequestParam String questionKey,
                                         @RequestParam(required = false) Long versionId,
                                         @RequestParam Integer durationSec,
                                         @RequestPart("file") MultipartFile file) {
        return R.ok(dictationService.upload(taskId, questionKey, durationSec, file, versionId));
    }

    /** 本人这道题的口述记录，按时间倒序 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping
    public R<List<GsDictationVo>> list(@RequestParam Long taskId, @RequestParam String questionKey) {
        return R.ok(dictationService.list(taskId, questionKey));
    }

    /** 单条口述记录（轮询转写状态） */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping("/{id}")
    public R<GsDictationVo> get(@PathVariable Long id) {
        return R.ok(dictationService.get(id));
    }

    /** 改了原文后重新整理，同步返回。每个访问员每分钟最多 10 次 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @RateLimiter(key = "#{T(org.dromara.common.satoken.utils.LoginHelper).getUserId()}", time = 60, count = 10)
    @PostMapping("/{id}/organize")
    public R<GsDictationVo> organize(@PathVariable Long id, @Valid @RequestBody(required = false) GsDictationOrganizeBo bo) {
        return R.ok(dictationService.organize(id, bo));
    }
}
