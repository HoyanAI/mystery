package org.dromara.gs.dispatch.service;

import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.dispatch.domain.bo.GsAdmissionBo;
import org.dromara.gs.dispatch.domain.bo.GsBatchInviteBo;
import org.dromara.gs.dispatch.domain.bo.GsCandidateBo;
import org.dromara.gs.dispatch.domain.bo.GsInviteBo;
import org.dromara.gs.dispatch.domain.vo.GsAdmissionVo;
import org.dromara.gs.dispatch.domain.vo.GsBatchInviteResultVo;
import org.dromara.gs.dispatch.domain.vo.GsCandidateVo;
import org.dromara.gs.dispatch.domain.vo.GsInvitationVo;
import org.dromara.gs.dispatch.domain.vo.GsInviteResultVo;

import java.util.List;

/**
 * 派店服务（后台）。员工须先切换到品牌租户，每个方法开头校验
 *
 * @author jin
 */
public interface IGsDispatchService {

    /** 候选人分页：平台上状态正常的访问员，附本租户内的统计与重复限制标记 */
    TableDataInfo<GsCandidateVo> candidates(GsCandidateBo bo, PageQuery pageQuery);

    /** 发送邀请，逐个返回结果 */
    List<GsInviteResultVo> invite(GsInviteBo bo);

    /** 同一轮次多家门店邀请同一人，按所选任务顺序返回结果。 */
    List<GsBatchInviteResultVo> batchInvite(GsBatchInviteBo bo);

    /** 任务的邀请列表 */
    List<GsInvitationVo> invitations(Long taskId);

    /** 确认承接人 */
    void select(Long invitationId);

    /** 撤销邀请 */
    void revoke(Long invitationId);

    /** 本轮承接人及准入状态 */
    List<GsAdmissionVo> admissions(Long roundId);

    /** 手工标记准入通过，并推进该访问员本轮的待准入任务 */
    void markAdmission(GsAdmissionBo bo);
}
