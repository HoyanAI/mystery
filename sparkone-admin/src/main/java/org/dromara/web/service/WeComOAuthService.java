package org.dromara.web.service;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import me.zhyd.oauth.model.AuthUser;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.redis.utils.RedisUtils;
import org.dromara.system.domain.vo.SysTenantSsoConfigVo;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * 企业微信「网页应用」H5 网页授权(OAuth2)专用服务。
 *
 * <p>企微在应用内拿登录 code 的公开方案是 OAuth2 重定向
 * （{@code https://open.weixin.qq.com/connect/oauth2/authorize?...scope=snsapi_base&agentid=...#wechat_redirect}），
 * 回跳后用 code 调 {@code /cgi-bin/auth/getuserinfo} 换 userid。</p>
 *
 * <p>刻意<b>不复用</b> JustAuth 的 {@code AuthWeChatEnterpriseQrcodeV2Request}：那是企业微信
 * 「扫码登录」方向，其取详情走 {@code /cgi-bin/auth/getuserdetail}（需 {@code user_ticket}，
 * 仅 {@code snsapi_privateinfo} 手动授权才返回），与 H5 {@code snsapi_base} 静默授权语义不符。</p>
 *
 * @author SparkOne
 */
@Slf4j
@Service
public class WeComOAuthService {

    private static final String AUTHORIZE_BASE = "https://open.weixin.qq.com/connect/oauth2/authorize";
    private static final String GET_TOKEN_URL = "https://qyapi.weixin.qq.com/cgi-bin/gettoken";
    private static final String GET_USERINFO_URL = "https://qyapi.weixin.qq.com/cgi-bin/auth/getuserinfo";

    /** 复用 {@code SsoJsApiTicketService} 的 access_token 缓存键，避免重复取 token */
    private static final String K_WECOM_TOKEN = "sso:wecom:access_token:";
    private static final Duration TOKEN_TTL = Duration.ofSeconds(7000);

    /**
     * 构造企微 H5 网页授权链接（snsapi_base 静默授权，返回 UserId）。
     *
     * @param cfg         租户企微配置
     * @param redirectUri 回跳地址（前端落地页，域名须与应用可信域名一致；本方法内部做 urlencode）
     * @param state       CSRF state（可空）
     */
    public String buildAuthorizeUrl(SysTenantSsoConfigVo cfg, String redirectUri, String state) {
        if (StrUtil.isBlank(cfg.getCorpId()) || StrUtil.isBlank(cfg.getAgentId())) {
            throw new ServiceException("企微 SSO 配置不完整（缺 corpId / agentId）");
        }
        if (StrUtil.isBlank(redirectUri)) {
            throw new ServiceException("redirect 不能为空");
        }
        String enc = URLEncoder.encode(redirectUri, StandardCharsets.UTF_8);
        return AUTHORIZE_BASE
            + "?appid=" + cfg.getCorpId()
            + "&redirect_uri=" + enc
            + "&response_type=code"
            + "&scope=snsapi_base"
            + "&agentid=" + cfg.getAgentId()
            + "&state=" + StrUtil.nullToEmpty(state)
            + "#wechat_redirect";
    }

    /**
     * 用 H5 OAuth code 换取企业成员 userid，封装为 {@link AuthUser}（uuid=userid，与通讯录同步绑定一致）。
     *
     * <p>非企业成员（接口仅返回 openid、无 userid）直接拒绝——与 D1「仅允许已存在成员登录」一致。</p>
     */
    public AuthUser exchangeCode(SysTenantSsoConfigVo cfg, String code) {
        if (StrUtil.isBlank(cfg.getCorpId()) || StrUtil.isBlank(cfg.getAppSecret())) {
            throw new ServiceException("企微 SSO 配置不完整（缺 corpId / appSecret）");
        }
        String token = getAccessToken(cfg);
        String resp = HttpUtil.get(GET_USERINFO_URL + "?access_token=" + token + "&code=" + code);
        return parseUserInfo(resp);
    }

    /**
     * 解析 {@code /cgi-bin/auth/getuserinfo} 响应：errcode 缺失或非 0 即失败；无 userid 视为非企业成员。
     *
     * <p>rawUserInfo 不再设置：其声明类型是 JustAuth 内部的 fastjson JSONObject，自有代码不再引用；
     * 下游唯一读取点 {@code SocialLoginController.extractMobile} 对 null 与「只含 userid」都返回 null，行为一致。</p>
     */
    static AuthUser parseUserInfo(String resp) {
        JSONObject json = JSONUtil.parseObj(resp);
        if (json.getInt("errcode", -1) != 0) {
            throw new ServiceException("企微换取用户身份失败: " + json.getStr("errmsg"));
        }
        String userId = json.getStr("userid");
        if (StrUtil.isBlank(userId)) {
            throw new ServiceException("非企业成员或不在应用可见范围，无法免登");
        }
        return AuthUser.builder()
            .uuid(userId)
            .username(userId)
            .source("wecom")
            .build();
    }

    private String getAccessToken(SysTenantSsoConfigVo cfg) {
        String key = K_WECOM_TOKEN + cfg.getTenantId();
        String cached = RedisUtils.getCacheObject(key);
        if (StrUtil.isNotBlank(cached)) {
            return cached;
        }
        String resp = HttpUtil.get(GET_TOKEN_URL
            + "?corpid=" + cfg.getCorpId() + "&corpsecret=" + cfg.getAppSecret());
        String token = parseAccessToken(resp);
        if (StrUtil.isNotBlank(token)) {
            RedisUtils.setCacheObject(key, token, TOKEN_TTL);
        }
        return token;
    }

    /**
     * 解析 {@code /cgi-bin/gettoken} 响应：errcode 缺失或非 0 即失败，成功时返回 access_token（可能为 null）。
     */
    static String parseAccessToken(String resp) {
        JSONObject json = JSONUtil.parseObj(resp);
        if (json.getInt("errcode", -1) != 0) {
            log.error("[WeCom] 获取 access_token 失败: {}", resp);
            throw new ServiceException("企微 access_token 获取失败: " + json.getStr("errmsg"));
        }
        return json.getStr("access_token");
    }
}
