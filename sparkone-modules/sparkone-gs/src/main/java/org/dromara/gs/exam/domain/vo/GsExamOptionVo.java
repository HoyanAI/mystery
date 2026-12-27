package org.dromara.gs.exam.domain.vo;

/**
 * 轮次可选的试卷版本
 *
 * @author jin
 */
public record GsExamOptionVo(Long versionId, Long paperId, String paperName, Integer versionNo) {
}
