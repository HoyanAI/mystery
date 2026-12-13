package org.dromara.common.social.utils;

import cn.hutool.core.util.ObjectUtil;
import me.zhyd.oauth.config.AuthConfig;
import me.zhyd.oauth.exception.AuthException;
import me.zhyd.oauth.model.AuthCallback;
import me.zhyd.oauth.model.AuthResponse;
import me.zhyd.oauth.model.AuthUser;
import me.zhyd.oauth.request.*;
import org.dromara.common.core.utils.SpringUtils;
import org.dromara.common.social.config.PlatformAuthConfig;
import org.dromara.common.social.config.properties.SocialLoginConfigProperties;
import org.dromara.common.social.config.properties.SocialProperties;
import org.dromara.common.social.gitea.AuthGiteaRequest;
import org.dromara.common.social.maxkey.AuthMaxKeyRequest;
import org.dromara.common.social.topiam.AuthTopIamRequest;

/**
 * 认证授权工具类
 *
 * @author thiszhc
 */
public class SocialUtils  {

    private static final AuthRedisStateCache STATE_CACHE = SpringUtils.getBean(AuthRedisStateCache.class);

    @SuppressWarnings("unchecked")
    public static AuthResponse<AuthUser> loginAuth(String source, String code, String state, SocialProperties socialProperties) throws AuthException {
        AuthRequest authRequest = getAuthRequest(source, socialProperties);
        AuthCallback callback = new AuthCallback();
        callback.setCode(code);
        callback.setState(state);
        return authRequest.login(callback);
    }

    public static AuthRequest getAuthRequest(String source, SocialProperties socialProperties) throws AuthException {
        SocialLoginConfigProperties obj = socialProperties.getType().get(source);
         if (ObjectUtil.isNull(obj)) {
            throw new AuthException("不支持的第三方登录类型");
        }
        AuthConfig.AuthConfigBuilder builder = AuthConfig.builder()
            .clientId(obj.getClientId())
            .clientSecret(obj.getClientSecret())
            .redirectUri(obj.getRedirectUri())
            .scopes(obj.getScopes());
        return switch (source.toLowerCase()) {
            case "dingtalk" -> new AuthDingTalkV2Request(builder.build(), STATE_CACHE);
            case "baidu" -> new AuthBaiduRequest(builder.build(), STATE_CACHE);
            case "github" -> new AuthGithubRequest(builder.build(), STATE_CACHE);
            case "gitee" -> new AuthGiteeRequest(builder.build(), STATE_CACHE);
            case "weibo" -> new AuthWeiboRequest(builder.build(), STATE_CACHE);
            case "coding" -> new AuthCodingRequest(builder.build(), STATE_CACHE);
            case "oschina" -> new AuthOschinaRequest(builder.build(), STATE_CACHE);
            // 支付宝在创建回调地址时，不允许使用localhost或者127.0.0.1，所以这儿的回调地址使用的局域网内的ip
            case "alipay_wallet" -> new AuthAlipayRequest(builder.build(), socialProperties.getType().get("alipay_wallet").getAlipayPublicKey(), STATE_CACHE);
            case "qq" -> new AuthQqRequest(builder.build(), STATE_CACHE);
            case "wechat_open" -> new AuthWeChatOpenRequest(builder.build(), STATE_CACHE);
            case "taobao" -> new AuthTaobaoRequest(builder.build(), STATE_CACHE);
            case "douyin" -> new AuthDouyinRequest(builder.build(), STATE_CACHE);
            case "linkedin" -> new AuthLinkedinRequest(builder.build(), STATE_CACHE);
            case "microsoft" -> new AuthMicrosoftRequest(builder.build(), STATE_CACHE);
            case "renren" -> new AuthRenrenRequest(builder.build(), STATE_CACHE);
            case "stack_overflow" -> new AuthStackOverflowRequest(builder.stackOverflowKey(obj.getStackOverflowKey()).build(), STATE_CACHE);
            case "huawei" -> new AuthHuaweiV3Request(builder.build(), STATE_CACHE);
            case "wechat_enterprise" -> new AuthWeChatEnterpriseQrcodeV2Request(builder.agentId(obj.getAgentId()).build(), STATE_CACHE);
            case "gitlab" -> new AuthGitlabRequest(builder.build(), STATE_CACHE);
            case "wechat_mp" -> new AuthWeChatMpRequest(builder.build(), STATE_CACHE);
            case "aliyun" -> new AuthAliyunRequest(builder.build(), STATE_CACHE);
            case "maxkey" -> new AuthMaxKeyRequest(builder.build(), STATE_CACHE);
            case "topiam" -> new AuthTopIamRequest(builder.build(), STATE_CACHE);
            case "gitea" -> new AuthGiteaRequest(builder.build(), STATE_CACHE);
            default -> throw new AuthException("未获取到有效的Auth配置");
        };
    }

    /**
     * 基于租户级配置构建 AuthRequest（多租户 SSO 使用）。
     *
     * <p>当前支持 dingtalk / wecom（wechat_enterprise）/ feishu；其余平台继续走
     * {@link #getAuthRequest(String, SocialProperties)} 全局 yml 配置。</p>
     *
     * @param platform 平台 dingtalk / wecom / feishu
     * @param cfg      租户级配置（AppSecret 已明文）
     * @return 对应平台的 AuthRequest
     */
    public static AuthRequest getAuthRequest(String platform, PlatformAuthConfig cfg) throws AuthException {
        return getAuthRequest(platform, cfg, false);
    }

    /**
     * 基于租户级配置构建 AuthRequest，可选择忽略 JustAuth 的 state 校验。
     *
     * <p>免登（silent-login）场景下 code 直接来自移动端 SDK，未走 {@code /authorize}，
     * 因此 state 既为空也未缓存进 STATE_CACHE。此时必须 {@code ignoreState=true}，
     * 否则 {@code AuthDefaultRequest.login} 会在 {@code AuthChecker.checkState} 抛出
     * ILLEGAL_STATUS（与 {@code XcxAuthStrategy} 关闭 state 校验同理）。</p>
     *
     * @param platform    平台 dingtalk / wecom / feishu
     * @param cfg         租户级配置（AppSecret 已明文）
     * @param ignoreState 是否忽略 state 校验（免登传 true，标准 OAuth 回调传 false）
     * @return 对应平台的 AuthRequest
     */
    public static AuthRequest getAuthRequest(String platform, PlatformAuthConfig cfg, boolean ignoreState) throws AuthException {
        if (ObjectUtil.isNull(cfg)) {
            throw new AuthException("未获取到有效的 SSO 配置");
        }
        AuthConfig.AuthConfigBuilder builder = AuthConfig.builder()
            .clientId(cfg.getAppId())
            .clientSecret(cfg.getAppSecret())
            .redirectUri(cfg.getRedirectUri())
            .ignoreCheckState(ignoreState);
        return switch (platform.toLowerCase()) {
            case "dingtalk" -> new AuthDingTalkV2Request(builder.build(), STATE_CACHE);
            case "wecom", "wechat_enterprise" ->
                new AuthWeChatEnterpriseQrcodeV2Request(builder.agentId(cfg.getAgentId()).build(), STATE_CACHE);
            case "feishu", "lark" -> new AuthFeishuRequest(builder.build(), STATE_CACHE);
            default -> throw new AuthException("租户 SSO 暂不支持该平台: " + platform);
        };
    }
}

