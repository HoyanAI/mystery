package org.dromara.gs.questionnaire.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 版本的题目（题目表）。租户级
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_q_question")
public class GsQQuestion extends TenantEntity {

    @TableId(value = "question_id")
    private Long questionId;

    /** 版本编号 */
    private Long versionId;

    /** 所属模块 */
    private Long moduleId;

    /** 题目标识 */
    private String questionKey;

    /** 题型 */
    private String kind;

    /** 标题 */
    private String title;

    /** 全局序号 */
    private Integer sort;

    /** 满分 */
    private java.math.BigDecimal score;

    /** 加权系数 */
    private java.math.BigDecimal weight;

    /** 必答 */
    private Boolean required;

    /** 评分来源 */
    private String scoreSource;

    /** 对访问员隐藏 */
    private Boolean hiddenFromVisitor;

    /** 对客户隐藏 */
    private Boolean hiddenFromClient;

    /** 转写 */
    private Boolean transcribe;

    /** 选项（jsonb，JSON 文本） */
    private String options;

    /** 跳转（jsonb，JSON 文本） */
    private String jumps;

    /** 其他属性（jsonb，JSON 文本） */
    private String extra;
}
