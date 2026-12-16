package org.dromara.gs.review.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.domain.GsAnswerSubmission;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.answer.mapper.GsAnswerSubmissionMapper;
import org.dromara.gs.answer.service.GsAnswerSubmissions;
import org.dromara.gs.attachment.GsAttachmentStatus;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.attachment.mapper.GsAttachmentMapper;
import org.dromara.gs.attachment.store.GsObjectStore;
import org.dromara.gs.audit.domain.GsAuditLog;
import org.dromara.gs.audit.mapper.GsAuditLogMapper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.GsStaffGuard;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.review.domain.vo.GsReviewSubmissionVo;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GsReviewSubmissionService {
    private static final Duration PREVIEW_TTL = Duration.ofHours(1);

    private final GsReviewData data;
    private final GsAnswerSheetMapper sheets;
    private final GsAnswerSubmissionMapper submissions;
    private final GsAuditLogMapper auditLogs;
    private final GsAttachmentMapper attachments;
    private final GsVisitorMapper visitors;
    private final GsObjectStore store;

    /** 同一品牌任务中历任访问员的正式提交。旧提交只用当时的审计记录补充时间。 */
    public List<GsReviewSubmissionVo> list(Long taskId) {
        GsStaffGuard.requireInternalStaff();
        GsTenantGuard.requireBrandTenant();
        data.requireTask(taskId);
        List<GsAnswerSheet> submitted = sheets.selectList(new LambdaQueryWrapper<GsAnswerSheet>()
            .eq(GsAnswerSheet::getTaskId, taskId)
            .gt(GsAnswerSheet::getSubmitCount, 0)
            .orderByAsc(GsAnswerSheet::getFirstSubmitTime, GsAnswerSheet::getSheetId));
        if (submitted.isEmpty()) {
            return List.of();
        }
        var bySheet = submissions.selectList(new LambdaQueryWrapper<GsAnswerSubmission>()
                .eq(GsAnswerSubmission::getTaskId, taskId))
            .stream().collect(Collectors.groupingBy(GsAnswerSubmission::getSheetId));
        var byVisitor = visitors.selectByIds(submitted.stream().map(GsAnswerSheet::getVisitorId).distinct().toList())
            .stream().collect(Collectors.toMap(GsVisitor::getVisitorId, Function.identity()));
        var byAudit = auditLogs.selectList(new LambdaQueryWrapper<GsAuditLog>()
                .eq(GsAuditLog::getBizType, GsAuditLogService.BIZ_SHEET)
                .in(GsAuditLog::getBizId, submitted.stream().map(GsAnswerSheet::getSheetId).toList())
                .in(GsAuditLog::getAction, "submit", "return")
                .orderByAsc(GsAuditLog::getOperTime, GsAuditLog::getLogId))
            .stream().collect(Collectors.groupingBy(GsAuditLog::getBizId));
        Map<Long, QuestionnaireSchema> versions = new HashMap<>();
        List<GsReviewSubmissionVo> result = new ArrayList<>();
        for (GsAnswerSheet sheet : submitted) {
            List<GsAnswerSubmission> snapshots = bySheet.getOrDefault(sheet.getSheetId(), List.of());
            var schema = snapshots.isEmpty() ? null : versions.computeIfAbsent(sheet.getVersionId(), id -> data.version(id).schema());
            GsVisitor visitor = byVisitor.get(sheet.getVisitorId());
            result.addAll(history(sheet, visitor == null ? null : visitor.getRealName(), schema, snapshots,
                byAudit.getOrDefault(sheet.getSheetId(), List.of()), originals(sheet, snapshots)));
        }
        return result;
    }

    List<GsReviewSubmissionVo> history(GsAnswerSheet sheet, String visitorName, QuestionnaireSchema schema,
                                       List<GsAnswerSubmission> snapshots, List<GsAuditLog> log, Map<Long, GsAttachment> originals) {
        var versions = snapshots.stream().collect(Collectors.toMap(GsAnswerSubmission::getSubmitNo, row -> row));
        Map<Integer, Date> submitTimes = new HashMap<>();
        Map<Integer, GsAuditLog> returns = new HashMap<>();
        int number = 0;
        for (GsAuditLog event : log) {
            if ("submit".equals(event.getAction())) {
                var after = QuestionnaireJson.read(event.getAfterValue());
                number = after == null ? number + 1 : after.path("submitCount").asInt(number + 1);
                submitTimes.put(number, event.getOperTime());
            } else if (number > 0) {
                returns.put(number, event);
            }
        }
        submitTimes.putIfAbsent(1, sheet.getFirstSubmitTime());
        submitTimes.putIfAbsent(sheet.getSubmitCount(), sheet.getLastSubmitTime());
        List<GsReviewSubmissionVo> result = new ArrayList<>();
        for (int attempt = sheet.getSubmitCount(); attempt > 0; attempt--) {
            GsAnswerSubmission snapshot = versions.get(attempt);
            GsAuditLog returned = returns.get(attempt);
            var refs = snapshot == null ? List.<GsAnswerSubmissions.AttachmentRef>of() : GsAnswerSubmissions.attachmentRefs(snapshot);
            List<GsReviewSubmissionVo.Attachment> files = refs.stream()
                .map(ref -> attachment(ref, originals.get(ref.attachmentId())))
                .toList();
            result.add(new GsReviewSubmissionVo(sheet.getSheetId(), sheet.getVisitorId(), visitorName, sheet.getVersionId(), attempt,
                snapshot == null ? submitTimes.get(attempt) : snapshot.getSubmittedAt(),
                returned == null ? null : returned.getOperTime(),
                returned == null ? (attempt == sheet.getSubmitCount() ? sheet.getReturnReason() : null) : returned.getReason(),
                snapshot != null, snapshot == null ? List.of() : answers(schema, snapshot, refs), files));
        }
        return result;
    }

    private Map<Long, GsAttachment> originals(GsAnswerSheet sheet, List<GsAnswerSubmission> snapshots) {
        var ids = snapshots.stream().flatMap(row -> GsAnswerSubmissions.attachmentRefs(row).stream())
            .map(GsAnswerSubmissions.AttachmentRef::attachmentId).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return attachments.selectList(new LambdaQueryWrapper<GsAttachment>()
                .eq(GsAttachment::getSheetId, sheet.getSheetId())
                .eq(GsAttachment::getTaskId, sheet.getTaskId())
                .eq(GsAttachment::getVisitorId, sheet.getVisitorId())
                .in(GsAttachment::getAttachmentId, ids))
            .stream().collect(Collectors.toMap(GsAttachment::getAttachmentId, row -> row));
    }

    private static List<GsReviewSubmissionVo.Answer> answers(QuestionnaireSchema schema, GsAnswerSubmission snapshot,
                                                              List<GsAnswerSubmissions.AttachmentRef> refs) {
        var json = QuestionnaireJson.read(snapshot.getAnswers());
        var fileQuestions = refs.stream().map(GsAnswerSubmissions.AttachmentRef::questionKey).collect(Collectors.toSet());
        var rendered = new HashSet<String>();
        List<GsReviewSubmissionVo.Answer> result = new ArrayList<>();
        for (var question : schema.questions()) {
            if (json.has(question.key) || fileQuestions.contains(question.key)) {
                var field = json.get(question.key);
                result.add(new GsReviewSubmissionVo.Answer(question.key, question.title, question.kind,
                    question.options.stream().map(o -> new GsReviewSubmissionVo.Option(o.value(), o.label())).toList(),
                    question.maxRating, field == null ? null : GsReviewData.parse(field.toString())));
                rendered.add(question.key);
            }
        }
        for (var field : json.properties()) {
            if (!rendered.contains(field.getKey())) {
                result.add(new GsReviewSubmissionVo.Answer(field.getKey(), field.getKey(), null, List.of(),
                    null, GsReviewData.parse(field.getValue().toString())));
            }
        }
        return result;
    }

    private GsReviewSubmissionVo.Attachment attachment(GsAnswerSubmissions.AttachmentRef ref, GsAttachment file) {
        if (file == null || !Objects.equals(ref.questionKey(), file.getQuestionKey())) {
            return new GsReviewSubmissionVo.Attachment(ref.attachmentId(), ref.questionKey(), null, null, null, null, true);
        }
        String status = file.getStatus();
        boolean cleared = GsAttachmentStatus.CLEARED.equals(status) || GsAttachmentStatus.ARCHIVED_CLEARED.equals(status);
        String url = null;
        if ((GsAttachmentStatus.SAVED.equals(status) || GsAttachmentStatus.ARCHIVED.equals(status))
            && store.mode().equals(file.getStore())) {
            url = store.presignDownload(file.getObjectKey(), PREVIEW_TTL);
            if (url == null && GsAttachmentStatus.STORE_LOCAL.equals(file.getStore())) {
                url = "/gs/review/attachments/" + file.getAttachmentId() + "/content";
            }
        }
        return new GsReviewSubmissionVo.Attachment(file.getAttachmentId(), file.getQuestionKey(), file.getFileName(),
            file.getContentType(), file.getFileSize(), url, cleared);
    }
}
