package org.dromara.gs.report.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

/**
 * 上传报告的版本。租户级，只插入；{@code (tenant_id, file_id, version_no)} 唯一
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_report_file_version")
public class GsReportFileVersion extends TenantEntity {

    /** 版本记录编号 */
    @TableId(value = "id")
    private Long id;
    private Long fileId;
    private Integer versionNo;
    private String objectKey;
    /** 存储：s3、local */
    private String store;
    /** 原始文件名，仅展示 */
    private String fileName;
    private String contentType;
    private Long fileSize;
}
