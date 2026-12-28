package org.dromara.gs.exam.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.dispatch.service.GsAdmissionService;
import org.dromara.gs.exam.GsExamSpace;
import org.dromara.gs.exam.domain.GsExamAttempt;
import org.dromara.gs.exam.domain.GsExamPaper;
import org.dromara.gs.exam.domain.GsExamPaperVersion;
import org.dromara.gs.exam.domain.vo.GsExamOptionVo;
import org.dromara.gs.exam.engine.ExamStates;
import org.dromara.gs.exam.mapper.GsExamAttemptMapper;
import org.dromara.gs.exam.mapper.GsExamPaperMapper;
import org.dromara.gs.exam.mapper.GsExamPaperVersionMapper;
import org.dromara.gs.round.domain.GsRound;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 轮次与项目考试的衔接：可选的试卷版本、承接人的考试情况、免考。必须在轮次所属租户里调用
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsRoundExamService {

    private final GsExamPaperMapper paperMapper;
    private final GsExamPaperVersionMapper versionMapper;
    private final GsExamAttemptMapper attemptMapper;
    private final GsAdmissionService admissionService;

    /** 本轮是否要通过考试取得准入 */
    public static boolean required(GsRound round) {
        return Boolean.TRUE.equals(round.getAdmissionRequired()) && round.getExamVersionId() != null;
    }

    /** 项目下启用中的试卷的全部已发布版本，同一试卷新版本在前 */
    public List<GsExamOptionVo> options(Long projectId) {
        Map<Long, GsExamPaper> papers = byId(paperMapper.selectList(new LambdaQueryWrapper<GsExamPaper>()
            .select(GsExamPaper::getPaperId, GsExamPaper::getPaperName)
            .eq(GsExamPaper::getScope, GsExamSpace.PROJECT.code())
            .eq(GsExamPaper::getProjectId, projectId)
            .eq(GsExamPaper::getStatus, "0")
            .gt(GsExamPaper::getLatestVersionNo, 0)));
        if (papers.isEmpty()) {
            return List.of();
        }
        return versionMapper.selectList(new LambdaQueryWrapper<GsExamPaperVersion>()
                .select(GsExamPaperVersion::getVersionId, GsExamPaperVersion::getPaperId, GsExamPaperVersion::getVersionNo)
                .in(GsExamPaperVersion::getPaperId, papers.keySet())
                .orderByDesc(GsExamPaperVersion::getPaperId, GsExamPaperVersion::getVersionNo))
            .stream().map(v -> option(v, papers.get(v.getPaperId()))).toList();
    }

    /** 试卷版本属于该项目且启用，否则报错。空值表示不配置考试 */
    public void requireUsable(Long projectId, Long versionId) {
        if (versionId == null) {
            return;
        }
        GsExamPaperVersion v = versionMapper.selectById(versionId);
        GsExamPaper p = v == null ? null : paperMapper.selectById(v.getPaperId());
        if (p == null || !GsExamSpace.PROJECT.code().equals(p.getScope()) || !projectId.equals(p.getProjectId())) {
            throw new ServiceException("考试试卷不存在或不属于该项目");
        }
        if (!"0".equals(p.getStatus())) {
            throw new ServiceException("考试试卷已停用，请重新选择");
        }
    }

    /** 批量取版本对应的试卷名称和版本号，停用的也返回 */
    public Map<Long, GsExamOptionVo> labels(Collection<Long> versionIds) {
        Set<Long> ids = versionIds.stream().filter(id -> id != null).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        List<GsExamPaperVersion> versions = versionMapper.selectList(new LambdaQueryWrapper<GsExamPaperVersion>()
            .select(GsExamPaperVersion::getVersionId, GsExamPaperVersion::getPaperId, GsExamPaperVersion::getVersionNo)
            .in(GsExamPaperVersion::getVersionId, ids));
        if (versions.isEmpty()) {
            return Map.of();
        }
        Map<Long, GsExamPaper> papers = byId(paperMapper.selectList(new LambdaQueryWrapper<GsExamPaper>()
            .select(GsExamPaper::getPaperId, GsExamPaper::getPaperName)
            .in(GsExamPaper::getPaperId, versions.stream().map(GsExamPaperVersion::getPaperId).toList())));
        return versions.stream().collect(Collectors.toMap(GsExamPaperVersion::getVersionId,
            v -> option(v, papers.get(v.getPaperId()))));
    }

    /**
     * 这些访问员在本轮的考试情况。本轮没有配置考试时返回空。
     * 考试中优先继续原试卷，当前版本符合免考时显示可免考；已通过的，由调用方用准入记录覆盖
     */
    public Map<Long, ExamStates.Progress> progress(GsRound round, Collection<Long> visitorIds) {
        if (!required(round) || visitorIds.isEmpty()) {
            return Map.of();
        }
        GsExamPaperVersion v = versionMapper.selectOne(new LambdaQueryWrapper<GsExamPaperVersion>()
            .select(GsExamPaperVersion::getVersionId, GsExamPaperVersion::getPaperId, GsExamPaperVersion::getMaxAttempts)
            .eq(GsExamPaperVersion::getVersionId, round.getExamVersionId()), false);
        if (v == null) {
            return Map.of();
        }
        Map<Long, List<GsExamAttempt>> attempts = attemptMapper.selectList(new LambdaQueryWrapper<GsExamAttempt>()
                .select(GsExamAttempt::getAttemptId, GsExamAttempt::getPaperId, GsExamAttempt::getVisitorId,
                    GsExamAttempt::getVersionId, GsExamAttempt::getStatus,
                    GsExamAttempt::getPassed, GsExamAttempt::getVoided)
                .eq(GsExamAttempt::getRoundId, round.getRoundId())
                .in(GsExamAttempt::getVisitorId, visitorIds))
            .stream().collect(Collectors.groupingBy(GsExamAttempt::getVisitorId));
        Set<Long> reusable = reusableVisitors(v, visitorIds);
        Map<Long, ExamStates.Progress> result = new HashMap<>();
        for (Long id : visitorIds) {
            List<GsExamAttempt> history = attempts.getOrDefault(id, List.of());
            GsExamAttempt ongoing = ExamStates.ongoing(history);
            Long paperId = ongoing == null ? v.getPaperId() : ongoing.getPaperId();
            Long versionId = ongoing == null ? v.getVersionId() : ongoing.getVersionId();
            // 正在进行中的旧版本只需展示考试中，次数仍按旧试卷及该版本统计。
            ExamStates.Progress progress = ExamStates.of(ExamStates.inPaper(history, paperId), versionId, v.getMaxAttempts());
            result.put(id, ExamStates.withReuse(progress, reusable.contains(id)));
        }
        return result;
    }

    /** 试卷开了免考，且此人在本项目通过过本轮使用的这个版本 */
    public boolean reusable(GsRound round, Long visitorId) {
        if (!required(round)) {
            return false;
        }
        return reusableVisitors(versionMapper.selectById(round.getExamVersionId()), List.of(visitorId)).contains(visitorId);
    }

    /** 批量查找通过过同一版本的访问员，前台列表和访问员端复用 */
    private Set<Long> reusableVisitors(GsExamPaperVersion v, Collection<Long> visitorIds) {
        GsExamPaper p = v == null ? null : paperMapper.selectById(v.getPaperId());
        if (p == null || !Boolean.TRUE.equals(p.getReusePassed())) {
            return Set.of();
        }
        return attemptMapper.selectList(new LambdaQueryWrapper<GsExamAttempt>()
                .select(GsExamAttempt::getVisitorId)
                .eq(GsExamAttempt::getVersionId, v.getVersionId())
                .in(GsExamAttempt::getVisitorId, visitorIds)
                .eq(GsExamAttempt::getPassed, true))
            .stream().map(GsExamAttempt::getVisitorId).collect(Collectors.toSet());
    }

    /**
     * 符合免考条件时写入本轮准入，并推进此人待准入的任务
     *
     * @return 是否已按免考处理
     */
    public boolean applyReuse(GsRound round, Long visitorId) {
        if (!reusable(round, visitorId)) {
            return false;
        }
        if (attemptMapper.exists(new LambdaQueryWrapper<GsExamAttempt>()
            .eq(GsExamAttempt::getRoundId, round.getRoundId())
            .eq(GsExamAttempt::getVisitorId, visitorId)
            .eq(GsExamAttempt::getStatus, GsExamAttempt.DOING)
            .eq(GsExamAttempt::getVoided, false))) {
            return false;
        }
        admissionService.pass(round.getRoundId(), visitorId, GsAdmissionService.SOURCE_EXAM, null);
        return true;
    }

    private static Map<Long, GsExamPaper> byId(List<GsExamPaper> papers) {
        return papers.stream().collect(Collectors.toMap(GsExamPaper::getPaperId, Function.identity()));
    }

    private static GsExamOptionVo option(GsExamPaperVersion v, GsExamPaper p) {
        return new GsExamOptionVo(v.getVersionId(), v.getPaperId(), p == null ? null : p.getPaperName(), v.getVersionNo());
    }
}
