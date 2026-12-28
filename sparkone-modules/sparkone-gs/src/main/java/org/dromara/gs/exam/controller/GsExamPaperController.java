package org.dromara.gs.exam.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.excel.utils.ExcelUtil;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.attachment.domain.bo.GsAttachmentPartUrlsBo;
import org.dromara.gs.attachment.domain.vo.GsPartUrlVo;
import org.dromara.gs.exam.GsExamSpace;
import org.dromara.gs.exam.domain.bo.GsExamAttemptQueryBo;
import org.dromara.gs.exam.domain.bo.GsExamDraftBo;
import org.dromara.gs.exam.domain.bo.GsExamMaterialInitBo;
import org.dromara.gs.exam.domain.bo.GsExamPaperBo;
import org.dromara.gs.exam.domain.bo.GsExamResetBo;
import org.dromara.gs.exam.domain.vo.GsExamAttemptVo;
import org.dromara.gs.exam.domain.vo.GsExamMaterialVo;
import org.dromara.gs.exam.domain.vo.GsExamPaperVo;
import org.dromara.gs.exam.domain.vo.GsExamStatsVo;
import org.dromara.gs.exam.domain.vo.GsExamVersionVo;
import org.dromara.gs.exam.engine.ExamQuestion;
import org.dromara.gs.exam.importer.ExamQuestionImporter;
import org.dromara.gs.exam.importer.GsExamQuestionImportVo;
import org.dromara.gs.exam.service.GsExamMaterialService;
import org.dromara.gs.exam.service.GsExamPaperService;
import org.dromara.gs.exam.service.GsExamRecordService;
import org.dromara.gs.questionnaire.domain.bo.GsStatusBo;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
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
    private final GsExamRecordService recordService;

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

    /**
     * 复制为新试卷，返回新试卷编号
     *
     * @param id 原试卷编号
     * @param bo 目标项目和新试卷名称
     */
    @SaCheckPermission("gs:exam:edit")
    @Log(title = "考试试卷", businessType = BusinessType.INSERT)
    @PostMapping("/papers/{id}/copy")
    public R<Long> copy(@PathVariable String scope, @PathVariable Long id, @Validated @RequestBody GsExamPaperBo bo) {
        return R.ok(paperService.copy(GsExamSpace.of(scope), id, bo));
    }

    /**
     * 解析导题文件，返回题目，由编辑页追加到草稿后一起保存
     */
    @SaCheckPermission(value = {"gs:exam:edit", "gs:examGlobal:edit"}, mode = SaMode.OR)
    @Log(title = "考试导题", businessType = BusinessType.IMPORT, isSaveRequestData = false, isSaveResponseData = false)
    @PostMapping(value = "/import-questions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<List<ExamQuestion>> importQuestions(@PathVariable String scope, @RequestPart("file") MultipartFile file) {
        return GsExamSpace.of(scope).run(GsExamSpace.EDIT, () -> {
            if (file.isEmpty()) {
                throw new ServiceException("导入文件不能为空");
            }
            try (InputStream input = file.getInputStream()) {
                return R.ok(ExamQuestionImporter.read(input));
            } catch (IOException e) {
                throw new ServiceException("读取导入文件失败");
            }
        });
    }

    /**
     * 下载导题模板
     */
    @SaCheckPermission(value = {"gs:exam:edit", "gs:examGlobal:edit"}, mode = SaMode.OR)
    @PostMapping("/import-template")
    public void importTemplate(@PathVariable String scope, HttpServletResponse response) {
        GsExamSpace.of(scope).run(GsExamSpace.EDIT, () -> {
            ExcelUtil.exportExcel(new ArrayList<>(), "考试导题模板", GsExamQuestionImportVo.class, response);
            return null;
        });
    }

    /**
     * 考试记录分页
     */
    @SaCheckPermission(value = {"gs:exam:list", "gs:examGlobal:list"}, mode = SaMode.OR)
    @GetMapping("/papers/{id}/attempts")
    public TableDataInfo<GsExamAttemptVo> attempts(@PathVariable String scope, @PathVariable Long id,
                                                   GsExamAttemptQueryBo bo, PageQuery pageQuery) {
        return recordService.page(GsExamSpace.of(scope), id, bo, pageQuery);
    }

    /**
     * 错题统计
     *
     * @param versionNo 版本号，不传为最近发布的版本
     */
    @SaCheckPermission(value = {"gs:exam:list", "gs:examGlobal:list"}, mode = SaMode.OR)
    @GetMapping("/papers/{id}/stats")
    public R<GsExamStatsVo> stats(@PathVariable String scope, @PathVariable Long id,
                                  @RequestParam(required = false) Integer versionNo) {
        return R.ok(recordService.stats(GsExamSpace.of(scope), id, versionNo));
    }

    /**
     * 重置某位访问员的考试次数
     */
    @SaCheckPermission(value = {"gs:exam:reset", "gs:examGlobal:reset"}, mode = SaMode.OR)
    @Log(title = "考试次数重置", businessType = BusinessType.UPDATE)
    @PostMapping("/papers/{id}/reset")
    public R<Void> reset(@PathVariable String scope, @PathVariable Long id, @Validated @RequestBody GsExamResetBo bo) {
        recordService.reset(GsExamSpace.of(scope), id, bo);
        return R.ok();
    }
}
