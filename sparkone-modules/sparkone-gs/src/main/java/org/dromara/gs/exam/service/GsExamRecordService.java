package org.dromara.gs.exam.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.exam.GsExamSpace;
import org.dromara.gs.exam.domain.GsExamAttempt;
import org.dromara.gs.exam.domain.GsExamPaperVersion;
import org.dromara.gs.exam.domain.bo.GsExamAttemptQueryBo;
import org.dromara.gs.exam.domain.bo.GsExamResetBo;
import org.dromara.gs.exam.domain.vo.GsExamAttemptVo;
import org.dromara.gs.exam.domain.vo.GsExamStatsVo;
import org.dromara.gs.exam.engine.ExamQuestion;
import org.dromara.gs.exam.engine.ExamQuestions;
import org.dromara.gs.exam.mapper.GsExamAttemptMapper;
import org.dromara.gs.exam.mapper.GsExamPaperVersionMapper;
import org.dromara.gs.invitation.domain.GsAdmission;
import org.dromara.gs.invitation.mapper.GsAdmissionMapper;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 考试记录、错题统计与次数重置（后台）。权限和租户边界由 {@link GsExamSpace} 处理
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsExamRecordService {

    private static final TypeReference<List<String>> KEYS = new TypeReference<>() {
    };

    /** 通识考试的轮次为 null，项目考试按轮次确定资格。 */
    private record Candidate(Long visitorId, Long roundId) {
    }

    private final GsExamPaperService paperService;
    private final GsExamAttemptMapper attemptMapper;
    private final GsExamPaperVersionMapper versionMapper;
    private final GsVisitorMapper visitorMapper;
    private final GsRoundMapper roundMapper;
    private final GsAdmissionMapper admissionMapper;
    private final GsAuditLogService auditLogService;

    /** 考试记录分页，新的在前 */
    public TableDataInfo<GsExamAttemptVo> page(GsExamSpace space, Long paperId, GsExamAttemptQueryBo bo, PageQuery pageQuery) {
        return space.run(GsExamSpace.LIST, () -> {
            paperService.require(space, paperId);
            LambdaQueryWrapper<GsExamAttempt> query = new LambdaQueryWrapper<GsExamAttempt>()
                .eq(GsExamAttempt::getPaperId, paperId)
                .eq(bo.getRoundId() != null, GsExamAttempt::getRoundId, bo.getRoundId())
                .eq(bo.getPassed() != null, GsExamAttempt::getPassed, bo.getPassed())
                .eq(bo.getPassed() != null, GsExamAttempt::getStatus, GsExamAttempt.SUBMITTED)
                .orderByDesc(GsExamAttempt::getAttemptId);
            if (StrUtil.isNotBlank(bo.getKeyword())) {
                String term = bo.getKeyword().trim();
                String like = "%" + term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                // 与派店候选人一致：昵称模糊，手机号和姓名只做精确匹配，防止用模糊查询枚举个人信息
                query.exists("select 1 from gs_visitor v where v.visitor_id = gs_exam_attempt.visitor_id"
                    + " and v.del_flag = '0' and (v.nick_name like {0} or v.mobile = {1} or v.real_name = {1})", like, term);
            }
            Page<GsExamAttempt> page = attemptMapper.selectPage(pageQuery.build(), query);
            TableDataInfo<GsExamAttemptVo> info = TableDataInfo.build(toVos(space, paperId, page.getRecords()));
            info.setTotal(page.getTotal());
            return info;
        });
    }

    /** 错题统计。不指定版本时取最近发布的版本 */
    public GsExamStatsVo stats(GsExamSpace space, Long paperId, Integer versionNo) {
        return space.run(GsExamSpace.LIST, () -> {
            int latest = paperService.require(space, paperId).getLatestVersionNo();
            int no = versionNo == null ? latest : versionNo;
            GsExamPaperVersion v = versionMapper.selectOne(new LambdaQueryWrapper<GsExamPaperVersion>()
                .eq(GsExamPaperVersion::getPaperId, paperId).eq(GsExamPaperVersion::getVersionNo, no), false);
            if (v == null) {
                throw new ServiceException(no == 0 ? "试卷还没有发布，暂无统计" : "试卷版本不存在");
            }
            return summarize(v.getVersionNo(), ExamQuestions.read(v.getQuestions()),
                attemptMapper.selectList(new LambdaQueryWrapper<GsExamAttempt>()
                    .select(GsExamAttempt::getVisitorId, GsExamAttempt::getRoundId, GsExamAttempt::getAttemptNo,
                        GsExamAttempt::getPassed, GsExamAttempt::getWrongKeys)
                    .eq(GsExamAttempt::getVersionId, v.getVersionId())
                    .eq(GsExamAttempt::getStatus, GsExamAttempt.SUBMITTED)));
        });
    }

    static GsExamStatsVo summarize(Integer versionNo, List<ExamQuestion> questions, List<GsExamAttempt> attempts) {
        Map<String, Integer> wrong = new HashMap<>();
        Set<Long> visitors = new HashSet<>();
        Set<Long> passed = new HashSet<>();
        Set<Long> firstPassed = new HashSet<>();
        Map<Candidate, GsExamAttempt> first = new HashMap<>();
        for (GsExamAttempt a : attempts) {
            visitors.add(a.getVisitorId());
            if (Boolean.TRUE.equals(a.getPassed())) {
                passed.add(a.getVisitorId());
            }
            // 查询已限定版本和已交卷。版本切换不重编尝试序号，重置也不改变首次交卷历史。
            first.merge(new Candidate(a.getVisitorId(), a.getRoundId()), a,
                (previous, next) -> previous.getAttemptNo() < next.getAttemptNo() ? previous : next);
            if (a.getWrongKeys() != null) {
                QuestionnaireJson.MAPPER.readValue(a.getWrongKeys(), KEYS).forEach(k -> wrong.merge(k, 1, Integer::sum));
            }
        }
        first.values().stream().filter(a -> Boolean.TRUE.equals(a.getPassed()))
            .map(GsExamAttempt::getVisitorId).forEach(firstPassed::add);
        List<GsExamStatsVo.Question> rows = new ArrayList<>(questions.size());
        for (int i = 0; i < questions.size(); i++) {
            ExamQuestion q = questions.get(i);
            rows.add(new GsExamStatsVo.Question(i + 1, q.key(), q.kind(), q.title(), wrong.getOrDefault(q.key(), 0)));
        }
        return new GsExamStatsVo(versionNo, visitors.size(), passed.size(), firstPassed.size(), attempts.size(), rows);
    }

    /** 重置次数：之前的记录保留，但不再计入已考次数。已通过的不需要重置 */
    @Transactional(rollbackFor = Exception.class)
    public void reset(GsExamSpace space, Long paperId, GsExamResetBo bo) {
        space.run(GsExamSpace.RESET, () -> {
            paperService.requireWritable(space, paperId);
            if (space == GsExamSpace.PROJECT && bo.getRoundId() == null) {
                throw new ServiceException("请选择要重置的轮次");
            }
            Long roundId = space == GsExamSpace.GLOBAL ? null : bo.getRoundId();
            // 与开考、交卷共用同一把锁，避免重置和交卷交错
            admissionMapper.lockKey(GsAppExamService.lockKey(roundId, bo.getVisitorId()));
            Set<Candidate> passed = passedCandidates(space, paperId, Set.of(bo.getVisitorId()),
                roundId == null ? Set.of() : Set.of(roundId));
            if (passed.contains(new Candidate(bo.getVisitorId(), roundId))) {
                throw new ServiceException("该访问员已通过考试，不需要重置");
            }
            int rows = attemptMapper.update(null, new LambdaUpdateWrapper<GsExamAttempt>()
                .eq(GsExamAttempt::getPaperId, paperId)
                .eq(GsExamAttempt::getVisitorId, bo.getVisitorId())
                .eq(roundId != null, GsExamAttempt::getRoundId, roundId)
                .isNull(roundId == null, GsExamAttempt::getRoundId)
                .eq(GsExamAttempt::getStatus, GsExamAttempt.SUBMITTED)
                .eq(GsExamAttempt::getVoided, false)
                .set(GsExamAttempt::getVoided, true));
            if (rows == 0) {
                throw new ServiceException("没有需要重置的考试次数");
            }
            Map<String, Object> after = new HashMap<>();
            after.put("visitorId", bo.getVisitorId());
            after.put("roundId", roundId);
            after.put("voided", rows);
            auditLogService.record(GsAuditLogService.BIZ_EXAM, paperId, "reset", null, after, null);
            return null;
        });
    }

    /**
     * 查询已经通过考试或本轮准入的人。展示和重置都使用这套规则；查询不受记录列表过滤及分页限制。
     */
    private Set<Candidate> passedCandidates(GsExamSpace space, Long paperId, Set<Long> visitorIds, Set<Long> roundIds) {
        boolean project = space == GsExamSpace.PROJECT;
        if (project && roundIds.isEmpty()) {
            return Set.of();
        }
        Set<Candidate> passed = attemptMapper.selectList(new LambdaQueryWrapper<GsExamAttempt>()
                .select(GsExamAttempt::getVisitorId, GsExamAttempt::getRoundId)
                .eq(GsExamAttempt::getPaperId, paperId)
                .in(GsExamAttempt::getVisitorId, visitorIds)
                .in(project, GsExamAttempt::getRoundId, roundIds)
                .isNull(!project, GsExamAttempt::getRoundId)
                .eq(GsExamAttempt::getPassed, true))
            .stream().map(a -> new Candidate(a.getVisitorId(), a.getRoundId())).collect(Collectors.toCollection(HashSet::new));
        if (project) {
            admissionMapper.selectList(new LambdaQueryWrapper<GsAdmission>()
                    .select(GsAdmission::getVisitorId, GsAdmission::getRoundId)
                    .in(GsAdmission::getVisitorId, visitorIds)
                    .in(GsAdmission::getRoundId, roundIds)
                    .eq(GsAdmission::getPassed, true))
                .forEach(a -> passed.add(new Candidate(a.getVisitorId(), a.getRoundId())));
        }
        return passed;
    }

    private List<GsExamAttemptVo> toVos(GsExamSpace space, Long paperId, List<GsExamAttempt> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Set<Long> visitorIds = rows.stream().map(GsExamAttempt::getVisitorId).collect(Collectors.toSet());
        Map<Long, GsVisitor> visitors = visitorMapper.selectList(new LambdaQueryWrapper<GsVisitor>()
                .select(GsVisitor::getVisitorId, GsVisitor::getNickName, GsVisitor::getRealName)
                .in(GsVisitor::getVisitorId, visitorIds))
            .stream().collect(Collectors.toMap(GsVisitor::getVisitorId, Function.identity()));
        Set<Long> roundIds = rows.stream().map(GsExamAttempt::getRoundId).filter(id -> id != null).collect(Collectors.toSet());
        Set<Candidate> passed = passedCandidates(space, paperId, visitorIds, roundIds);
        Map<Long, GsRound> rounds = roundIds.isEmpty() ? Map.of() : roundMapper.selectList(new LambdaQueryWrapper<GsRound>()
                .select(GsRound::getRoundId, GsRound::getRoundName).in(GsRound::getRoundId, roundIds))
            .stream().collect(Collectors.toMap(GsRound::getRoundId, Function.identity()));
        Map<Long, Integer> versions = versionMapper.selectList(new LambdaQueryWrapper<GsExamPaperVersion>()
                .select(GsExamPaperVersion::getVersionId, GsExamPaperVersion::getVersionNo)
                .in(GsExamPaperVersion::getVersionId, rows.stream().map(GsExamAttempt::getVersionId).collect(Collectors.toSet())))
            .stream().collect(Collectors.toMap(GsExamPaperVersion::getVersionId, GsExamPaperVersion::getVersionNo));
        return rows.stream().map(a -> {
            GsExamAttemptVo vo = new GsExamAttemptVo();
            vo.setAttemptId(a.getAttemptId());
            vo.setVisitorId(a.getVisitorId());
            GsVisitor v = visitors.get(a.getVisitorId());
            vo.setVisitorName(v == null ? null : StrUtil.blankToDefault(v.getNickName(), v.getRealName()));
            vo.setRoundId(a.getRoundId());
            GsRound r = a.getRoundId() == null ? null : rounds.get(a.getRoundId());
            vo.setRoundName(r == null ? null : r.getRoundName());
            vo.setVersionNo(versions.get(a.getVersionId()));
            vo.setAttemptNo(a.getAttemptNo());
            vo.setStatus(a.getStatus());
            vo.setScore(a.getScore());
            vo.setTotalScore(a.getTotalScore());
            vo.setPassed(a.getPassed());
            vo.setVoided(a.getVoided());
            vo.setCanReset(GsExamAttempt.SUBMITTED.equals(a.getStatus()) && !Boolean.TRUE.equals(a.getPassed())
                && Boolean.FALSE.equals(a.getVoided()) && (space == GsExamSpace.GLOBAL || a.getRoundId() != null)
                && !passed.contains(new Candidate(a.getVisitorId(), a.getRoundId())));
            vo.setStartTime(a.getStartTime());
            vo.setSubmitTime(a.getSubmitTime());
            return vo;
        }).toList();
    }
}
