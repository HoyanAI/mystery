package org.dromara.gs.report.domain.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 单店报告。答案、得分、跳过取报告版本快照；附件只有元数据，地址要另取
 *
 * @author jin
 */
@Data
public class GsReportDetailVo {

    private Long taskId;
    private Long roundId;
    private String roundName;
    private Long storeId;
    private String storeCode;
    private String storeName;
    private String province;
    private String city;
    private String region;
    private String subRegion;
    private String address;
    private Date releasedTime;
    /** 当前展示的报告版本号 */
    private Integer versionNo;
    private BigDecimal total;
    private BigDecimal passLine;
    private Boolean passed;
    /** 当前账号能否查看录音（员工恒为 true） */
    private Boolean audioAllowed;
    /** 当前账号能否查看附件（员工恒为 true） */
    private Boolean attachmentAllowed;
    private List<ModuleRow> modules = new ArrayList<>();
    private List<VersionRow> versions = new ArrayList<>();
    /** 申诉入口信息 */
    private AppealInfo appeal;
    /** 已发布的上传报告（当前版本） */
    private List<PublishedFileRow> files = new ArrayList<>();

    @Data
    public static class ModuleRow {
        private String moduleKey;
        private String title;
        /** 模块分，被整体跳过或没有分值时为 null */
        private BigDecimal score;
        /** 模块内的题是否全部被跳过 */
        private Boolean skipped;
        private List<QuestionRow> questions = new ArrayList<>();
    }

    @Data
    public static class QuestionRow {
        private String questionKey;
        private String title;
        private String kind;
        /** 答案显示文字；没有作答、只有判定得分、附件题为 null */
        private String answerText;
        /** 得分；被跳过或没有得分为 null */
        private BigDecimal score;
        /** 分值 */
        private BigDecimal maxScore;
        private Boolean skipped;
        /** 对客户隐藏（仅员工调用时返回 true 的标记；客户看不到这类题） */
        private Boolean hiddenFromClient;
        private List<AttachmentRow> attachments = new ArrayList<>();
    }

    @Data
    public static class AttachmentRow {
        private Long attachmentId;
        private String fileName;
        private String contentType;
        private Long fileSize;
        /** 是否录音（音频类型） */
        private Boolean audio;
        /** 当前账号是否有权查看；false 时 fileName 为“录音”或“附件”、fileSize 为 null */
        private Boolean allowed;
        /** 是否已清理（超过保存期限，文件已删除，取地址会提示“附件已清理（超过保存期限）”） */
        private Boolean cleared;
    }

    @Data
    public static class VersionRow {
        private Integer versionNo;
        private String source;
        private BigDecimal total;
        private Date createTime;
    }

    @Data
    public static class PublishedFileRow {
        private Long fileId;
        private String title;
        private Integer versionNo;
        private String fileName;
        private String contentType;
        private Long fileSize;
        private Date publishedTime;
        /** PDF 可内嵌预览，其他格式下载 */
        private Boolean previewable;
    }

    /** 申诉入口信息：能否发起、不能的原因、未关闭申诉与申诉截止时间 */
    @Data
    public static class AppealInfo {
        private Boolean canAppeal;
        /** 不能申诉的原因，可以申诉时为空 */
        private String reason;
        private Long openAppealId;
        private String openStatus;
        /** 申诉截止时间（放行时间加申诉窗口天数） */
        private Date windowEnd;
    }
}
