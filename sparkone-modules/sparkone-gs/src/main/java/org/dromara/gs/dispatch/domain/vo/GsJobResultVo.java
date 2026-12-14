package org.dromara.gs.dispatch.domain.vo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 手工触发定时任务的结果
 *
 * @author jin
 */
@Data
public class GsJobResultVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 转为已过期的邀请数 */
    private Integer expired;

    /** 发出的提醒数 */
    private Integer reminded;

    /** 清理的超时未完成上传数 */
    private Integer uploadsCleared;

    /** 重试的 AI 判定项数 */
    private Integer aiRetried;

    /** 重试的口述转写记录数 */
    private Integer dictationRetried;

    /** 自动结案的申诉数 */
    private Integer appealsClosed;

    /** 清理的超过保存期限的附件与口述录音数 */
    private Integer attachmentsCleared;
}
