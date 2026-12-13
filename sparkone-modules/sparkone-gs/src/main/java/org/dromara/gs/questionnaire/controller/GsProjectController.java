package org.dromara.gs.questionnaire.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.questionnaire.domain.bo.GsProjectBo;
import org.dromara.gs.questionnaire.domain.bo.GsStatusBo;
import org.dromara.gs.questionnaire.domain.vo.GsProjectVo;
import org.dromara.gs.questionnaire.service.IGsProjectService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 项目（后台）。员工需先切换到品牌租户
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/project")
public class GsProjectController extends BaseController {

    private final IGsProjectService projectService;

    /**
     * 项目分页列表
     */
    @SaCheckPermission("gs:project:list")
    @GetMapping("/list")
    public TableDataInfo<GsProjectVo> list(GsProjectBo bo, PageQuery pageQuery) {
        return projectService.selectPage(bo, pageQuery);
    }

    /**
     * 项目详情
     *
     * @param projectId 项目编号
     */
    @SaCheckPermission("gs:project:query")
    @GetMapping("/{projectId}")
    public R<GsProjectVo> getInfo(@PathVariable Long projectId) {
        return R.ok(projectService.selectById(projectId));
    }

    /**
     * 新增项目
     */
    @SaCheckPermission("gs:project:add")
    @Log(title = "项目", businessType = BusinessType.INSERT)
    @PostMapping
    public R<Void> add(@Validated @RequestBody GsProjectBo bo) {
        projectService.insert(bo);
        return R.ok();
    }

    /**
     * 修改项目
     */
    @SaCheckPermission("gs:project:edit")
    @Log(title = "项目", businessType = BusinessType.UPDATE)
    @PutMapping
    public R<Void> edit(@Validated @RequestBody GsProjectBo bo) {
        projectService.update(bo);
        return R.ok();
    }

    /**
     * 归档与恢复
     *
     * @param projectId 项目编号
     */
    @SaCheckPermission("gs:project:edit")
    @Log(title = "项目", businessType = BusinessType.UPDATE)
    @PutMapping("/{projectId}/status")
    public R<Void> changeStatus(@PathVariable Long projectId, @Validated @RequestBody GsStatusBo bo) {
        projectService.updateStatus(projectId, bo.getStatus());
        return R.ok();
    }

    /**
     * 删除项目，项目下有问卷时不能删
     *
     * @param projectIds 项目编号串
     */
    @SaCheckPermission("gs:project:remove")
    @Log(title = "项目", businessType = BusinessType.DELETE)
    @DeleteMapping("/{projectIds}")
    public R<Void> remove(@PathVariable Long[] projectIds) {
        projectService.deleteByIds(List.of(projectIds));
        return R.ok();
    }
}
