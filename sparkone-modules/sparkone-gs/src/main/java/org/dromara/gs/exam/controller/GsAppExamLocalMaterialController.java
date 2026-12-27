package org.dromara.gs.exam.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.gs.attachment.store.GsLocalObjectStore;
import org.dromara.gs.exam.service.GsAppExamService;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 访问员端查看培训材料：仅本地存储模式（{@code gs.storage.mode=local}，开发测试）注册，S3 模式用预签名地址
 *
 * @author jin
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/m/exams/{target}/materials/{materialId}")
@ConditionalOnProperty(name = "gs.storage.mode", havingValue = "local")
public class GsAppExamLocalMaterialController {

    private final GsAppExamService examService;
    private final GsLocalObjectStore localStore;

    /** 材料内容 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping("/content")
    public ResponseEntity<Resource> content(@PathVariable String target, @PathVariable Long materialId) {
        return GsExamLocalMaterialController.serve(localStore, examService.requireReadable(target, materialId));
    }
}
