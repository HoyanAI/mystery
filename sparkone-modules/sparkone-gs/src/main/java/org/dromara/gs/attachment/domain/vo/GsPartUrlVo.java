package org.dromara.gs.attachment.domain.vo;

import lombok.Data;

/**
 * 分片上传地址
 *
 * @author jin
 */
@Data
public class GsPartUrlVo {
    private Integer partNumber;
    /** 以 / 开头为服务内相对地址（local 模式，PUT 时带令牌）；否则是预签名绝对地址（PUT 时不带令牌） */
    private String url;
}
