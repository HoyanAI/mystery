package org.dromara.gs.answer.domain.bo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 保存作答的一项
 *
 * @author jin
 */
@Data
public class GsAnswerItemBo {

    /** 题目标识 */
    @NotBlank(message = "题目标识不能为空")
    @Size(max = 64, message = "题目标识过长")
    private String questionKey;

    /** 作答值，按题型：选项值、选项值数组、文本、数值、日期、时间；null 或空表示清空 */
    private Object value;

    /** 客户端修改时间（毫秒时间戳），离线补传时旧的不覆盖新的；不传按服务器时间 */
    private Long clientTime;
}
