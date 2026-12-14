package org.dromara.gs.report.domain.vo;

import lombok.Data;

/**
 * 附件、上传报告的访问地址
 *
 * @author jin
 */
@Data
public class GsReportUrlVo {

    /** S3 为预签名地址（1 小时）；本地模式为服务内容接口路径（需带登录令牌访问） */
    private String url;
    private String fileName;
    private String contentType;
    /** 是否可内嵌预览（图片、音频、PDF）；false 表示按下载处理 */
    private Boolean inline;
    /** 上传报告的版本号（附件为 null） */
    private Integer versionNo;
}
