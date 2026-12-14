package org.dromara.gs.report.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 上传的报告。租户级，挂在单店任务上
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_report_file")
public class GsReportFile extends TenantEntity {

    /** 报告文件编号 */
    @TableId(value = "file_id")
    private Long fileId;
    private Long taskId;
    private String title;
    /** 状态，见 GsReportFileStatus */
    private String status;
    /** 当前（最新）版本号 */
    private Integer currentVersion;
    /** 最近发布时间 */
    private Date publishedTime;
}
