package org.dromara.gs.exam.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import org.dromara.common.core.constant.TenantConstants;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.common.VisitorScope;
import org.dromara.gs.dispatch.service.GsAdmissionService;
import org.dromara.gs.exam.domain.GsExamAttempt;
import org.dromara.gs.exam.domain.GsExamMaterial;
import org.dromara.gs.exam.domain.GsExamMaterialView;
import org.dromara.gs.exam.domain.GsExamPaper;
import org.dromara.gs.exam.domain.GsExamPaperVersion;
import org.dromara.gs.exam.domain.vo.GsAppExamPaperVo;
import org.dromara.gs.exam.domain.vo.GsAppExamResultVo;
import org.dromara.gs.exam.domain.vo.GsAppExamVo;
import org.dromara.gs.exam.engine.ExamGrader;
import org.dromara.gs.exam.engine.ExamQuestion;
import org.dromara.gs.exam.engine.ExamQuestions;
import org.dromara.gs.exam.engine.ExamStates;
import org.dromara.gs.exam.mapper.GsExamAttemptMapper;
import org.dromara.gs.exam.mapper.GsExamMaterialViewMapper;
import org.dromara.gs.exam.mapper.GsExamPaperMapper;
import org.dromara.gs.exam.mapper.GsExamPaperVersionMapper;
import org.dromara.gs.invitation.GsInvitationStatus;
import org.dromara.gs.invitation.domain.GsAdmission;
import org.dromara.gs.invitation.domain.GsInvitation;
import org.dromara.gs.invitation.mapper.GsAdmissionMapper;
import org.dromara.gs.invitation.mapper.GsInvitationMapper;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.dromara.system.domain.SysTenant;
import org.dromara.system.mapper.SysTenantMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 访问员端考试：看材料、开考、交卷、看结果。通识考试与项目考试共用。
 * <p>
 * 访问员没有租户：项目考试先按本人的邀请找到轮次和租户，通识考试固定在默认租户，之后的读写都在该租户里执行。
 * 正确答案只在服务端使用，下发的题目一律经过 {@link ExamQuestion#forVisitor()}
 *
 * @author jin
 */
@Service
public class GsAppExamService {

    public static final String GLOBAL = "global";
    /** 接受邀请后就可以考，不必等前台确认承接人 */
    private static final List<String> INVITED = List.of(GsInvitationStatus.ACCEPTED, GsInvitationStatus.SELECTED);
    private static final List<String> ROUND_OPEN = List.of(GsRoundStatus.RUNNING, GsRoundStatus.CLOSING);
    private static final int MAX_ROUNDS = 50;
    private static final TypeReference<Map<String, List<String>>> ANSWERS = new TypeReference<>() {
    };
    private static final TypeReference<List<String>> KEYS = new TypeReference<>() {
    };

    /** 一场考试：通识考试时 round 为空 */
    private record Exam(String tenantId, GsRound round, GsExamPaperVersion version, Long visitorId) {

        String target() {
            return round == null ? GLOBAL : String.valueOf(round.getRoundId());
        }

        Long roundId() {
            return round == null ? null : round.getRoundId();
        }
    }

    private final GsExamPaperMapper paperMapper;
    private final GsExamPaperVersionMapper versionMapper;
    private final GsExamAttemptMapper attemptMapper;
    private final GsExamMaterialViewMapper viewMapper;
    private final GsExamMaterialService materialService;
    private final GsRoundExamService roundExamService;
    private final GsGlobalExamGate globalGate;
    private final GsAdmissionService admissionService;
    private final GsAdmissionMapper admissionMapper;
    private final GsInvitationMapper invitationMapper;
    private final GsRoundMapper roundMapper;
    private final GsVisitorMapper visitorMapper;
    private final SysTenantMapper tenantMapper;
    private final TransactionTemplate tx;

    public GsAppExamService(GsExamPaperMapper paperMapper, GsExamPaperVersionMapper versionMapper,
                            GsExamAttemptMapper attemptMapper, GsExamMaterialViewMapper viewMapper,
                            GsExamMaterialService materialService, GsRoundExamService roundExamService,
                            GsGlobalExamGate globalGate, GsAdmissionService admissionService,
                            GsAdmissionMapper admissionMapper, GsInvitationMapper invitationMapper,
                            GsRoundMapper roundMapper, GsVisitorMapper visitorMapper, SysTenantMapper tenantMapper,
                            PlatformTransactionManager transactionManager) {
        this.paperMapper = paperMapper;
        this.versionMapper = versionMapper;
        this.attemptMapper = attemptMapper;
        this.viewMapper = viewMapper;
        this.materialService = materialService;
        this.roundExamService = roundExamService;
        this.globalGate = globalGate;
        this.admissionService = admissionService;
        this.admissionMapper = admissionMapper;
        this.invitationMapper = invitationMapper;
        this.roundMapper = roundMapper;
        this.visitorMapper = visitorMapper;
        this.tenantMapper = tenantMapper;
        this.tx = new TransactionTemplate(transactionManager);
    }

    // ---------------------------------------------------------------- 查看

    /** 本人当前相关的考试：还没通过的通识考试，以及已接受邀请的轮次（含已通过的，供页面显示状态） */
    public List<GsAppExamVo> list() {
        Long visitorId = VisitorScope.requireVisitorId();
        List<GsAppExamVo> result = new ArrayList<>();
        GsVisitor visitor = visitorMapper.selectById(visitorId);
        if (visitor != null && GsGlobalExamGate.needed(visitor)) {
            GsExamPaperVersion v = globalGate.current();
            if (v != null) {
                result.add(describe(new Exam(TenantConstants.DEFAULT_TENANT_ID, null, v, visitorId), false));
            }
        }
        // 同一轮可能有多条邀请，按轮次去重
        Map<Long, String> tenantByRound = new LinkedHashMap<>();
        VisitorScope.listOwned(invitationMapper, new LambdaQueryWrapper<GsInvitation>()
                .select(GsInvitation::getRoundId, GsInvitation::getTenantId)
                .in(GsInvitation::getStatus, INVITED)
                .exists("select 1 from gs_round r where r.round_id = gs_invitation.round_id"
                    + " and r.exam_version_id is not null and r.admission_required and r.status in ('running', 'closing')")
                .orderByDesc(GsInvitation::getInvitationId), GsInvitation::getVisitorId)
            .forEach(i -> tenantByRound.putIfAbsent(i.getRoundId(), i.getTenantId()));
        tenantByRound.entrySet().stream().limit(MAX_ROUNDS).forEach(e -> {
            Exam exam = roundExam(e.getValue(), e.getKey(), visitorId);
            if (exam != null) {
                result.add(describe(exam, false));
            }
        });
        return result;
    }

    /** 一场考试的说明、材料和当前情况 */
    public GsAppExamVo overview(String target) {
        return describe(resolve(target), true);
    }

    /** 打开材料：记录本人已打开，返回查看地址 */
    public String openMaterial(String target, Long materialId) {
        Exam exam = resolve(target);
        return TenantHelper.dynamic(exam.tenantId(), () -> {
            GsExamMaterial m = requireMaterial(exam, materialId);
            if (!viewedIds(exam.visitorId(), List.of(materialId)).contains(materialId)) {
                GsExamMaterialView view = new GsExamMaterialView();
                view.setVisitorId(exam.visitorId());
                view.setMaterialId(materialId);
                view.setViewTime(new Date());
                try {
                    viewMapper.insert(view);
                } catch (DuplicateKeyException e) {
                    // 连点两次时另一次已经记录
                }
            }
            String url = materialService.presign(m);
            return url != null ? url : "/gs/m/exams/" + exam.target() + "/materials/" + materialId + "/content";
        });
    }

    /** 供本地存储的内容接口使用：只能看本人这场考试的材料 */
    public GsExamMaterial requireReadable(String target, Long materialId) {
        Exam exam = resolve(target);
        return TenantHelper.dynamic(exam.tenantId(), () -> requireMaterial(exam, materialId));
    }

    // ---------------------------------------------------------------- 考试

    /** 开考。已有考到一半的就继续那一次 */
    public GsAppExamPaperVo start(String target) {
        Exam exam = resolve(target);
        return write(exam.tenantId(), lockKey(exam.roundId(), exam.visitorId()), () -> {
            requireNormal(exam.visitorId());
            GsAppExamVo now = describeInTenant(exam, true);
            switch (now.getState()) {
                case ExamStates.PASSED -> throw new ServiceException("你已通过该考试，不需要再考");
                case ExamStates.REUSABLE -> throw new ServiceException("你已通过同版本考试，本轮免考，请返回领取资格");
                case ExamStates.EXHAUSTED -> throw new ServiceException("考试次数已用完，请联系工作人员");
                case ExamStates.DOING -> {
                    return paper(attemptMapper.selectById(now.getAttemptId()));
                }
                default -> {
                }
            }
            if (now.getMaterials().stream().anyMatch(m -> !m.viewed())) {
                throw new ServiceException("请先看完全部培训材料");
            }
            GsExamAttempt a = new GsExamAttempt();
            a.setAttemptId(IdWorker.getId());
            a.setPaperId(exam.version().getPaperId());
            a.setVersionId(exam.version().getVersionId());
            a.setVisitorId(exam.visitorId());
            a.setRoundId(exam.roundId());
            a.setAttemptNo(attempts(exam).stream().mapToInt(GsExamAttempt::getAttemptNo).max().orElse(0) + 1);
            a.setStatus(GsExamAttempt.DOING);
            a.setPassed(false);
            a.setVoided(false);
            a.setStartTime(new Date());
            attemptMapper.insert(a);
            return paper(a);
        });
    }

    /** 继续考试：重新取本人这次考试的题目 */
    public GsAppExamPaperVo resume(Long attemptId) {
        GsExamAttempt owned = requireOwned(attemptId);
        if (!GsExamAttempt.DOING.equals(owned.getStatus())) {
            throw new ServiceException("本次考试已交卷");
        }
        return TenantHelper.dynamic(owned.getTenantId(), () -> paper(owned));
    }

    /** 领取免考资格 */
    public void claim(String target) {
        Exam exam = resolve(target);
        if (exam.round() == null) {
            throw new ServiceException("通识考试不支持免考");
        }
        write(exam.tenantId(), lockKey(exam.roundId(), exam.visitorId()), () -> {
            requireNormal(exam.visitorId());
            if (!roundExamService.applyReuse(exam.round(), exam.visitorId())) {
                throw new ServiceException("不符合免考条件，请参加考试");
            }
            return null;
        });
    }

    /** 交卷判分。重复交卷返回第一次的结果，不会重复判分 */
    public GsAppExamResultVo submit(Long attemptId, Map<String, List<String>> answers) {
        GsExamAttempt owned = requireOwned(attemptId);
        return write(owned.getTenantId(), lockKey(owned.getRoundId(), owned.getVisitorId()), () -> {
            GsExamAttempt a = attemptMapper.selectById(attemptId);
            GsExamPaperVersion v = versionMapper.selectById(a.getVersionId());
            if (GsExamAttempt.SUBMITTED.equals(a.getStatus())) {
                return result(a, v);
            }
            requireNormal(a.getVisitorId());
            List<ExamQuestion> questions = ExamQuestions.read(v.getQuestions());
            Map<String, List<String>> checked = ExamQuestions.checkAnswers(questions, answers);
            ExamGrader.Result graded = ExamGrader.grade(questions, checked, v.getPassRate());
            a.setStatus(GsExamAttempt.SUBMITTED);
            a.setAnswers(QuestionnaireJson.write(checked));
            a.setWrongKeys(QuestionnaireJson.write(graded.wrongKeys()));
            a.setScore(graded.score());
            a.setTotalScore(graded.total());
            a.setPassed(graded.passed());
            a.setSubmitTime(new Date());
            int rows = attemptMapper.update(null, new LambdaUpdateWrapper<GsExamAttempt>()
                .eq(GsExamAttempt::getAttemptId, attemptId)
                .eq(GsExamAttempt::getStatus, GsExamAttempt.DOING)
                .set(GsExamAttempt::getStatus, a.getStatus())
                .set(GsExamAttempt::getAnswers, a.getAnswers())
                .set(GsExamAttempt::getWrongKeys, a.getWrongKeys())
                .set(GsExamAttempt::getScore, a.getScore())
                .set(GsExamAttempt::getTotalScore, a.getTotalScore())
                .set(GsExamAttempt::getPassed, a.getPassed())
                .set(GsExamAttempt::getSubmitTime, a.getSubmitTime()));
            if (rows == 0) {
                throw new ServiceException("考试状态已变化，请刷新");
            }
            if (graded.passed()) {
                onPassed(a);
            }
            return result(a, v);
        });
    }

    /** 本人某次考试的结果 */
    public GsAppExamResultVo resultOf(Long attemptId) {
        GsExamAttempt owned = requireOwned(attemptId);
        if (!GsExamAttempt.SUBMITTED.equals(owned.getStatus())) {
            throw new ServiceException("本次考试还没有交卷");
        }
        return TenantHelper.dynamic(owned.getTenantId(), () -> result(owned, versionMapper.selectById(owned.getVersionId())));
    }

    /** 通过后的动作：项目考试写本轮准入并推进任务，通识考试记在访问员上 */
    private void onPassed(GsExamAttempt a) {
        if (a.getRoundId() != null) {
            admissionService.pass(a.getRoundId(), a.getVisitorId(), GsAdmissionService.SOURCE_EXAM, null);
            return;
        }
        visitorMapper.update(null, new LambdaUpdateWrapper<GsVisitor>()
            .eq(GsVisitor::getVisitorId, a.getVisitorId())
            .isNull(GsVisitor::getExamPassedTime)
            .set(GsVisitor::getExamPassedTime, a.getSubmitTime())
            .set(GsVisitor::getExamVersionId, a.getVersionId()));
    }

    // ---------------------------------------------------------------- 定位与检查

    /** 路径里的轮次编号（雪花编号为 19 位），不是合法编号时返回 null */
    private static Long roundIdOf(String target) {
        try {
            return target.matches("\\d+") ? Long.valueOf(target) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 按路径标识找到本人可参加的考试。没有接受邀请、轮次没配考试等情况都按不存在处理 */
    private Exam resolve(String target) {
        Long visitorId = VisitorScope.requireVisitorId();
        Exam exam = null;
        if (GLOBAL.equals(target)) {
            GsExamPaperVersion v = globalGate.current();
            exam = v == null ? null : new Exam(TenantConstants.DEFAULT_TENANT_ID, null, v, visitorId);
        } else if (roundIdOf(target) != null) {
            List<GsInvitation> invitations = VisitorScope.listOwned(invitationMapper,
                new LambdaQueryWrapper<GsInvitation>()
                    .select(GsInvitation::getInvitationId, GsInvitation::getTenantId)
                    .eq(GsInvitation::getRoundId, roundIdOf(target))
                    .in(GsInvitation::getStatus, INVITED)
                    .last("limit 1"), GsInvitation::getVisitorId);
            exam = invitations.isEmpty() ? null
                : roundExam(invitations.get(0).getTenantId(), Long.valueOf(target), visitorId);
        }
        if (exam == null) {
            throw new ServiceException("考试不存在或已结束");
        }
        return exam;
    }

    private Exam roundExam(String tenantId, Long roundId, Long visitorId) {
        return TenantHelper.dynamic(tenantId, () -> {
            GsRound round = roundMapper.selectById(roundId);
            if (round == null || !GsRoundExamService.required(round) || !ROUND_OPEN.contains(round.getStatus())) {
                return null;
            }
            GsExamPaperVersion v = versionMapper.selectById(round.getExamVersionId());
            return v == null ? null : new Exam(tenantId, round, v, visitorId);
        });
    }

    /** 本人的考试记录；不存在与不是本人的一样处理 */
    private GsExamAttempt requireOwned(Long attemptId) {
        GsExamAttempt a = VisitorScope.oneOwned(attemptMapper,
            new LambdaQueryWrapper<GsExamAttempt>().eq(GsExamAttempt::getAttemptId, attemptId), GsExamAttempt::getVisitorId);
        if (a == null) {
            throw new ServiceException("考试记录不存在");
        }
        return a;
    }

    private GsExamMaterial requireMaterial(Exam exam, Long materialId) {
        if (!GsExamMaterialService.readIds(exam.version().getMaterials()).contains(materialId)) {
            throw new ServiceException("培训材料不存在");
        }
        return materialService.listSaved(exam.version().getPaperId(), List.of(materialId)).stream().findFirst()
            .orElseThrow(() -> new ServiceException("培训材料不存在"));
    }

    private void requireNormal(Long visitorId) {
        GsVisitor v = visitorMapper.selectById(visitorId);
        if (v == null || !GsVisitorConstants.STATUS_NORMAL.equals(v.getStatus())) {
            throw new ServiceException("账号状态异常，不能参加考试");
        }
    }

    /** 与准入标记、确认承接共用同一把锁（轮次加访问员）；通识考试按访问员加锁 */
    static String lockKey(Long roundId, Long visitorId) {
        return (roundId == null ? "exam-global" : roundId) + ":" + visitorId;
    }

    private <T> T write(String tenantId, String lockKey, java.util.function.Supplier<T> body) {
        return TenantHelper.dynamic(tenantId, () -> tx.execute(s -> {
            admissionMapper.lockKey(lockKey);
            return body.get();
        }));
    }

    // ---------------------------------------------------------------- 组装（在考试所属租户里）

    private GsAppExamVo describe(Exam exam, boolean withMaterials) {
        return TenantHelper.dynamic(exam.tenantId(), () -> describeInTenant(exam, withMaterials));
    }

    private GsAppExamVo describeInTenant(Exam exam, boolean withMaterials) {
        GsExamPaperVersion v = exam.version();
        List<GsExamAttempt> attempts = attempts(exam);
        ExamStates.Progress progress = ExamStates.of(attempts, v.getVersionId(), v.getMaxAttempts());
        GsAppExamVo vo = new GsAppExamVo();
        vo.setTarget(exam.target());
        GsExamPaper paper = paperMapper.selectById(v.getPaperId());
        vo.setPaperName(paper == null ? null : paper.getPaperName());
        vo.setState(state(exam, progress));
        vo.setQuestionCount(ExamQuestions.read(v.getQuestions()).size());
        vo.setPassRate(v.getPassRate());
        vo.setMaxAttempts(v.getMaxAttempts());
        vo.setUsedAttempts(progress.used());
        for (GsExamAttempt a : attempts) {
            if (GsExamAttempt.DOING.equals(a.getStatus())) {
                vo.setAttemptId(a.getAttemptId());
            }
        }
        attempts.stream().filter(a -> GsExamAttempt.SUBMITTED.equals(a.getStatus()))
            .max(Comparator.comparing((GsExamAttempt a) -> Boolean.TRUE.equals(a.getPassed()))
                .thenComparing(GsExamAttempt::getAttemptNo))
            .ifPresent(a -> vo.setLastAttemptId(a.getAttemptId()));
        if (exam.round() != null) {
            vo.setRoundName(exam.round().getRoundName());
            SysTenant tenant = tenantMapper.selectOne(new LambdaQueryWrapper<SysTenant>()
                .select(SysTenant::getCompanyName).eq(SysTenant::getTenantId, exam.tenantId()), false);
            vo.setTenantName(tenant == null ? null : tenant.getCompanyName());
        }
        if (withMaterials) {
            List<GsExamMaterial> materials = materialService.listSaved(v.getPaperId(),
                GsExamMaterialService.readIds(v.getMaterials()));
            Set<Long> viewed = viewedIds(exam.visitorId(), materials.stream().map(GsExamMaterial::getMaterialId).toList());
            vo.setMaterials(materials.stream().map(m -> new GsAppExamVo.Material(m.getMaterialId(), m.getTitle(),
                m.getKind(), m.getFileSize(), viewed.contains(m.getMaterialId()))).toList());
        }
        return vo;
    }

    /** 是否通过以准入记录和访问员上的通过时间为准，这样前台手工标记和老用户豁免也算通过 */
    private String state(Exam exam, ExamStates.Progress progress) {
        if (exam.round() == null) {
            GsVisitor visitor = visitorMapper.selectById(exam.visitorId());
            return visitor == null || !GsGlobalExamGate.needed(visitor) ? ExamStates.PASSED : progress.state();
        }
        boolean passed = admissionMapper.exists(new LambdaQueryWrapper<GsAdmission>()
            .eq(GsAdmission::getRoundId, exam.roundId())
            .eq(GsAdmission::getVisitorId, exam.visitorId())
            .eq(GsAdmission::getPassed, true));
        if (passed) {
            return ExamStates.PASSED;
        }
        return roundExamService.reusable(exam.round(), exam.visitorId()) ? ExamStates.REUSABLE : progress.state();
    }

    private List<GsExamAttempt> attempts(Exam exam) {
        return attemptMapper.selectList(new LambdaQueryWrapper<GsExamAttempt>()
            .select(GsExamAttempt::getAttemptId, GsExamAttempt::getVersionId, GsExamAttempt::getAttemptNo,
                GsExamAttempt::getStatus, GsExamAttempt::getPassed, GsExamAttempt::getVoided)
            .eq(GsExamAttempt::getPaperId, exam.version().getPaperId())
            .eq(GsExamAttempt::getVisitorId, exam.visitorId())
            .eq(exam.round() != null, GsExamAttempt::getRoundId, exam.roundId())
            .isNull(exam.round() == null, GsExamAttempt::getRoundId));
    }

    private Set<Long> viewedIds(Long visitorId, List<Long> materialIds) {
        return materialIds.isEmpty() ? Set.of() : viewMapper.selectList(new LambdaQueryWrapper<GsExamMaterialView>()
                .select(GsExamMaterialView::getMaterialId)
                .eq(GsExamMaterialView::getVisitorId, visitorId)
                .in(GsExamMaterialView::getMaterialId, materialIds))
            .stream().map(GsExamMaterialView::getMaterialId).collect(Collectors.toSet());
    }

    private GsAppExamPaperVo paper(GsExamAttempt a) {
        GsExamPaperVersion v = versionMapper.selectById(a.getVersionId());
        GsExamPaper p = paperMapper.selectById(a.getPaperId());
        return new GsAppExamPaperVo(a.getAttemptId(), targetOf(a), p == null ? null : p.getPaperName(), a.getAttemptNo(),
            orderedQuestions(a, v).stream().map(ExamQuestion::forVisitor).toList());
    }

    private static GsAppExamResultVo result(GsExamAttempt a, GsExamPaperVersion v) {
        List<ExamQuestion> questions = orderedQuestions(a, v);
        Set<String> wrongKeys = new HashSet<>(a.getWrongKeys() == null ? List.of()
            : QuestionnaireJson.MAPPER.readValue(a.getWrongKeys(), KEYS));
        Map<String, List<String>> chosen = a.getAnswers() == null ? Map.of()
            : QuestionnaireJson.MAPPER.readValue(a.getAnswers(), ANSWERS);
        List<GsAppExamResultVo.Wrong> wrong = new ArrayList<>();
        List<GsAppExamResultVo.Review> review = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            ExamQuestion q = questions.get(i);
            if (wrongKeys.contains(q.key())) {
                wrong.add(new GsAppExamResultVo.Wrong(i + 1, q.title()));
            }
            review.add(new GsAppExamResultVo.Review(i + 1, q.kind(), q.title(), q.options(), q.answer(),
                chosen.getOrDefault(q.key(), List.of()), q.analysis()));
        }
        GsAppExamResultVo vo = new GsAppExamResultVo();
        vo.setAttemptId(a.getAttemptId());
        vo.setTarget(targetOf(a));
        vo.setAttemptNo(a.getAttemptNo());
        vo.setScore(a.getScore());
        vo.setTotalScore(a.getTotalScore());
        vo.setPassRate(v.getPassRate());
        vo.setPassed(a.getPassed());
        vo.setSubmitTime(a.getSubmitTime());
        vo.setWrong(wrong);
        // 答案和解析只在通过后给出，否则重考就没有意义
        vo.setReview(Boolean.TRUE.equals(a.getPassed()) ? review : null);
        return vo;
    }

    private static List<ExamQuestion> orderedQuestions(GsExamAttempt a, GsExamPaperVersion v) {
        return ExamQuestions.ordered(ExamQuestions.read(v.getQuestions()), Boolean.TRUE.equals(v.getShuffle()), a.getAttemptId());
    }

    private static String targetOf(GsExamAttempt a) {
        return a.getRoundId() == null ? GLOBAL : String.valueOf(a.getRoundId());
    }
}
