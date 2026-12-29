package org.dromara.gs.dispatch.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.dispatch.domain.bo.GsAdmissionBo;
import org.dromara.gs.dispatch.domain.bo.GsBatchInviteBo;
import org.dromara.gs.dispatch.domain.bo.GsCandidateBo;
import org.dromara.gs.dispatch.domain.bo.GsInviteBo;
import org.dromara.gs.dispatch.domain.vo.GsAdmissionVo;
import org.dromara.gs.dispatch.domain.vo.GsBatchInviteResultVo;
import org.dromara.gs.dispatch.domain.vo.GsCandidateVo;
import org.dromara.gs.dispatch.domain.vo.GsInvitationVo;
import org.dromara.gs.dispatch.domain.vo.GsInviteResultVo;
import org.dromara.gs.dispatch.service.IGsDispatchService;
import org.dromara.gs.round.domain.vo.GsRoundOptionVo;
import org.dromara.gs.round.service.GsRoundOptionsService;
import org.dromara.gs.task.domain.vo.GsTaskVo;
import org.dromara.gs.task.service.IGsTaskService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 派店（后台）。员工需先切换到品牌租户
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/dispatch")
public class GsDispatchController extends BaseController {

    private final IGsDispatchService dispatchService;
    private final GsRoundOptionsService optionsService;
    private final IGsTaskService taskService;

    /** 派店可选的执行中轮次。 */
    @SaCheckPermission("gs:dispatch:list")
    @GetMapping("/round-options")
    public TableDataInfo<GsRoundOptionVo> roundOptions(@RequestParam(required = false) String keyword, PageQuery pageQuery) {
        return optionsService.dispatchRounds(keyword, pageQuery);
    }

    /** 派店工作台按轮次、城市及门店名称或编码筛选本品牌的任务。 */
    @SaCheckPermission("gs:dispatch:list")
    @GetMapping("/tasks")
    public TableDataInfo<GsTaskVo> tasks(@RequestParam Long roundId, @RequestParam(defaultValue = "true") boolean onlyUnassigned,
                                         @RequestParam(required = false) String city, @RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String stage,
                                         PageQuery pageQuery) {
        if (stage != null) {
            return taskService.selectDispatchStagePage(roundId, stage, city, keyword, pageQuery);
        }
        return taskService.selectDispatchPage(roundId, onlyUnassigned, city, keyword, pageQuery);
    }

    /**
     * 候选人分页（按城市、关键字、认证状态筛选，带本租户统计与重复限制标记）
     */
    @SaCheckPermission("gs:dispatch:list")
    @GetMapping("/candidates")
    public TableDataInfo<GsCandidateVo> candidates(@Validated GsCandidateBo bo, PageQuery pageQuery) {
        return dispatchService.candidates(bo, pageQuery);
    }

    /**
     * 发送邀请，返回每个访问员的结果
     */
    @SaCheckPermission("gs:dispatch:invite")
    @Log(title = "派店邀请", businessType = BusinessType.INSERT)
    @PostMapping("/invite")
    public R<List<GsInviteResultVo>> invite(@Validated @RequestBody GsInviteBo bo) {
        return R.ok(dispatchService.invite(bo));
    }

    /** 向同一名访问员发送本轮多家门店的邀请，逐店返回结果。 */
    @SaCheckPermission("gs:dispatch:invite")
    @Log(title = "批量派店邀请", businessType = BusinessType.INSERT)
    @PostMapping("/batch-invite")
    public R<List<GsBatchInviteResultVo>> batchInvite(@Validated @RequestBody GsBatchInviteBo bo) {
        return R.ok(dispatchService.batchInvite(bo));
    }

    /**
     * 任务的邀请列表
     *
     * @param taskId 任务编号
     */
    @SaCheckPermission("gs:dispatch:list")
    @GetMapping("/invitations")
    public R<List<GsInvitationVo>> invitations(@RequestParam Long taskId) {
        return R.ok(dispatchService.invitations(taskId));
    }

    /**
     * 确认承接人
     *
     * @param invitationId 邀请编号
     */
    @SaCheckPermission("gs:dispatch:select")
    @Log(title = "确认承接人", businessType = BusinessType.UPDATE)
    @PostMapping("/invitations/{invitationId}/select")
    public R<Void> select(@PathVariable Long invitationId) {
        dispatchService.select(invitationId);
        return R.ok();
    }

    /**
     * 撤销邀请
     *
     * @param invitationId 邀请编号
     */
    @SaCheckPermission("gs:dispatch:revoke")
    @Log(title = "撤销邀请", businessType = BusinessType.UPDATE)
    @PostMapping("/invitations/{invitationId}/revoke")
    public R<Void> revoke(@PathVariable Long invitationId) {
        dispatchService.revoke(invitationId);
        return R.ok();
    }

    /**
     * 本轮承接人及准入状态
     *
     * @param roundId 轮次编号
     */
    @SaCheckPermission("gs:dispatch:list")
    @GetMapping("/admissions")
    public R<List<GsAdmissionVo>> admissions(@RequestParam Long roundId) {
        return R.ok(dispatchService.admissions(roundId));
    }

    /**
     * 手工标记准入通过
     */
    @SaCheckPermission("gs:dispatch:admission")
    @Log(title = "标记准入", businessType = BusinessType.UPDATE)
    @PostMapping("/admissions")
    public R<Void> markAdmission(@Validated @RequestBody GsAdmissionBo bo) {
        dispatchService.markAdmission(bo);
        return R.ok();
    }
}
