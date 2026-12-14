package org.dromara.gs.report.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.report.domain.vo.GsReportFileVo;
import org.dromara.gs.report.service.GsReportFileService;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 上传的报告管理（员工）。客户不能调用；客户看到的是门店报告里已发布的部分
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/report/files")
public class GsReportFileController extends BaseController {

    private final GsReportFileService fileService;

    /**
     * 某任务的上传报告，带版本列表
     *
     * @param taskId 任务编号
     */
    @SaCheckPermission("gs:reportFile:list")
    @GetMapping
    public R<List<GsReportFileVo>> list(@RequestParam Long taskId) {
        return R.ok(fileService.list(taskId));
    }

    /**
     * 上传报告或新版本。带 fileId 表示给已有报告传新版本（此时标题可不传）
     */
    @SaCheckPermission("gs:reportFile:upload")
    @Log(title = "上传报告", businessType = BusinessType.INSERT)
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<GsReportFileVo> upload(@RequestParam Long taskId, @RequestParam(required = false) String title,
                                    @RequestParam(required = false) Long fileId,
                                    @RequestPart("file") MultipartFile file) {
        return R.ok(fileService.upload(taskId, title, fileId, file));
    }

    /**
     * 发布最新版本（任务须已放行）
     */
    @SaCheckPermission("gs:reportFile:publish")
    @Log(title = "发布上传报告", businessType = BusinessType.UPDATE)
    @PostMapping("/{fileId}/publish")
    public R<GsReportFileVo> publish(@PathVariable Long fileId) {
        return R.ok(fileService.publish(fileId));
    }

    /**
     * 撤下
     */
    @SaCheckPermission("gs:reportFile:publish")
    @Log(title = "撤下上传报告", businessType = BusinessType.UPDATE)
    @PostMapping("/{fileId}/withdraw")
    public R<GsReportFileVo> withdraw(@PathVariable Long fileId) {
        return R.ok(fileService.withdraw(fileId));
    }
}
