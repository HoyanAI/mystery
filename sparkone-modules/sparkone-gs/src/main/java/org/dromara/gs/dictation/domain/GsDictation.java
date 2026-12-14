package org.dromara.gs.dictation.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

/**
 * 口述记录。交叉数据：带租户编号与访问员编号
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_dictation")
public class GsDictation extends TenantEntity {

    /** 口述编号 */
    @TableId(value = "dictation_id")
    private Long dictationId;
    private Long sheetId;
    private Long taskId;
    private Long visitorId;
    private String questionKey;
    private String objectKey;
    /** 存储：s3、local */
    private String store;
    private String contentType;
    private Long fileSize;
    /** 客户端上报的时长（秒） */
    private Integer durationSec;
    /** 状态，见 GsDictationStatus */
    private String status;
    /** 转写原文 */
    private String transcript;
    /** 整理后的书面答案 */
    private String organized;
    private String error;
    /** 转写已尝试次数 */
    private Integer attempts;
    /** 清理时间（超过保存期限） */
    private java.util.Date clearedTime;
}
