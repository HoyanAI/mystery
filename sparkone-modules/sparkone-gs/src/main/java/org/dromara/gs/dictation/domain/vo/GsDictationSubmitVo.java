package org.dromara.gs.dictation.domain.vo;

import lombok.Data;

/**
 * 上传口述录音的返回
 *
 * @author jin
 */
@Data
public class GsDictationSubmitVo {
    private Long dictationId;
    private String status;
}
