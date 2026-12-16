package org.dromara.gs.answer.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.domain.GsAnswerSubmission;
import org.dromara.gs.answer.mapper.GsAnswerSubmissionMapper;
import org.dromara.gs.attachment.domain.GsAttachment;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;

import java.util.Date;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class GsAnswerSubmissions {
    public record AttachmentRef(Long attachmentId, String questionKey) {
    }

    private final GsAnswerSubmissionMapper mapper;

    /** 由交卷事务在任务锁内调用，只记录通过初检的正式提交。 */
    public void save(GsAnswerSheet sheet, int number, Date submittedAt, Map<String, Object> answers, List<GsAttachment> attachments) {
        GsAnswerSubmission row = new GsAnswerSubmission();
        row.setTenantId(sheet.getTenantId());
        row.setSheetId(sheet.getSheetId());
        row.setTaskId(sheet.getTaskId());
        row.setVisitorId(sheet.getVisitorId());
        row.setVersionId(sheet.getVersionId());
        row.setSubmitNo(number);
        row.setSubmittedAt(submittedAt);
        row.setAnswers(QuestionnaireJson.write(answers));
        row.setAttachments(QuestionnaireJson.write(attachments.stream()
            .map(a -> new AttachmentRef(a.getAttachmentId(), a.getQuestionKey())).toList()));
        mapper.insert(row);
    }

    public boolean references(GsAttachment attachment) {
        return mapper.selectList(new LambdaQueryWrapper<GsAnswerSubmission>()
                .select(GsAnswerSubmission::getAttachments)
                .eq(GsAnswerSubmission::getSheetId, attachment.getSheetId()))
            .stream().flatMap(row -> attachmentRefs(row).stream())
            .anyMatch(ref -> attachment.getAttachmentId().equals(ref.attachmentId()));
    }

    public static List<AttachmentRef> attachmentRefs(GsAnswerSubmission row) {
        return QuestionnaireJson.MAPPER.readValue(row.getAttachments(), new TypeReference<List<AttachmentRef>>() { });
    }
}
