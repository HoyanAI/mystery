package org.dromara.gs.answer.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.answer.GsSheetStatus;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.common.VisitorScope;
import org.dromara.gs.questionnaire.domain.GsQuestionnaireVersion;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.questionnaire.engine.VisitorRenderFilter;
import org.dromara.gs.questionnaire.mapper.GsQuestionnaireVersionMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskTransitionService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;

import java.util.Date;
import java.util.Set;
import java.util.function.Function;

/**
 * 访问员端填写与上传的公共步骤：找到本人承接的任务、进入任务所属租户并加锁、检查可写、取答卷、取问卷结构。
 * <p>
 * 租户约定（AGENTS.md 4.2）：访问员没有租户，先用 {@link VisitorScope} 带本人条件查出任务拿到租户编号，
 * 之后所有读写都在 {@code TenantHelper.dynamic(租户编号, ...)} 里执行；写操作在事务里先锁任务行，
 * 所以“保存作答、上传附件”和“提交”之间串行：提交把任务转为评分中之后，后到的写入看到状态不可写会被拒绝。
 *
 * @author jin
 */
@Component
public class GsAppTaskAccess {

    /** 访问员可以填写的任务状态 */
    public static final Set<String> WRITABLE = Set.of(GsTaskStatus.READY, GsTaskStatus.DOING, GsTaskStatus.RETURNED);

    private final GsTaskMapper taskMapper;
    private final GsAnswerSheetMapper sheetMapper;
    private final GsQuestionnaireVersionMapper versionMapper;
    private final GsTaskTransitionService transitionService;
    private final TransactionTemplate tx;

    public GsAppTaskAccess(GsTaskMapper taskMapper, GsAnswerSheetMapper sheetMapper,
                           GsQuestionnaireVersionMapper versionMapper, GsTaskTransitionService transitionService,
                           PlatformTransactionManager transactionManager) {
        this.taskMapper = taskMapper;
        this.sheetMapper = sheetMapper;
        this.versionMapper = versionMapper;
        this.transitionService = transitionService;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /**
     * 本人承接的任务（跨租户查询，带本人条件）。不存在、不是本人承接都按“不存在”处理
     */
    public GsTask requireOwnedTask(Long taskId) {
        GsTask task = VisitorScope.oneOwned(taskMapper,
            new LambdaQueryWrapper<GsTask>().eq(GsTask::getTaskId, taskId), GsTask::getVisitorId);
        if (task == null) {
            throw new ServiceException("任务不存在");
        }
        return task;
    }

    /** 交卷后只保留任务摘要，审核指定退回时才恢复当前题的访问权限。 */
    public static void requireContentReadable(GsTask task) {
        if (GsTaskStatus.RELEASED.equals(task.getStatus())) {
            throw new ServiceException("任务已放行，仅可查看任务摘要", 403);
        }
        if (GsTaskStatus.SCORING.equals(task.getStatus()) || GsTaskStatus.QC.equals(task.getStatus())) {
            throw new ServiceException("答卷已提交，仅可查看任务摘要", 403);
        }
        requireWritableStatus(task);
    }

    /** 附件、口述和文字作答共用同一个可写范围。 */
    public QuestionnaireSchema.Question requireCurrentQuestion(GsTask task, GsAnswerSheet sheet, String questionKey) {
        requireContentReadable(task);
        requireWritableSheet(sheet);
        return AnswerProgress.requireCurrent(visibleSchema(task.getVersionId()).schema(), sheet, questionKey);
    }

    /**
     * 在任务所属租户里读（不开事务）
     */
    public <T> T read(GsTask owned, java.util.function.Supplier<T> body) {
        return TenantHelper.dynamic(owned.getTenantId(), body);
    }

    /**
     * 在任务所属租户里写：开事务、锁任务行、确认状态可写，再执行 body
     *
     * @param taskId 任务编号
     * @param body   参数为锁定后重新读取的任务与访问员编号
     */
    public <T> T write(Long taskId, Function<Locked, T> body) {
        Long visitorId = VisitorScope.requireVisitorId();
        GsTask owned = requireOwnedTask(taskId);
        return TenantHelper.dynamic(owned.getTenantId(), () -> tx.execute(status -> {
            GsTask task = lockTask(taskId, visitorId);
            requireWritableStatus(task);
            return body.apply(new Locked(task, visitorId));
        }));
    }

    /** 已锁定的任务与访问员 */
    public record Locked(GsTask task, Long visitorId) {
    }

    /**
     * 锁任务行（空更新取得行锁），并带上“承接人是本人”的条件，再读取最新状态。
     * 与撤回、取消、其他写入串行
     */
    GsTask lockTask(Long taskId, Long visitorId) {
        int rows = taskMapper.update(null, new LambdaUpdateWrapper<GsTask>()
            .eq(GsTask::getTaskId, taskId)
            .eq(GsTask::getVisitorId, visitorId)
            .setSql("status = status"));
        if (rows == 0) {
            throw new ServiceException("任务不存在或已不属于你");
        }
        GsTask task = taskMapper.selectOne(new LambdaQueryWrapper<GsTask>()
            .eq(GsTask::getTaskId, taskId).eq(GsTask::getVisitorId, visitorId), false);
        if (task == null) {
            throw new ServiceException("任务不存在或已不属于你");
        }
        return task;
    }

    /** 页面打开后本轮可能换版。旧页面的答案、附件和录音不能写入另一版。 */
    public static void checkVersion(GsTask task, Long versionId) {
        if (versionId != null && !versionId.equals(task.getVersionId())) {
            throw new ServiceException("本轮问卷已更新，请重新打开任务后填写");
        }
    }

    /** 任务状态是否允许填写 */
    public static void requireWritableStatus(GsTask task) {
        if (!WRITABLE.contains(task.getStatus())) {
            throw new ServiceException(GsTaskStatus.GATED.equals(task.getStatus())
                ? "尚未通过准入，暂时不能填写" : "当前任务状态不能填写或修改");
        }
    }

    /** 答卷是否可写（已提交的不可写） */
    public static void requireWritableSheet(GsAnswerSheet sheet) {
        if (sheet != null && GsSheetStatus.SUBMITTED.equals(sheet.getStatus())) {
            throw new ServiceException("答卷已提交，不能修改");
        }
    }

    /** 本人在该任务上的答卷，没有返回 null。必须在任务所属租户上下文中调用 */
    public GsAnswerSheet findSheet(Long taskId, Long visitorId) {
        return sheetMapper.selectOne(new LambdaQueryWrapper<GsAnswerSheet>()
            .eq(GsAnswerSheet::getTaskId, taskId).eq(GsAnswerSheet::getVisitorId, visitorId), false);
    }

    /**
     * 取答卷，没有就建一份（草稿），并把待执行的任务转为执行中。必须在 {@link #write} 里调用（任务行已锁）
     */
    public GsAnswerSheet ensureSheet(Locked ctx) {
        GsAnswerSheet sheet = findSheet(ctx.task().getTaskId(), ctx.visitorId());
        if (sheet == null) {
            sheet = new GsAnswerSheet();
            sheet.setTenantId(ctx.task().getTenantId());
            sheet.setTaskId(ctx.task().getTaskId());
            sheet.setVisitorId(ctx.visitorId());
            sheet.setVersionId(ctx.task().getVersionId());
            sheet.setStatus(GsSheetStatus.DRAFT);
            sheet.setSubmitCount(0);
            sheetMapper.insert(sheet);
        }
        requireWritableSheet(sheet);
        markDoingIfReady(ctx.task());
        return sheet;
    }

    /** 待执行转执行中（带当前状态条件，写审计） */
    public void markDoingIfReady(GsTask task) {
        if (GsTaskStatus.READY.equals(task.getStatus())) {
            transitionService.advance(task, GsTaskStatus.DOING, "start");
        }
    }

    /**
     * 访问员可见的问卷结构：去掉对访问员隐藏的题，去掉分值、权重、评分来源、选项分值、hiddenFromClient，
     * 跳转目标按隐藏题改写。必须在任务所属租户上下文中调用
     */
    public Visible visibleSchema(Long versionId) {
        GsQuestionnaireVersion version = versionMapper.selectById(versionId);
        if (version == null) {
            throw new ServiceException("问卷版本不存在");
        }
        JsonNode raw = QuestionnaireJson.read(version.getRenderSchema());
        ArrayNode filtered = VisitorRenderFilter.filter(raw);
        return new Visible(versionId, filtered, QuestionnaireSchemaParser.parse(filtered), QuestionnaireSchemaParser.parse(raw));
    }

    /**
     * 过滤后的渲染结构与解析结果。schema 是访问员可见的结构（下发、校验作答值用）；
     * full 是含隐藏题的完整结构（提交检查用，与评分引擎同一份结构）
     */
    public record Visible(Long versionId, ArrayNode renderSchema, QuestionnaireSchema schema, QuestionnaireSchema full) {
    }

    /** 当前时间，便于统一取值 */
    static Date now() {
        return new Date();
    }
}
