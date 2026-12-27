package org.dromara.gs.round.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Date;

/**
 * 轮次返回对象
 *
 * @author jin
 */
@Data
public class GsRoundVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long roundId;
    private Long projectId;
    private String projectName;
    private String roundName;
    private Long versionId;
    private Long questionnaireId;
    private String questionnaireName;
    private Integer versionNo;
    /** 可选显示名，版本编号始终由系统生成 */
    private String versionName;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate startDate;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate endDate;
    private Boolean admissionRequired;
    /** 本轮考试的试卷版本，空表示没有配置考试 */
    private Long examVersionId;
    private Long examPaperId;
    private String examPaperName;
    private Integer examVersionNo;
    /** draft、running、closing、finished */
    private String status;
    /** 名单门店数 */
    private Long storeCount;
    /** 任务数 */
    private Long taskCount;
    private Date publishedTime;
    /** 完结时间 */
    private Date finishedTime;
    private Date createTime;
}
