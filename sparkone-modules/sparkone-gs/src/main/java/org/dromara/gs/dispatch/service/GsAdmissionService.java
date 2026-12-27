package org.dromara.gs.dispatch.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.invitation.domain.GsAdmission;
import org.dromara.gs.invitation.mapper.GsAdmissionMapper;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskOpenService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 准入通过的唯一写入口：前台手工标记和考试通过都走这里。
 * 只写准入记录而不推进任务，任务会一直停在待准入，所以两步放在一起。
 * 不检查操作人身份，由调用方负责；必须在轮次所属租户里调用
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsAdmissionService {

    /** 来源：前台手工标记 */
    public static final String SOURCE_MANUAL = "manual";
    /** 来源：考试通过 */
    public static final String SOURCE_EXAM = "exam";

    private final GsAdmissionMapper admissionMapper;
    private final GsRoundMapper roundMapper;
    private final GsTaskMapper taskMapper;
    private final GsTaskOpenService openService;
    private final GsAuditLogService auditLogService;

    /**
     * 记录准入通过并推进该访问员本轮的待准入任务。已通过的保留首次的来源和时间，只补推任务
     *
     * @param operator 操作人，考试通过时为空
     */
    @Transactional(rollbackFor = Exception.class)
    public void pass(Long roundId, Long visitorId, String source, Long operator) {
        GsRound round = roundMapper.selectById(roundId);
        if (round == null) {
            throw new ServiceException("轮次不存在");
        }
        if (GsRoundStatus.FINISHED.equals(round.getStatus())) {
            throw new ServiceException("轮次已完结，不能标记准入");
        }
        // 同一人同一轮串行化，避免并发插入撞唯一索引；确认承接时也先拿这把锁
        admissionMapper.lockKey(roundId + ":" + visitorId);
        Date now = new Date();
        GsAdmission exist = admissionMapper.selectOne(new LambdaQueryWrapper<GsAdmission>()
            .eq(GsAdmission::getRoundId, roundId).eq(GsAdmission::getVisitorId, visitorId), false);
        if (exist == null) {
            GsAdmission a = new GsAdmission();
            a.setRoundId(roundId);
            a.setVisitorId(visitorId);
            a.setPassed(true);
            a.setPassedTime(now);
            a.setSource(source);
            a.setOperator(operator);
            admissionMapper.insert(a);
            auditLogService.record(GsAuditLogService.BIZ_ADMISSION, a.getAdmissionId(), "pass", null,
                Map.of("roundId", roundId, "visitorId", visitorId, "source", source), null);
        } else if (!Boolean.TRUE.equals(exist.getPassed())) {
            admissionMapper.update(null, new LambdaUpdateWrapper<GsAdmission>()
                .eq(GsAdmission::getAdmissionId, exist.getAdmissionId())
                .set(GsAdmission::getPassed, true)
                .set(GsAdmission::getPassedTime, now)
                .set(GsAdmission::getSource, source)
                .set(GsAdmission::getOperator, operator));
            auditLogService.record(GsAuditLogService.BIZ_ADMISSION, exist.getAdmissionId(), "pass",
                Map.of("passed", false), Map.of("passed", true, "source", source), null);
        }
        List<GsTask> gated = taskMapper.selectList(new LambdaQueryWrapper<GsTask>()
            .eq(GsTask::getRoundId, roundId)
            .eq(GsTask::getVisitorId, visitorId)
            .eq(GsTask::getStatus, GsTaskStatus.GATED));
        for (GsTask t : gated) {
            openService.tryOpen(t);
        }
    }
}
