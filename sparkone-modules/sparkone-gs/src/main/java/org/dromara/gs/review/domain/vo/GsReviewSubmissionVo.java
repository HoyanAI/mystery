package org.dromara.gs.review.domain.vo;

import java.util.Date;
import java.util.List;

/** 审核员查看的一次正式提交及其原始附件。 */
public record GsReviewSubmissionVo(Long sheetId, Long visitorId, String visitorName, Long versionId, int submitNo,
                                   Date submittedAt, Date returnedAt, String returnReason, boolean available,
                                   List<Answer> answers, List<Attachment> attachments) {
    public record Answer(String questionKey, String title, String kind, List<Option> options,
                         Integer maxRating, Object value) {
    }

    public record Option(String value, String label) {
    }

    public record Attachment(Long attachmentId, String questionKey, String fileName, String contentType, Long fileSize,
                             String previewUrl, boolean cleared) {
    }
}
