package org.dromara.gs.appeal.domain.bo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * AM 改分与预览。note 在改分时必填（预览不需要）；每题 judged、value 至少给一个：
 * judged 是判定得分（AI、CK 计分题），value 是新答案（含访问员计分题）
 *
 * @author jin
 */
@Data
public class GsAppealAdjustBo {

    @Size(max = 500, message = "裁定说明不能超过 500 个字符")
    private String note;

    @NotEmpty(message = "调整的题目不能为空")
    @Size(max = 500, message = "一次最多调整 500 题")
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
