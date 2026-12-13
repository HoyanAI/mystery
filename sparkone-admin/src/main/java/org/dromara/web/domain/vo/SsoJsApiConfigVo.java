package org.dromara.web.domain.vo;

import lombok.Data;

/**
 * 第三方平台 JS-SDK 注入配置（企微 wx.config + wx.agentConfig / 飞书 h5sdk.config）。
 *
 * @author SparkOne
 */
@Data
public class SsoJsApiConfigVo {

    /**
     * 平台 wecom / feishu
     */
    private String platform;

    /**
     * 企业 ID（企微 wx.config / wx.agentConfig 的 corpid）
     */
    private String corpId;

    /**
     * 自建应用 AgentId（企微 wx.agentConfig 用）
     */
    private String agentId;

    /**
     * 应用 AppId（飞书 h5sdk.config 的 appId）
     */
    private String appId;

    /**
     * UNIX 时间戳（秒）
     */
    private long timestamp;

    /**
     * 随机字符串
     */
    private String nonceStr;

    /**
     * 一次签名（企微 wx.config / 飞书 h5sdk.config）
     */
    private String signature;

    /**
     * 二次签名（企微 wx.agentConfig）。飞书无此字段。
     */
    private String agentConfigSignature;
}
