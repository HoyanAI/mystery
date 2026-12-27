package org.dromara.gs.round.domain.bo;

import lombok.Data;

/**
 * 更换已发布轮次的考试试卷版本
 *
 * @author jin
 */
@Data
public class GsRoundExamBo {

    /** 新的试卷版本，空表示取消本轮考试，改由前台手工标记准入 */
    private Long examVersionId;
}
