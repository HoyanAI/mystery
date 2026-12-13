package org.dromara.web.controller;

import cn.dev33.satoken.annotation.SaIgnore;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import me.zhyd.oauth.model.AuthCallback;
import me.zhyd.oauth.model.AuthResponse;
import me.zhyd.oauth.model.AuthUser;
import me.zhyd.oauth.request.AuthRequest;
import org.dromara.common.core.constant.SystemConstants;
import org.dromara.common.core.domain.R;
import org.dromara.common.core.domain.model.LoginUser;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.social.config.PlatformAuthConfig;
import org.dromara.common.social.utils.SocialUtils;
import org.dromara.common.tenant.filter.TenantResolveFilter;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.system.domain.bo.SysSocialBo;
import org.dromara.system.domain.vo.SysClientVo;
import org.dromara.system.domain.vo.SysSocialVo;
import org.dromara.system.domain.vo.SysTenantSsoConfigVo;
import org.dromara.system.domain.vo.SysTenantVo;
import org.dromara.system.domain.vo.SysUserVo;
import org.dromara.system.service.ISysClientService;
import org.dromara.system.service.ISysSocialService;
import org.dromara.system.service.ISysTenantService;
import org.dromara.system.service.ISysUserService;
import org.dromara.system.service.ITenantSsoConfigService;
import org.dromara.web.domain.vo.LoginVo;
import org.dromara.web.domain.vo.SsoJsApiConfigVo;
import org.dromara.web.service.SsoJsApiTicketService;
import org.dromara.web.service.SysLoginService;
import org.dromara.web.service.WeComOAuthService;
import org.dromara.web.util.SocialAuthStateHolder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 租户 SSO 登录入口（钉钉 / 企微 / 飞书）。
 *
 * <ul>
 *   <li>GET /auth/sso/authorize?platform=xxx → 返回授权 URL</li>
 *   <li>POST /auth/sso/callback → OAuth 回调换取令牌并登录</li>
 *   <li>POST /auth/sso/silent-login → 免登：直接用 code 换 AuthUser 并登录</li>
 * </ul>
 *
 * <p>D1 策略：SSO 仅允许已存在的 sys_user 登录，不自动注册。
 * 匹配主键：sys_social(source, open_id) 优先，mobile 兜底。</p>
 *
 * @author SparkOne
 */
@Slf4j
@SaIgnore
@RestController
@RequestMapping("/auth/sso")
@RequiredArgsConstructor
public class SocialLoginController {

    private final ITenantSsoConfigService ssoConfigService;
    private final ISysTenantService tenantService;
    private final ISysUserService userService;
    private final ISysSocialService socialService;
    private final ISysClientService clientService;
    private final SysLoginService loginService;
    private final SocialAuthStateHolder stateHolder;
    private final SsoJsApiTicketService jsApiTicketService;
    private final WeComOAuthService weComOAuthService;

    @Value("${sparkone.social.default-client-id:e5cd7e4891bf95d1d19206ce24a7b32e}")
    private String defaultClientId;

    /**
     * 生成授权 URL。
     */
    @GetMapping("/authorize")
    public R<String> authorize(HttpServletRequest request,
                               @RequestParam("platform") String platform) {
        String tenantCode = request.getHeader(TenantResolveFilter.HEADER_NAME);
        String tenantId = resolveTenantIdOrThrow(tenantCode);
        SysTenantSsoConfigVo cfg = ssoConfigService.getByTenantAndPlatform(tenantId, platform);
        if (cfg == null || !Boolean.TRUE.equals(cfg.getLoginEnabled())) {
            return R.fail("该平台未启用");
        }
        AuthRequest ar = SocialUtils.getAuthRequest(platform, toPlatformAuthConfig(cfg));
        String state = stateHolder.sign(tenantCode, platform);
        // R.ok(String) 会命中 ok(String msg) 重载（data=null），必须用 ok(msg, data) 把 URL 放进 data
        return R.ok("操作成功", ar.authorize(state));
    }

    /**
     * 标准 OAuth 回调：code + state → 登录。
     */
    @PostMapping("/callback")
    public R<LoginVo> callback(HttpServletRequest request,
                               @Validated @RequestBody SocialCallbackBody body) {
        SocialAuthStateHolder.StatePayload s = stateHolder.verify(body.getState());
        // 子域名（X-Tenant-Code）与 state 内 tenantCode 必须一致，防止 state 被跨子域回放
        String headerCode = request.getHeader(TenantResolveFilter.HEADER_NAME);
        if (StringUtils.isNotBlank(headerCode) && !headerCode.equals(s.tenantCode())) {
            throw new ServiceException("租户标识不匹配");
        }
        String tenantId = resolveTenantIdOrThrow(s.tenantCode());
        SysTenantSsoConfigVo cfg = requireEnabledConfig(tenantId, s.platform());
        AuthRequest ar = SocialUtils.getAuthRequest(s.platform(), toPlatformAuthConfig(cfg));
        AuthCallback cb = new AuthCallback();
        cb.setCode(body.getCode());
        cb.setState(body.getState());
        AuthResponse<AuthUser> resp = ar.login(cb);
        if (!resp.ok()) {
            throw new ServiceException("授权失败: " + resp.getMsg());
        }
        return R.ok(authenticateBoundUserOrReject(tenantId, s.platform(), resp.getData()));
    }

    /**
     * 拉取平台 JS-SDK 注入配置（仅企微 wx.config + wx.agentConfig / 飞书 h5sdk.config 用）。
     *
     * <p>钉钉的 dd.runtime SDK 不需要 server 端签名，直接调 SDK 即可，故无 dingtalk 分支。</p>
     *
     * @param platform wecom / feishu
     * @param url      前端调用 SDK 时所在页面的完整 URL（含 query，去除 fragment）
     */
    @GetMapping("/jsapi-config")
    public R<SsoJsApiConfigVo> jsapiConfig(HttpServletRequest request,
                                           @RequestParam("platform") String platform,
                                           @RequestParam("url") String url) {
        String tenantCode = request.getHeader(TenantResolveFilter.HEADER_NAME);
        String tenantId = resolveTenantIdOrThrow(tenantCode);
        return R.ok(jsApiTicketService.config(tenantId, platform, url));
    }

    /**
     * 生成企微 H5 网页授权(OAuth2)跳转链接。
     *
     * <p>企微在应用内拿 code 的公开方式是 OAuth2 重定向（非 JSSDK）。前端无 token 时请求本接口，
     * 拿到链接后整页跳转；企微回跳到 {@code redirect?code=&state=}，前端再 POST /silent-login 换令牌。</p>
     *
     * @param platform wecom / wechat_enterprise
     * @param redirect 回跳落地地址（前端 origin + 标记，域名须与应用可信域名一致）
     */
    @GetMapping("/authorize-url")
    public R<String> authorizeUrl(HttpServletRequest request,
                                  @RequestParam("platform") String platform,
                                  @RequestParam("redirect") String redirect) {
        String tenantCode = request.getHeader(TenantResolveFilter.HEADER_NAME);
        String tenantId = resolveTenantIdOrThrow(tenantCode);
        SysTenantSsoConfigVo cfg = requireEnabledConfig(tenantId, platform);
        if (!isWeCom(platform)) {
            throw new ServiceException("该平台暂不支持 H5 网页授权: " + platform);
        }
        String state = stateHolder.sign(tenantCode, platform);
        // 注意：R 同时有 ok(T) 与 ok(String msg) 重载，String 实参会命中后者导致 data=null，
        // 故必须用 ok(msg, data) 双参把 URL 放进 data。
        return R.ok("操作成功", weComOAuthService.buildAuthorizeUrl(cfg, redirect, state));
    }

    /**
     * 免登：用 code 换令牌。
     *
     * <ul>
     *   <li>企微：走专用 H5 OAuth code 交换（不复用 JustAuth 扫码登录通道）。带回 state 时校验防回放。</li>
     *   <li>钉钉 / 飞书：客户端 SDK 直接拿 code，仍走 JustAuth（忽略 state 校验）。</li>
     * </ul>
     */
    @PostMapping("/silent-login")
    public R<LoginVo> silentLogin(HttpServletRequest request,
                                  @Validated @RequestBody SilentLoginBody body) {
        String tenantCode = request.getHeader(TenantResolveFilter.HEADER_NAME);
        String tenantId = resolveTenantIdOrThrow(tenantCode);
        String platform = body.getPlatform();
        SysTenantSsoConfigVo cfg = requireEnabledConfig(tenantId, platform);

        AuthUser authUser;
        if (isWeCom(platform)) {
            // OAuth 重定向流程带回 state → 校验子域与平台，防跨租户回放；JSSDK 流程无 state 时跳过
            if (StringUtils.isNotBlank(body.getState())) {
                SocialAuthStateHolder.StatePayload s = stateHolder.verify(body.getState());
                if (!tenantCode.equals(s.tenantCode()) || !platform.equalsIgnoreCase(s.platform())) {
                    throw new ServiceException("租户标识或平台不匹配");
                }
            }
            authUser = weComOAuthService.exchangeCode(cfg, body.getCode());
        } else {
            // 钉钉/飞书 code 直接来自移动端 SDK，未走 /authorize，无 state → 忽略 JustAuth state 校验
            AuthRequest ar = SocialUtils.getAuthRequest(platform, toPlatformAuthConfig(cfg), true);
            AuthCallback cb = new AuthCallback();
            cb.setCode(body.getCode());
            AuthResponse<AuthUser> resp = ar.login(cb);
            if (!resp.ok()) {
                throw new ServiceException("免登失败: " + resp.getMsg());
            }
            authUser = resp.getData();
        }
        return R.ok(authenticateBoundUserOrReject(tenantId, platform, authUser));
    }

    private static boolean isWeCom(String platform) {
        return "wecom".equalsIgnoreCase(platform) || "wechat_enterprise".equalsIgnoreCase(platform);
    }

    // ---------------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------------

    private String resolveTenantIdOrThrow(String tenantCode) {
        if (StringUtils.isBlank(tenantCode)) {
            throw new ServiceException("缺少租户标识");
        }
        SysTenantVo tenant = tenantService.queryByTenantCode(tenantCode);
        if (tenant == null || StringUtils.isBlank(tenant.getTenantId())) {
            throw new ServiceException("租户不存在: " + tenantCode);
        }
        return tenant.getTenantId();
    }

    private SysTenantSsoConfigVo requireEnabledConfig(String tenantId, String platform) {
        SysTenantSsoConfigVo cfg = ssoConfigService.getByTenantAndPlatform(tenantId, platform);
        if (cfg == null || !Boolean.TRUE.equals(cfg.getLoginEnabled())) {
            throw new ServiceException("该平台未启用");
        }
        return cfg;
    }

    private PlatformAuthConfig toPlatformAuthConfig(SysTenantSsoConfigVo vo) {
        return PlatformAuthConfig.builder()
            .platform(vo.getPlatform())
            .appId(vo.getAppId())
            .appSecret(vo.getAppSecret())
            .corpId(vo.getCorpId())
            .agentId(vo.getAgentId())
            .redirectUri(vo.getRedirectUri())
            .build();
    }

    /**
     * 在指定租户内查找已存在的 sys_user：
     * <ol>
     *   <li>优先按 sys_social(source=platform, open_id=authUser.uuid) 找已绑定用户</li>
     *   <li>兜底：mobile 不为空时按 phonenumber 查（兼容老数据 / 手工建账号）</li>
     * </ol>
     * 找不到则拒绝登录（D1 策略：不自动注册）。命中后 upsert sys_social 绑定，签发 Sa-Token。
     */
    private LoginVo authenticateBoundUserOrReject(String tenantId, String platform, AuthUser authUser) {
        SysUserVo user = lookupExistingUser(tenantId, platform, authUser);
        if (user == null) {
            throw new ServiceException("未授权访问，请联系管理员添加账号");
        }
        if (SystemConstants.DISABLE.equals(user.getStatus())) {
            throw new ServiceException("账号已停用");
        }

        // upsert sys_social 绑定
        final Long userId = user.getUserId();
        TenantHelper.dynamic(tenantId, () -> upsertSocialBinding(userId, platform, authUser));

        // 签发 Sa-Token
        return issueToken(user, tenantId);
    }

    private SysUserVo lookupExistingUser(String tenantId, String platform, AuthUser authUser) {
        String openId = authUser == null ? null : authUser.getUuid();
        if (StringUtils.isNotBlank(openId)) {
            String authId = platform + "_" + openId;
            List<SysSocialVo> existing = TenantHelper.dynamic(tenantId,
                () -> socialService.selectByAuthId(authId));
            if (CollUtil.isNotEmpty(existing)) {
                for (SysSocialVo social : existing) {
                    Long uid = social.getUserId();
                    if (uid == null) {
                        continue;
                    }
                    SysUserVo bound = TenantHelper.dynamic(tenantId, () -> userService.selectUserById(uid));
                    if (bound != null) {
                        return bound;
                    }
                }
            }
        }
        String mobile = extractMobile(authUser);
        if (StringUtils.isNotBlank(mobile)) {
            return TenantHelper.dynamic(tenantId, () -> userService.selectUserByPhonenumber(mobile));
        }
        return null;
    }

    /**
     * upsert sys_social：source/authId 与 {@code TenantSsoSyncServiceImpl.upsertSocial} 保持一致
     * （source=平台代号、authId={@code platform_openId}），保证同步建的绑定能被免登命中。
     */
    private void upsertSocialBinding(Long userId, String platform, AuthUser authUser) {
        String openId = authUser.getUuid();
        String authId = platform + "_" + openId;
        SysSocialBo bo = new SysSocialBo();
        bo.setAuthId(authId);
        bo.setSource(platform);
        bo.setOpenId(openId);
        bo.setUserId(userId);
        bo.setUserName(authUser.getUsername());
        bo.setNickName(authUser.getNickname());
        bo.setEmail(authUser.getEmail());
        bo.setAvatar(authUser.getAvatar());
        if (authUser.getToken() != null) {
            bo.setAccessToken(StringUtils.defaultString(authUser.getToken().getAccessToken(), ""));
            bo.setExpireIn(authUser.getToken().getExpireIn());
            bo.setRefreshToken(authUser.getToken().getRefreshToken());
            bo.setUnionId(authUser.getToken().getUnionId());
            bo.setScope(authUser.getToken().getScope());
        } else {
            bo.setAccessToken("");
        }

        List<SysSocialVo> existing = socialService.selectByAuthId(authId);
        if (CollUtil.isNotEmpty(existing)) {
            bo.setId(existing.get(0).getId());
            socialService.updateByBo(bo);
        } else {
            socialService.insertByBo(bo);
        }
    }

    /**
     * 仿 {@code PasswordAuthStrategy.login} 签发 Sa-Token。
     */
    private LoginVo issueToken(SysUserVo user, String tenantId) {
        SysClientVo client = clientService.queryByClientId(defaultClientId);
        if (ObjectUtil.isNull(client)) {
            throw new ServiceException("默认客户端未配置，无法签发令牌");
        }
        LoginUser loginUser = TenantHelper.dynamic(tenantId, () -> loginService.buildLoginUser(user));
        loginUser.setClientKey(client.getClientKey());
        loginUser.setDeviceType(client.getDeviceType());
        SaLoginParameter model = new SaLoginParameter();
        model.setDeviceType(client.getDeviceType());
        model.setTimeout(client.getTimeout());
        model.setActiveTimeout(client.getActiveTimeout());
        model.setExtra(LoginHelper.CLIENT_KEY, client.getClientId());
        LoginHelper.login(loginUser, model);

        LoginVo vo = new LoginVo();
        vo.setAccessToken(StpUtil.getTokenValue());
        vo.setExpireIn(StpUtil.getTokenTimeout());
        vo.setClientId(client.getClientId());
        return vo;
    }

    /**
     * 从 {@link AuthUser#getRawUserInfo()} 抽取手机号，兼容钉钉/企微/飞书字段差异。
     */
    static String extractMobile(AuthUser authUser) {
        if (authUser == null) {
            return null;
        }
        // rawUserInfo 的声明类型虽来自 JustAuth 的 fastjson JSONObject，但它实现 java.util.Map，
        // 这里按 Map 读取，自有代码不再引用 fastjson 类型
        return extractMobile((Map<String, ?>) authUser.getRawUserInfo());
    }

    /**
     * 从原始用户信息 Map 抽取手机号（飞书的 user_info 嵌套结构也支持）。
     */
    static String extractMobile(Map<String, ?> raw) {
        if (raw == null) {
            return null;
        }
        // 常见字段：mobile / phone / phoneNumber / phonenumber
        for (String key : new String[]{"mobile", "phone", "phoneNumber", "phonenumber"}) {
            Object v = raw.get(key);
            if (v != null && StringUtils.isNotBlank(v.toString())) {
                return v.toString().trim();
            }
        }
        // 飞书 user_info 嵌套结构
        Object userInfo = raw.get("user_info");
        if (userInfo instanceof Map<?, ?> inner) {
            for (String key : new String[]{"mobile", "phone", "phoneNumber"}) {
                Object v = inner.get(key);
                if (v != null && StringUtils.isNotBlank(v.toString())) {
                    return v.toString().trim();
                }
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------
    // request bodies
    // ---------------------------------------------------------------------

    @Data
    public static class SocialCallbackBody {
        @NotBlank(message = "code 不能为空")
        private String code;
        @NotBlank(message = "state 不能为空")
        private String state;
    }

    @Data
    public static class SilentLoginBody {
        @NotBlank(message = "platform 不能为空")
        private String platform;
        @NotBlank(message = "code 不能为空")
        private String code;
        /** OAuth 重定向流程回传的 state（JSSDK 流程为空） */
        private String state;
    }
}
