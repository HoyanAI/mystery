package org.dromara.web.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.constant.SystemConstants;
import org.dromara.common.core.domain.model.LoginUser;
import org.dromara.common.core.enums.LoginType;
import org.dromara.common.core.enums.UserType;
import org.dromara.common.core.exception.user.UserException;
import org.dromara.common.core.utils.ValidatorUtils;
import org.dromara.common.json.utils.JsonUtils;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.domain.bo.GsVisitorLoginBo;
import org.dromara.gs.visitor.service.IGsVisitorAuthService;
import org.dromara.system.domain.vo.SysClientVo;
import org.dromara.web.domain.vo.LoginVo;
import org.dromara.web.service.SysLoginService;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 访问员登录的公共流程（06 账号与租户方案 2.3）：按手机号取访问员、校验凭证与失败次数、组装不带租户的 LoginUser 并发令牌。
 * 失败次数的键带 {@code visitor:} 前缀，与同名的后台用户分开。
 *
 * @author jin
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VisitorLoginSupport {

    private final IGsVisitorAuthService visitorAuthService;
    private final SysLoginService loginService;

    /**
     * 解析并校验请求体
     */
    public GsVisitorLoginBo parse(String body) {
        GsVisitorLoginBo bo = JsonUtils.parseObject(body, GsVisitorLoginBo.class);
        ValidatorUtils.validate(bo);
        return bo;
    }

    /**
     * 校验凭证并登录
     *
     * @param loginType   用于失败次数提示的登录类型
     * @param credentialWrong 凭证是否错误
     */
    public LoginVo login(GsVisitorLoginBo bo, SysClientVo client, LoginType loginType, Predicate<GsVisitor> credentialWrong) {
        String account = "visitor:" + bo.getMobile();
        // 整段放在 ignore 里：匿名请求可能带着按子域名解析出的租户（X-Tenant-Code），
        // 否则失败计数的 Redis 键会被加上租户前缀，换个子域名就能重新获得一轮尝试次数
        GsVisitor visitor = TenantHelper.ignore(() -> {
            GsVisitor found = visitorAuthService.loadForLogin(bo.getMobile());
            // 未注册也按“凭证错误”计数、给出相同提示，不暴露手机号是否已注册
            loginService.checkLogin(loginType, null, account, () -> found == null || credentialWrong.test(found));
            return found;
        });
        // 凭证正确后才提示停用或拉黑，只有知道密码或验证码的人能看到；只有状态 0 能登录
        if (!SystemConstants.NORMAL.equals(visitor.getStatus())) {
            throw new UserException("user.blocked", bo.getMobile());
        }

        LoginUser loginUser = new LoginUser();
        loginUser.setUserType(UserType.VISITOR.getUserType());
        loginUser.setUserId(visitor.getVisitorId());
        loginUser.setTenantId(null);
        loginUser.setUsername(visitor.getMobile());
        loginUser.setNickname(visitor.getNickName());
        loginUser.setMenuPermission(Set.of(GsVisitorConstants.SELF_PERMISSION));
        loginUser.setRolePermission(Set.of(GsVisitorConstants.ROLE_KEY));
        loginUser.setRoles(new ArrayList<>());
        loginUser.setClientKey(client.getClientKey());
        loginUser.setDeviceType(client.getDeviceType());

        SaLoginParameter model = new SaLoginParameter();
        model.setDeviceType(client.getDeviceType());
        model.setTimeout(client.getTimeout());
        model.setActiveTimeout(client.getActiveTimeout());
        model.setExtra(LoginHelper.CLIENT_KEY, client.getClientId());
        LoginHelper.login(loginUser, model);

        LoginVo loginVo = new LoginVo();
        loginVo.setAccessToken(StpUtil.getTokenValue());
        loginVo.setExpireIn(StpUtil.getTokenTimeout());
        loginVo.setClientId(client.getClientId());
        return loginVo;
    }
}
