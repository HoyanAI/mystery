package org.dromara.gs.exam.domain.vo;

import java.util.List;

/**
 * 某个试卷版本的考试统计
 *
 * @param versionNo      版本号
 * @param visitorCount   交过卷的人数
 * @param passedCount    通过的人数
 * @param firstPassCount 第一次考就通过的人数
 * @param submitCount    交卷次数
 * @param questions      各题的答错情况，按题目顺序
 * @author jin
 */
public record GsExamStatsVo(Integer versionNo, int visitorCount, int passedCount, int firstPassCount, int submitCount,
                            List<Question> questions) {

    /**
     * @param wrongCount 答错次数，漏答也算错。答错率由它除以交卷次数得到
     */
    public record Question(int no, String key, String kind, String title, int wrongCount) {
    }
}
