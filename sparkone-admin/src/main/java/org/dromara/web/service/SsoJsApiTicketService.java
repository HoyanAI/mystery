package org.dromara.web.service;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.redis.utils.RedisUtils;
import org.dromara.system.domain.vo.SysTenantSsoConfigVo;
import org.dromara.system.service.ITenantSsoConfigService;
import org.dromara.web.domain.vo.SsoJsApiConfigVo;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 第三方 JS-SDK 注入配置服务（企微 wx.config + wx.agentConfig / 飞书 h5sdk.config）。
 *
 * <p>负责按租户缓存 access_token / jsapi_ticket，并按当前页面 URL 现算 sha1 签名。
 * Token / Ticket 的官方有效期均为 7200 秒，缓存 TTL 取 7000 秒以避开边界过期。</p>
 *
 * @author SparkOne
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SsoJsApiTicketService {

    private static final Duration CACHE_TTL = Duration.ofSeconds(7000);

    private static final String K_WECOM_TOKEN = "sso:wecom:access_token:";
    private static final String K_WECOM_JSAPI = "sso:wecom:jsapi_ticket:";
    private static final String K_WECOM_AGENT = "sso:wecom:agent_config_ticket:";

    private static final String K_FEISHU_TOKEN = "sso:feishu:tenant_access_token:";
    private static final String K_FEISHU_JSAPI = "sso:feishu:jsapi_ticket:";

    private final ITenantSsoConfigService ssoConfigService;

    /**
     * 按平台分发：wecom / feishu。
     *
     * @param tenantId 租户 ID
     * @param platform 平台代号
     * @param url      当前前端页面完整 URL（含 query，不含 fragment）
     */
    public SsoJsApiConfigVo config(String tenantId, String platform, String url) {
        if (StringUtils.isBlank(url)) {
            throw new ServiceException("url 不能为空");
        }
        SysTenantSsoConfigVo cfg = ssoConfigService.getByTenantAndPlatform(tenantId, platform);
        if (cfg == null) {
            throw new ServiceException("该租户未配置 " + platform);
        }
        return switch (platform.toLowerCase()) {
            case "wecom", "wechat_enterprise" -> wecomConfig(cfg, url);
            case "feishu", "lark" -> feishuConfig(cfg, url);
            default -> throw new ServiceException("该平台不支持 jsapi-config: " + platform);
        };
    }

    // ------------------------------------------------------------------ WeCom

    private SsoJsApiConfigVo wecomConfig(SysTenantSsoConfigVo cfg, String url) {
        if (StrUtil.isBlank(cfg.getCorpId()) || StrUtil.isBlank(cfg.getAppSecret())
            || StrUtil.isBlank(cfg.getAgentId())) {
            throw new ServiceException("企微 SSO 配置不完整（缺 corpId / appSecret / agentId）");
        }
        String tenantId = cfg.getTenantId();
        String accessToken = getOrFetch(K_WECOM_TOKEN + tenantId, () -> fetchWeComAccessToken(cfg));
        String jsTicket = getOrFetch(K_WECOM_JSAPI + tenantId,
            () -> fetchWeComTicket(accessToken, null));
        String agentTicket = getOrFetch(K_WECOM_AGENT + tenantId,
            () -> fetchWeComTicket(accessToken, "agent_config"));

        long ts = System.currentTimeMillis() / 1000;
        String nonce = IdUtil.fastSimpleUUID();

        SsoJsApiConfigVo vo = new SsoJsApiConfigVo();
        vo.setPlatform("wecom");
        vo.setCorpId(cfg.getCorpId());
        vo.setAgentId(cfg.getAgentId());
        vo.setTimestamp(ts);
        vo.setNonceStr(nonce);
        vo.setSignature(sha1Signature(jsTicket, nonce, ts, url));
        vo.setAgentConfigSignature(sha1Signature(agentTicket, nonce, ts, url));
        return vo;
    }

    private String fetchWeComAccessToken(SysTenantSsoConfigVo cfg) {
        String resp = HttpUtil.get("https://qyapi.weixin.qq.com/cgi-bin/gettoken"
            + "?corpid=" + cfg.getCorpId() + "&corpsecret=" + cfg.getAppSecret());
        JSONObject json = JSONUtil.parseObj(resp);
        if (json.getInt("errcode", -1) != 0) {
            throw new ServiceException("企微 access_token 获取失败: " + json.getStr("errmsg"));
        }
        return json.getStr("access_token");
    }

    /**
     * @param type {@code null} / {@code ""} 取企业 jsapi_ticket；{@code "agent_config"} 取应用 ticket。
     */
    private String fetchWeComTicket(String accessToken, String type) {
        String url = StrUtil.isBlank(type)
            ? "https://qyapi.weixin.qq.com/cgi-bin/get_jsapi_ticket?access_token=" + accessToken
            : "https://qyapi.weixin.qq.com/cgi-bin/ticket/get?access_token=" + accessToken + "&type=" + type;
        String resp = HttpUtil.get(url);
        JSONObject json = JSONUtil.parseObj(resp);
        if (json.getInt("errcode", -1) != 0) {
            throw new ServiceException("企微 jsapi_ticket 获取失败: " + json.getStr("errmsg"));
        }
        return json.getStr("ticket");
    }

    // ------------------------------------------------------------------ Feishu

    private SsoJsApiConfigVo feishuConfig(SysTenantSsoConfigVo cfg, String url) {
        if (StrUtil.isBlank(cfg.getAppId()) || StrUtil.isBlank(cfg.getAppSecret())) {
            throw new ServiceException("飞书 SSO 配置不完整（缺 appId / appSecret）");
        }
        String tenantId = cfg.getTenantId();
        String accessToken = getOrFetch(K_FEISHU_TOKEN + tenantId,
            () -> fetchFeishuTenantAccessToken(cfg));
        String jsTicket = getOrFetch(K_FEISHU_JSAPI + tenantId,
            () -> fetchFeishuJsapiTicket(accessToken));

        long ts = System.currentTimeMillis() / 1000;
        String nonce = IdUtil.fastSimpleUUID();

        SsoJsApiConfigVo vo = new SsoJsApiConfigVo();
        vo.setPlatform("feishu");
        vo.setAppId(cfg.getAppId());
        vo.setTimestamp(ts);
        vo.setNonceStr(nonce);
        vo.setSignature(sha1Signature(jsTicket, nonce, ts, url));
        return vo;
    }

    private String fetchFeishuTenantAccessToken(SysTenantSsoConfigVo cfg) {
        JSONObject body = JSONUtil.createObj()
            .set("app_id", cfg.getAppId())
            .set("app_secret", cfg.getAppSecret());
        String resp = HttpUtil.post(
            "https://open.feishu.cn/open-apis/auth/v3/tenant_access_token/internal",
            body.toString());
        JSONObject json = JSONUtil.parseObj(resp);
        if (json.getInt("code", -1) != 0) {
            throw new ServiceException("飞书 tenant_access_token 获取失败: " + json.getStr("msg"));
        }
        return json.getStr("tenant_access_token");
    }

    private String fetchFeishuJsapiTicket(String accessToken) {
        String resp = HttpRequest.post("https://open.feishu.cn/open-apis/jssdk/ticket/get")
            .header("Authorization", "Bearer " + accessToken)
            .body("{}")
            .execute()
            .body();
        JSONObject json = JSONUtil.parseObj(resp);
        if (json.getInt("code", -1) != 0) {
            throw new ServiceException("飞书 jsapi_ticket 获取失败: " + json.getStr("msg"));
        }
        JSONObject data = json.getJSONObject("data");
        if (data == null) {
            throw new ServiceException("飞书 jsapi_ticket 响应缺 data");
        }
        return data.getStr("ticket");
    }

    // ------------------------------------------------------------------ helpers

    private String getOrFetch(String cacheKey, java.util.function.Supplier<String> fetcher) {
        String cached = RedisUtils.getCacheObject(cacheKey);
        if (StrUtil.isNotBlank(cached)) {
            return cached;
        }
        String fresh = fetcher.get();
        if (StrUtil.isNotBlank(fresh)) {
            RedisUtils.setCacheObject(cacheKey, fresh, CACHE_TTL);
        }
        return fresh;
    }

    /**
     * 企微 / 飞书共用的 jsapi 签名规则：
     * {@code sha1("jsapi_ticket={t}&noncestr={n}&timestamp={ts}&url={u}")}（按字典序）
     */
    private String sha1Signature(String ticket, String nonce, long timestamp, String url) {
        String string1 = "jsapi_ticket=" + ticket
            + "&noncestr=" + nonce
            + "&timestamp=" + timestamp
            + "&url=" + url;
        return SecureUtil.sha1(string1);
    }
}
