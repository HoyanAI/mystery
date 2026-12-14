package org.dromara.gs.attachment.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.gs.attachment.domain.bo.GsAttachmentCompleteBo;
import org.dromara.gs.attachment.domain.bo.GsAttachmentInitBo;
import org.dromara.gs.attachment.domain.bo.GsAttachmentPartUrlsBo;
import org.dromara.gs.attachment.domain.vo.GsAttachmentInitVo;
import org.dromara.gs.attachment.domain.vo.GsAttachmentStateVo;
import org.dromara.gs.attachment.domain.vo.GsAttachmentVo;
import org.dromara.gs.attachment.domain.vo.GsPartUrlVo;
import org.dromara.gs.attachment.service.GsAttachmentService;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 访问员端：附件分片上传
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/m/attachments")
public class GsAppAttachmentController {

    private final GsAttachmentService attachmentService;

    /** 初始化上传 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @PostMapping("/init")
    public R<GsAttachmentInitVo> init(@Valid @RequestBody GsAttachmentInitBo bo) {
        return R.ok(attachmentService.init(bo));
    }

    /** 状态与已传分片号（续传） */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @GetMapping("/{id}")
    public R<GsAttachmentStateVo> state(@PathVariable Long id) {
        return R.ok(attachmentService.state(id));
    }

    /** 取分片上传地址 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @PostMapping("/{id}/part-urls")
    public R<List<GsPartUrlVo>> partUrls(@PathVariable Long id, @Valid @RequestBody GsAttachmentPartUrlsBo bo) {
        return R.ok(attachmentService.partUrls(id, bo));
    }

    /** 合并分片，校验文件头后转为已保存 */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @PostMapping("/{id}/complete")
    public R<GsAttachmentVo> complete(@PathVariable Long id, @RequestBody(required = false) GsAttachmentCompleteBo bo) {
        return R.ok(attachmentService.complete(id, bo == null ? new GsAttachmentCompleteBo() : bo));
    }

    /** 删除附件（可写状态下） */
    @SaCheckPermission(GsVisitorConstants.SELF_PERMISSION)
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        attachmentService.delete(id);
        return R.ok();
    }
}
