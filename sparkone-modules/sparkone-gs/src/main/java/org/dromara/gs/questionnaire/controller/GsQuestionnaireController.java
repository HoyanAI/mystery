package org.dromara.gs.questionnaire.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.file.FileUtils;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.questionnaire.domain.bo.GsQuestionnaireBo;
import org.dromara.gs.questionnaire.domain.bo.GsQuestionnaireCloneBo;
import org.dromara.gs.questionnaire.domain.bo.GsQuestionnaireDraftBo;
import org.dromara.gs.questionnaire.domain.bo.GsQuestionnaireTrialBo;
import org.dromara.gs.questionnaire.domain.bo.GsStatusBo;
import org.dromara.gs.questionnaire.domain.vo.GsPublishImpactVo;
import org.dromara.gs.questionnaire.domain.vo.GsPublishResultVo;
import org.dromara.gs.questionnaire.domain.vo.GsQuestionnaireDetailVo;
import org.dromara.gs.questionnaire.domain.vo.GsQuestionnaireVersionVo;
import org.dromara.gs.questionnaire.domain.vo.GsQuestionnaireVo;
import org.dromara.gs.questionnaire.domain.vo.GsTrialResultVo;
import org.dromara.gs.questionnaire.domain.vo.GsVersionDetailVo;
import org.dromara.gs.questionnaire.service.IGsQuestionnaireService;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * 问卷（后台）。员工需先切换到品牌租户。草稿结构可能很大，增改与草稿接口不记录请求体
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/questionnaire")
public class GsQuestionnaireController extends BaseController {

    private final IGsQuestionnaireService questionnaireService;

    /**
     * 问卷分页列表（按项目、名称、状态）
     */
    @SaCheckPermission("gs:questionnaire:list")
    @GetMapping("/list")
    public TableDataInfo<GsQuestionnaireVo> list(GsQuestionnaireBo bo, PageQuery pageQuery) {
        return questionnaireService.selectPage(bo, pageQuery);
    }

    /**
     * 问卷详情（含草稿结构）
     *
     * @param id 问卷编号
     */
    // 设计器页面只授予修改权限（菜单 23060）的员工也要能载入草稿，所以查询或修改权限任一即可
    @SaCheckPermission(value = {"gs:questionnaire:query", "gs:questionnaire:edit"}, mode = SaMode.OR)
    @GetMapping("/{id}")
    public R<GsQuestionnaireDetailVo> getInfo(@PathVariable Long id) {
        return R.ok(questionnaireService.selectById(id));
    }

    /**
     * 新增问卷，返回问卷编号
     */
    @SaCheckPermission("gs:questionnaire:add")
    @Log(title = "问卷", businessType = BusinessType.INSERT, isSaveRequestData = false)
    @PostMapping
    public R<Long> add(@Validated @RequestBody GsQuestionnaireBo bo) {
        return R.ok(questionnaireService.insert(bo));
    }

    /**
     * 修改问卷名称与计分模式
     */
    @SaCheckPermission("gs:questionnaire:edit")
    @Log(title = "问卷", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping
    public R<Void> edit(@Validated @RequestBody GsQuestionnaireBo bo) {
        questionnaireService.update(bo);
        return R.ok();
    }

    /**
     * 保存草稿结构
     *
     * @param id 问卷编号
     */
    @SaCheckPermission("gs:questionnaire:edit")
    @Log(title = "问卷草稿", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    @PutMapping("/{id}/draft")
    public R<Void> saveDraft(@PathVariable Long id, @Validated @RequestBody GsQuestionnaireDraftBo bo) {
        questionnaireService.saveDraft(id, bo.getSchema());
        return R.ok();
    }

    /**
     * 按模板导入题目，追加到草稿末尾
     *
     * @param id   问卷编号
     * @param file Excel 文件
     */
    @SaCheckPermission("gs:questionnaire:edit")
    @Log(title = "问卷导题", businessType = BusinessType.IMPORT, isSaveRequestData = false)
    @PostMapping(value = "/{id}/importQuestions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<Void> importQuestions(@PathVariable Long id, @RequestPart("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw new ServiceException("导入文件不能为空");
        }
        try (InputStream input = file.getInputStream()) {
            return R.ok(questionnaireService.importQuestions(id, input));
        }
    }

    /**
     * 下载题目导入模板
     */
    @SaCheckPermission("gs:questionnaire:edit")
    @PostMapping("/importTemplate")
    public void importTemplate(HttpServletResponse response) throws IOException {
        // 原样返回工作簿，保留录入页的数据验证、填写说明和示例。
        try (InputStream template = new ClassPathResource("templates/gs/questionnaire-import.xlsx").getInputStream()) {
            FileUtils.setAttachmentResponseHeader(response, "题目导入模板.xlsx");
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            template.transferTo(response.getOutputStream());
        }
    }

    /**
     * 试填：用草稿计分，通过时记录试填
     *
     * @param id 问卷编号
     */
    @SaCheckPermission("gs:questionnaire:edit")
    @PostMapping("/{id}/trial")
    public R<GsTrialResultVo> trial(@PathVariable Long id, @RequestBody GsQuestionnaireTrialBo bo) {
        return R.ok(questionnaireService.trial(id, bo.getAnswers()));
    }

    /**
     * 检查并发布
     *
     * @param id 问卷编号
     */
    @SaCheckPermission("gs:questionnaire:publish")
    @Log(title = "问卷发布", businessType = BusinessType.UPDATE, isSaveResponseData = false)
    @PostMapping("/{id}/publish")
    public R<GsPublishResultVo> publish(@PathVariable Long id, @RequestParam(required = false) String versionName) {
        return R.ok(questionnaireService.publish(id, versionName));
    }

    /** 查看本问卷执行中及收尾中的轮次和填写人数 */
    @SaCheckPermission(value = {"gs:questionnaire:edit", "gs:questionnaire:publish"}, mode = SaMode.OR)
    @GetMapping("/{id}/publishImpact")
    public R<GsPublishImpactVo> publishImpact(@PathVariable Long id) {
        return R.ok(questionnaireService.publishImpact(id));
    }

    /**
     * 版本列表
     *
     * @param id 问卷编号
     */
    @SaCheckPermission("gs:questionnaire:query")
    @GetMapping("/{id}/versions")
    public R<List<GsQuestionnaireVersionVo>> versions(@PathVariable Long id) {
        return R.ok(questionnaireService.listVersions(id));
    }

    /**
     * 版本详情：渲染结构与题目表
     *
     * @param versionId 版本编号
     */
    @SaCheckPermission("gs:questionnaire:query")
    @GetMapping("/version/{versionId}")
    public R<GsVersionDetailVo> version(@PathVariable Long versionId) {
        return R.ok(questionnaireService.selectVersion(versionId));
    }

    /**
     * 版本停用与恢复
     *
     * @param versionId 版本编号
     */
    @SaCheckPermission("gs:questionnaire:edit")
    @Log(title = "问卷版本", businessType = BusinessType.UPDATE)
    @PutMapping("/version/{versionId}/status")
    public R<Void> changeVersionStatus(@PathVariable Long versionId, @Validated @RequestBody GsStatusBo bo) {
        questionnaireService.updateVersionStatus(versionId, bo.getStatus());
        return R.ok();
    }

    /**
     * 克隆问卷草稿为新问卷，返回新问卷编号
     *
     * @param id 源问卷编号
     */
    @SaCheckPermission("gs:questionnaire:add")
    @Log(title = "问卷", businessType = BusinessType.INSERT)
    @PostMapping("/{id}/clone")
    public R<Long> clone(@PathVariable Long id, @Validated @RequestBody GsQuestionnaireCloneBo bo) {
        return R.ok(questionnaireService.cloneQuestionnaire(id, bo));
    }

    /**
     * 问卷启用与停用
     *
     * @param id 问卷编号
     */
    @SaCheckPermission("gs:questionnaire:edit")
    @Log(title = "问卷", businessType = BusinessType.UPDATE)
    @PutMapping("/{id}/status")
    public R<Void> changeStatus(@PathVariable Long id, @Validated @RequestBody GsStatusBo bo) {
        questionnaireService.updateStatus(id, bo.getStatus());
        return R.ok();
    }

    /**
     * 删除问卷，从未发布的才能删
     *
     * @param ids 问卷编号串
     */
    @SaCheckPermission("gs:questionnaire:remove")
    @Log(title = "问卷", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public R<Void> remove(@PathVariable Long[] ids) {
        questionnaireService.deleteByIds(List.of(ids));
        return R.ok();
    }
}
