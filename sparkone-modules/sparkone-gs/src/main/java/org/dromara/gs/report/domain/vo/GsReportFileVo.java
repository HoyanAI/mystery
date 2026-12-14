package org.dromara.gs.report.domain.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 上传的报告（员工管理用，带版本列表）
 *
 * @author jin
 */
@Data
public class GsReportFileVo {

    private Long fileId;
    private Long taskId;
    private String title;
    /** draft、published、withdrawn */
    private String status;
    private Integer currentVersion;
    private Date publishedTime;
    private Date createTime;
    private List<VersionRow> versions = new ArrayList<>();

    @Data
    public static class VersionRow {
        private Integer versionNo;
        private String fileName;
        private String contentType;
        private Long fileSize;
        private Long createBy;
        private Date createTime;
    }
}
