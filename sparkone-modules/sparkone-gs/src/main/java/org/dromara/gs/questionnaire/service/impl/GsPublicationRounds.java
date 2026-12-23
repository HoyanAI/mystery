package org.dromara.gs.questionnaire.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.questionnaire.domain.GsQuestionnaireVersion;
import org.dromara.gs.questionnaire.domain.vo.GsPublishImpactVo;
import org.dromara.gs.questionnaire.domain.vo.GsPublishImpactVo.RoundImpact;
import org.dromara.gs.questionnaire.mapper.GsQuestionnaireVersionMapper;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 同一份问卷的不同轮次独立判断。发布时和创建新版共用事务，不修改旧版本、答卷或报告。 */
@Component
@RequiredArgsConstructor
class GsPublicationRounds {

    private final GsQuestionnaireVersionMapper versionMapper;
    private final GsRoundMapper roundMapper;
    private final GsTaskMapper taskMapper;
    private final GsAnswerSheetMapper sheetMapper;
    private final GsAuditLogService audit;

    GsPublishImpactVo preview(Long questionnaireId) {
        return inspect(questionnaireId, null);
    }

    GsPublishImpactVo apply(Long questionnaireId, Long newVersionId) {
        return inspect(questionnaireId, newVersionId);
    }

    private GsPublishImpactVo inspect(Long questionnaireId, Long newVersionId) {
        Map<Long, Integer> versions = versionMapper.selectList(new LambdaQueryWrapper<GsQuestionnaireVersion>()
            .select(GsQuestionnaireVersion::getVersionId, GsQuestionnaireVersion::getVersionNo)
            .eq(GsQuestionnaireVersion::getQuestionnaireId, questionnaireId))
            .stream().collect(Collectors.toMap(GsQuestionnaireVersion::getVersionId, GsQuestionnaireVersion::getVersionNo));
        if (versions.isEmpty()) {
            return new GsPublishImpactVo(List.of());
        }
        // 预览不加锁。发布时先固定轮次和任务，沿用增补门店及访问员首次作答的锁顺序，再读最新答卷。
        boolean publishing = newVersionId != null;
        List<GsRound> rounds = roundMapper.selectList(new LambdaQueryWrapper<GsRound>()
            .select(GsRound::getRoundId, GsRound::getRoundName, GsRound::getStatus, GsRound::getVersionId)
            .in(GsRound::getVersionId, versions.keySet())
            .in(GsRound::getStatus, GsRoundStatus.RUNNING, GsRoundStatus.CLOSING)
            .orderByAsc(GsRound::getRoundId).last(publishing, "FOR UPDATE"));
        if (rounds.isEmpty()) {
            return new GsPublishImpactVo(List.of());
        }
        List<GsTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<GsTask>()
            .select(GsTask::getTaskId, GsTask::getRoundId)
            .in(GsTask::getRoundId, rounds.stream().map(GsRound::getRoundId).toList())
            .orderByAsc(GsTask::getTaskId).last(publishing, "FOR UPDATE"));
        Map<Long, Long> taskRounds = tasks.stream().collect(Collectors.toMap(GsTask::getTaskId, GsTask::getRoundId));
        Map<Long, List<GsAnswerSheet>> sheets = new HashMap<>();
        if (!tasks.isEmpty()) {
            // 保留改派前的历史作答。曾经提交过又退回补正的人也算已提交。
            for (GsAnswerSheet sheet : sheetMapper.selectList(new LambdaQueryWrapper<GsAnswerSheet>()
                .select(GsAnswerSheet::getTaskId, GsAnswerSheet::getVisitorId, GsAnswerSheet::getSubmitCount)
                .in(GsAnswerSheet::getTaskId, taskRounds.keySet()))) {
                sheets.computeIfAbsent(taskRounds.get(sheet.getTaskId()), key -> new ArrayList<>()).add(sheet);
            }
        }
        List<RoundImpact> result = new ArrayList<>();
        for (GsRound round : rounds) {
            RoundImpact impact = summarize(round, versions.get(round.getVersionId()), sheets.getOrDefault(round.getRoundId(), List.of()));
            result.add(impact);
            if (publishing && impact.followsPublication()) {
                switchVersion(round, newVersionId);
            }
        }
        return new GsPublishImpactVo(result);
    }

    static RoundImpact summarize(GsRound round, Integer versionNo, List<GsAnswerSheet> sheets) {
        int started = (int) sheets.stream().map(GsAnswerSheet::getVisitorId).distinct().count();
        int submitted = (int) sheets.stream().filter(s -> s.getSubmitCount() != null && s.getSubmitCount() > 0)
            .map(GsAnswerSheet::getVisitorId).distinct().count();
        return new RoundImpact(round.getRoundId(), round.getRoundName(), round.getStatus(), versionNo, started, submitted);
    }

    /** 只换版本引用，保留任务编号、邀请、承接、单价、配置和进度。 */
    private void switchVersion(GsRound round, Long newVersionId) {
        int rows = roundMapper.update(null, new LambdaUpdateWrapper<GsRound>()
            .eq(GsRound::getRoundId, round.getRoundId())
            .eq(GsRound::getStatus, GsRoundStatus.RUNNING)
            .eq(GsRound::getVersionId, round.getVersionId())
            .set(GsRound::getVersionId, newVersionId));
        if (rows != 1) {
            throw new ServiceException("轮次已变化，请刷新后重新发布");
        }
        taskMapper.update(null, new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getRoundId, round.getRoundId())
            .set(GsTask::getVersionId, newVersionId));
        audit.record(GsAuditLogService.BIZ_ROUND, round.getRoundId(), "switch_version",
            Map.of("versionId", round.getVersionId()), Map.of("versionId", newVersionId), "本轮无人填写，随问卷发布更新版本");
    }
}
