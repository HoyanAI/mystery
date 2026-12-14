package org.dromara.gs.dictation.domain.vo;

import lombok.Data;

import java.util.Date;

/**
 * 访问员端的口述记录
 *
 * @author jin
 */
@Data
public class GsDictationVo {
    private Long dictationId;
    private String questionKey;
    /** transcribing、done、failed */
    private String status;
    private String transcript;
    private String organized;
    private String error;
    private Integer durationSec;
    private Date createTime;
}
