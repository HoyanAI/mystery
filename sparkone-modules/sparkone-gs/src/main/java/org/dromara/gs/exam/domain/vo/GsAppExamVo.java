package org.dromara.gs.exam.domain.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.util.List;

/**
 * 访问员端：一场考试的说明与当前情况，不含题目
 *
 * @author jin
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class GsAppExamVo {

    /** 访问路径里的考试标识：global 为通识考试，其他为轮次编号 */
    private String target;
    private String paperName;
    /** 品牌和轮次，通识考试为空 */
    private String tenantName;
    private String roundName;
    /** todo、doing、failed、exhausted、passed、reusable（免考，可直接领取资格） */
    private String state;
    private Integer questionCount;
    private Integer passRate;
    /** 0 不限 */
    private Integer maxAttempts;
    /** 在当前版本上已用的次数 */
    private Integer usedAttempts;
    /** 培训材料，列表接口不返回 */
    private List<Material> materials;
    /** 考试中的记录编号 */
    private Long attemptId;
    /** 最近一次交卷的记录编号，可用来看结果 */
    private Long lastAttemptId;

    /** 培训材料；viewed 表示本人已打开过，全部打开过才能开考 */
    public record Material(Long materialId, String title, String kind, Long fileSize, boolean viewed) {
    }
}
