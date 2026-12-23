package org.dromara.gs.questionnaire.domain.vo;

import org.dromara.gs.round.GsRoundStatus;

import java.util.List;

/** 发布前按轮次展示填写人数。只返回汇总信息，不返回访问员身份和答卷。 */
public record GsPublishImpactVo(List<RoundImpact> rounds) {

    /** 已开始人数包含已提交，重复提交、同一个人多店作答只计一人。 */
    public record RoundImpact(Long roundId, String roundName, String status, Integer versionNo,
                              int startedCount, int submittedCount) {

        /** 收尾只允许补正，已有人作答的轮次保持整轮同一版。 */
        public boolean followsPublication() {
            return GsRoundStatus.RUNNING.equals(status) && startedCount == 0;
        }
    }
}
