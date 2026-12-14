package org.dromara.gs.report;

/**
 * 上传的报告状态
 *
 * @author jin
 */
public interface GsReportFileStatus {
    /** 草稿（新上传，或发布后又传了新版本，需重新发布） */
    String DRAFT = "draft";
    /** 已发布，客户可见 */
    String PUBLISHED = "published";
    /** 已撤下 */
    String WITHDRAWN = "withdrawn";
}
