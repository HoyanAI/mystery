package org.dromara.gs.appeal.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.appeal.domain.bo.GsAppealAdjustBo;
import org.dromara.gs.appeal.domain.bo.GsAppealCloseBo;
import org.dromara.gs.appeal.domain.bo.GsAppealNoteBo;
import org.dromara.gs.appeal.domain.bo.GsAppealQueryBo;
import org.dromara.gs.appeal.domain.bo.GsAppealSubmitBo;
import org.dromara.gs.appeal.domain.vo.GsAppealDetailVo;
import org.dromara.gs.appeal.domain.vo.GsAppealPreviewVo;
import org.dromara.gs.appeal.domain.vo.GsAppealVo;
import org.dromara.gs.appeal.service.GsAppealService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.dromara.gs.round.domain.vo.GsRoundOptionVo;
import org.springframework.web.bind.annotation.RestController;

/**
 * 申诉（员工与客户共用）。员工须先切换到品牌租户；客户按门店范围，只能看到授权门店的申诉；访问员不能调用。
 * 客户的发起、撤回、确认共用 gs:appeal:submit；受理与核查 gs:appeal:check；驳回、改分、预览 gs:appeal:decide；员工关闭 gs:appeal:close
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/appeal")
public class GsAppealController extends BaseController {

    private final GsAppealService appealService;

    /**
     * 发起申诉（客户）
     */
    @SaCheckPermission("gs:appeal:submit")
    @Log(title = "申诉", businessType = BusinessType.INSERT)
    @PostMapping
    public R<GsAppealVo> submit(@Valid @RequestBody GsAppealSubmitBo bo) {
        return R.ok(appealService.submit(bo));
    }

    /**
     * 申诉分页列表
     */
    @SaCheckPermission("gs:appeal:list")
    @GetMapping("/list")
    public TableDataInfo<GsAppealVo> list(GsAppealQueryBo bo, PageQuery pageQuery) {
        return appealService.list(bo, pageQuery);
    }

    /** 仅列出有当前账号可见工单的轮次。 */
    @SaCheckPermission("gs:appeal:list")
    @GetMapping("/round-options")
    public TableDataInfo<GsRoundOptionVo> roundOptions(@RequestParam(required = false) String keyword, PageQuery pageQuery) {
        return appealService.roundOptions(keyword, pageQuery);
    }

    /**
     * 申诉详情
     *
     * @param id 申诉编号
     */
    @SaCheckPermission("gs:appeal:query")
    @GetMapping("/{id}")
    public R<GsAppealDetailVo> detail(@PathVariable Long id) {
        return R.ok(appealService.detail(id));
    }

    /**
     * 撤回（客户，已提交、营运核查中）
     */
    @SaCheckPermission("gs:appeal:submit")
    @Log(title = "申诉撤回", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/withdraw")
    public R<Void> withdraw(@PathVariable Long id) {
        appealService.withdraw(id);
        return R.ok();
    }

    /**
     * 确认结案（客户，已驳回、已改分）
     */
    @SaCheckPermission("gs:appeal:submit")
    @Log(title = "申诉确认", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/confirm")
    public R<Void> confirm(@PathVariable Long id) {
        appealService.confirm(id);
        return R.ok();
    }

    /**
     * 受理（员工，已提交 → 营运核查中）
     */
    @SaCheckPermission("gs:appeal:check")
    @Log(title = "申诉受理", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/accept")
    public R<Void> accept(@PathVariable Long id) {
        appealService.accept(id);
        return R.ok();
    }

    /**
     * 核查完成（员工，营运核查中 → 待 AM 裁定）
     */
    @SaCheckPermission("gs:appeal:check")
    @Log(title = "申诉核查", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/check")
    public R<Void> check(@PathVariable Long id, @Valid @RequestBody GsAppealNoteBo bo) {
        appealService.check(id, bo);
        return R.ok();
    }

    /**
     * 驳回（员工，待 AM 裁定 → 已驳回，原因必填）
     */
    @SaCheckPermission("gs:appeal:decide")
    @Log(title = "申诉驳回", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/reject")
    public R<Void> reject(@PathVariable Long id, @Valid @RequestBody GsAppealNoteBo bo) {
        appealService.reject(id, bo);
        return R.ok();
    }

    /**
     * 改分（员工，待 AM 裁定 → 已改分），生成新的报告版本
     */
    @SaCheckPermission("gs:appeal:decide")
    @Log(title = "申诉改分", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/adjust")
    public R<GsAppealDetailVo> adjust(@PathVariable Long id, @Valid @RequestBody GsAppealAdjustBo bo) {
        return R.ok(appealService.adjust(id, bo));
    }

    /**
     * 改分预览（员工，不保存）
     */
    @SaCheckPermission("gs:appeal:decide")
    @PostMapping("/{id}/preview")
    public R<GsAppealPreviewVo> preview(@PathVariable Long id, @Valid @RequestBody GsAppealAdjustBo bo) {
        return R.ok(appealService.preview(id, bo));
    }

    /**
     * 员工直接关闭（任何未关闭状态，原因必填）
     */
    @SaCheckPermission("gs:appeal:close")
    @Log(title = "申诉关闭", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/close")
    public R<Void> close(@PathVariable Long id, @Valid @RequestBody GsAppealCloseBo bo) {
        appealService.closeByStaff(id, bo);
        return R.ok();
    }
}
