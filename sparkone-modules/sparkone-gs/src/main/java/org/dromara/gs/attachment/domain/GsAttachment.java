package org.dromara.gs.attachment.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 附件。交叉数据：带租户编号与访问员编号
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_attachment")
public class GsAttachment extends TenantEntity {

    /** 附件编号 */
    @TableId(value = "attachment_id")
    private Long attachmentId;
    private Long sheetId;
    private Long taskId;
    private Long visitorId;
    private String questionKey;
    /** 原始文件名，仅展示，不参与存储路径 */
    private String fileName;
    private String contentType;
    private Long fileSize;
    private Integer partSize;
    private Integer partCount;
    private String objectKey;
    private String uploadId;
    /** 存储：s3、local */
    private String store;
    /** 状态：uploading、saved、cleared */
    private String status;
    private Date savedTime;
    /** 清理时间（超过保存期限） */
    private Date clearedTime;
}
