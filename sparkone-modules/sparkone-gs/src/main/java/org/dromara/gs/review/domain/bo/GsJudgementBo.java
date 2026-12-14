package org.dromara.gs.review.domain.bo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 保存 CK 判定。judged、value、comment 至少给一个：judged 是判定得分，value 是修改后的作答；只给 comment 时只更新备注（须已有 CK 判定）
 *
 * @author jin
 */
@Data
public class GsJudgementBo {

    /** 当前步骤，必填，必须等于任务当前步骤（防止过期页面在步骤变化后改分） */
    @NotBlank(message = "步骤不能为空")
    private String step;

    @NotEmpty(message = "判定不能为空")
    @Size(max = 500, message = "一次最多保存 500 题")
    @Valid
    private List<Item> items;

    @Data
    public static class Item {
        @NotBlank(message = "题目标识不能为空")
        private String questionKey;
        private BigDecimal judged;
        private Object value;
        @Size(max = 500, message = "说明不能超过 500 个字符")
        private String comment;
    }
}
