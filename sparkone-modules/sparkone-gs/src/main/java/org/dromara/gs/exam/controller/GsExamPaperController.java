package org.dromara.gs.exam.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.attachment.domain.bo.GsAttachmentPartUrlsBo;
import org.dromara.gs.attachment.domain.vo.GsPartUrlVo;
import org.dromara.gs.exam.GsExamSpace;
import org.dromara.gs.exam.domain.bo.GsExamDraftBo;
import org.dromara.gs.exam.domain.bo.GsExamMaterialInitBo;
import org.dromara.gs.exam.domain.bo.GsExamPaperBo;
import org.dromara.gs.exam.domain.vo.GsExamMaterialVo;
import org.dromara.gs.exam.domain.vo.GsExamPaperVo;
import org.dromara.gs.exam.domain.vo.GsExamVersionVo;
import org.dromara.gs.exam.service.GsExamMaterialService;
import org.dromara.gs.exam.service.GsExamPaperService;
import org.dromara.gs.questionnaire.domain.bo.GsStatusBo;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 考试试卷与培训材料（后台）。路径里的 scope：global 为平台通识考试，project 为项目考试。
 * 注解只检查“两种权限任一”，具体归属的权限和租户边界在 {@link GsExamSpace#run} 里检查。
 * 草稿含正确答案，保存接口不记录请求体
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/exam/{scope}")
public class GsExamPaperController extends BaseController {

    private final GsExamPaperService paperService;
    private final GsExamMaterialService materialService;

    /**
     * 试卷列表
     *
     * @param scope     归属
     * @param projectId 项目编号，项目考试必填
     */
    @SaCheckPermission(value = {"gs:exam:list", "gs:examGlobal:list"}, mode = SaMode.OR)
    @GetMapping("/papers")
    public R<List<GsExamPaperVo>> list(@PathVariable String scope, @RequestParam(required = false) Long projectId) {
        return R.ok(paperService.list(GsExamSpace.of(scope), projectId));
    }

    /**
     * 试卷详情，含题目、正确答案和材料
     */
    @SaCheckPermission(value = {"gs:exam:list", "gs:examGlobal:list"}, mode = SaMode.OR)
    @GetMapping("/papers/{id}")
    public R<GsExamPaperVo> detail(@PathVariable String scope, @PathVariable Long id) {
        return R.ok(paperService.detail(GsExamSpace.of(scope), id));
    }

    /**
     * 新建项目试卷，返回试卷编号
     */
    @SaCheckPermission(value = {"gs:exam:edit", "gs:examGlobal:edit"}, mode = SaMode.OR)
    @Log(title = "考试试卷", businessType = BusinessType.INSERT)
    @PostMapping("/papers")
    public R<Long> create(@PathVariable String scope, @Validated @RequestBody GsExamPaperBo bo) {
        return R.ok(paperService.create(GsExamSpace.of(scope), bo));
    }

    /**
     * 保存草稿（整份覆盖）
     */
    @SaCheckPermission(value = {"gs:exam:edit", "gs:examGlobal:edit"}, mode = SaMode.OR)
    @Log(title = "考试试卷草稿", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping("/papers/{id}/draft")
    public R<Void> saveDraft(@PathVariable String scope, @PathVariable Long id, @Validated @RequestBody GsExamDraftBo bo) {
        paperService.saveDraft(GsExamSpace.of(scope), id, bo);
        return R.ok();
    }

    /**
     * 发布草稿为新版本，返回版本号
     */
    @SaCheckPermission(value = {"gs:exam:publish", "gs:examGlobal:publish"}, mode = SaMode.OR)
    @Log(title = "考试试卷发布", businessType = BusinessType.UPDATE)
    @PostMapping("/papers/{id}/publish")
    public R<Integer> publish(@PathVariable String scope, @PathVariable Long id) {
        return R.ok(paperService.publish(GsExamSpace.of(scope), id));
    }

    /**
     * 启用或停用试卷
     */
    @SaCheckPermission(value = {"gs:exam:publish", "gs:examGlobal:publish"}, mode = SaMode.OR)
    @Log(title = "考试试卷状态", businessType = BusinessType.UPDATE)
    @PutMapping("/papers/{id}/status")
    public R<Void> updateStatus(@PathVariable String scope, @PathVariable Long id, @Validated @RequestBody GsStatusBo bo) {
        paperService.updateStatus(GsExamSpace.of(scope), id, bo.getStatus());
        return R.ok();
    }

    /**
     * 删除从未发布过的项目试卷
     */
    @SaCheckPermission(value = {"gs:exam:edit", "gs:examGlobal:edit"}, mode = SaMode.OR)
    @Log(title = "考试试卷", businessType = BusinessType.DELETE)
    @DeleteMapping("/papers/{id}")
    public R<Void> remove(@PathVariable String scope, @PathVariable Long id) {
        paperService.remove(GsExamSpace.of(scope), id);
        return R.ok();
    }

    /**
     * 已发布的版本
     */
    @SaCheckPermission(value = {"gs:exam:list", "gs:examGlobal:list"}, mode = SaMode.OR)
    @GetMapping("/papers/{id}/versions")
    public R<List<GsExamVersionVo>> versions(@PathVariable String scope, @PathVariable Long id) {
        return R.ok(paperService.versions(GsExamSpace.of(scope), id));
    }

    /**
     * 初始化培训材料上传
     *
     * @param id 试卷编号
     */
    @SaCheckPermission(value = {"gs:exam:edit", "gs:examGlobal:edit"}, mode = SaMode.OR)
    @Log(title = "考试培训材料", businessType = BusinessType.INSERT)
    @PostMapping("/papers/{id}/materials")
    public R<GsExamMaterialVo> initMaterial(@PathVariable String scope, @PathVariable Long id,
                                            @Validated @RequestBody GsExamMaterialInitBo bo) {
        return R.ok(materialService.init(GsExamSpace.of(scope), id, bo));
    }

    /**
     * 取材料的分片上传地址
     */
    @SaCheckPermission(value = {"gs:exam:edit", "gs:examGlobal:edit"}, mode = SaMode.OR)
    @PostMapping("/materials/{materialId}/part-urls")
    public R<List<GsPartUrlVo>> partUrls(@PathVariable String scope, @PathVariable Long materialId,
                                         @Validated @RequestBody GsAttachmentPartUrlsBo bo) {
        return R.ok(materialService.partUrls(GsExamSpace.of(scope), materialId, bo.getPartNumbers()));
    }

    /**
     * 完成材料上传
     */
    @SaCheckPermission(value = {"gs:exam:edit", "gs:examGlobal:edit"}, mode = SaMode.OR)
    @Log(title = "考试培训材料", businessType = BusinessType.UPDATE)
    @PostMapping("/materials/{materialId}/complete")
    public R<GsExamMaterialVo> completeMaterial(@PathVariable String scope, @PathVariable Long materialId) {
        return R.ok(materialService.complete(GsExamSpace.of(scope), materialId));
    }

    /**
     * 材料预览地址
     */
    @SaCheckPermission(value = {"gs:exam:list", "gs:examGlobal:list"}, mode = SaMode.OR)
    @GetMapping("/materials/{materialId}/url")
    public R<String> materialUrl(@PathVariable String scope, @PathVariable Long materialId) {
        return R.ok("操作成功", materialService.url(GsExamSpace.of(scope), materialId));
    }
}
