package org.dromara.gs.answer.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 作答。按层存放，本批只写 visitor 层
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_answer_item")
public class GsAnswerItem extends TenantEntity {

    /** 作答编号 */
    @TableId(value = "item_id")
    private Long itemId;
    private Long sheetId;
    private Long taskId;
    private String questionKey;
    /** 作答层，见 GsAnswerLayer */
    private String layer;
    /** 作答值（jsonb，JSON 文本；清空时为 null 字面量） */
    private String value;
    /** 客户端修改时间（毫秒时间戳） */
    private Long clientTime;
    private Long operator;
    /** AI 层判定状态：ok、failed、pending；其他层为空 */
    private String judgeStatus;
    /** 判定说明（AI 或 CK） */
    private String comment;
    /** AI 判定已尝试次数 */
    private Integer judgeAttempts;
}
