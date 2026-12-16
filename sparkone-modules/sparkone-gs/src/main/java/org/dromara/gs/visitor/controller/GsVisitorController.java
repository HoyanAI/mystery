package org.dromara.gs.visitor.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.excel.utils.ExcelUtil;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.visitor.domain.bo.GsVisitorBo;
import org.dromara.gs.visitor.domain.bo.GsVisitorRejectBo;
import org.dromara.gs.visitor.domain.bo.GsVisitorStatusBo;
import org.dromara.gs.visitor.domain.vo.GsVisitorVo;
import org.dromara.gs.visitor.domain.vo.GsVisitorStatusResultVo;
import org.dromara.gs.visitor.service.IGsVisitorService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 访问员管理（后台）。访问员是平台级数据，员工切换租户后看到的相同
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/visitor")
public class GsVisitorController extends BaseController {

    private final IGsVisitorService visitorService;

    /**
     * 访问员分页列表
     */
    @SaCheckPermission("gs:visitor:list")
    @GetMapping("/list")
    public TableDataInfo<GsVisitorVo> list(GsVisitorBo bo, PageQuery pageQuery) {
        return visitorService.selectPage(bo, pageQuery);
    }

    /**
     * 导出访问员列表
     */
    @Log(title = "访问员管理", businessType = BusinessType.EXPORT)
    @SaCheckPermission("gs:visitor:export")
    @PostMapping("/export")
    public void export(GsVisitorBo bo, HttpServletResponse response) {
        List<GsVisitorVo> list = visitorService.selectList(bo);
        ExcelUtil.exportExcel(list, "访问员数据", GsVisitorVo.class, response);
    }

    /**
     * 访问员详情
     *
     * @param visitorId 访问员编号
     */
    @SaCheckPermission("gs:visitor:query")
    @GetMapping("/{visitorId}")
    public R<GsVisitorVo> getInfo(@PathVariable Long visitorId) {
        return R.ok(visitorService.selectById(visitorId));
    }

    /**
     * 认证审核通过
     *
     * @param visitorId 访问员编号
     */
    @SaCheckPermission("gs:visitor:audit")
    @Log(title = "访问员认证审核", businessType = BusinessType.UPDATE)
    @PostMapping("/{visitorId}/approve")
    public R<Void> approve(@PathVariable Long visitorId) {
        visitorService.approve(visitorId);
        return R.ok();
    }

    /**
     * 认证审核驳回，必须填写原因
     *
     * @param visitorId 访问员编号
     */
    @SaCheckPermission("gs:visitor:audit")
    @Log(title = "访问员认证审核", businessType = BusinessType.UPDATE)
    @PostMapping("/{visitorId}/reject")
    public R<Void> reject(@PathVariable Long visitorId, @Validated @RequestBody GsVisitorRejectBo bo) {
        visitorService.reject(visitorId, bo.getReason());
        return R.ok();
    }

    /**
     * 停用或启用访问员（0 正常、1 停用），已拉黑的不能用它修改
     *
     * @param visitorId 访问员编号
     */
    @SaCheckPermission("gs:visitor:edit")
    @Log(title = "访问员管理", businessType = BusinessType.UPDATE)
    @PutMapping("/{visitorId}/status")
    public R<GsVisitorStatusResultVo> changeStatus(@PathVariable Long visitorId, @Validated @RequestBody GsVisitorStatusBo bo) {
        return R.ok(visitorService.changeStatus(visitorId, bo.getStatus(), bo.isConfirmReturnedTasks()));
    }
}
