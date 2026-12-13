package org.dromara.web.service.impl;

import lombok.RequiredArgsConstructor;
import org.dromara.common.core.enums.LoginType;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.bo.GsVisitorLoginBo;
import org.dromara.gs.visitor.service.GsVisitorSmsService;
import org.dromara.system.domain.vo.SysClientVo;
import org.dromara.web.domain.vo.LoginVo;
import org.dromara.web.service.IAuthStrategy;
import org.springframework.stereotype.Service;

/**
 * 访问员短信登录（授权类型 visitor_sms）
 *
 * @author jin
 */
@Service("visitor_sms" + IAuthStrategy.BASE_NAME)
@RequiredArgsConstructor
public class VisitorSmsAuthStrategy implements IAuthStrategy {

    private final VisitorLoginSupport support;
    private final GsVisitorSmsService smsService;

    @Override
    public LoginVo login(String body, SysClientVo client) {
        GsVisitorLoginBo bo = support.parse(body);
        if (StringUtils.isBlank(bo.getSmsCode())) {
            throw new ServiceException("短信验证码不能为空");
        }
        return support.login(bo, client, LoginType.SMS,
            visitor -> !smsService.verify(bo.getMobile(), GsVisitorConstants.SMS_SCENE_LOGIN, bo.getSmsCode()));
    }
}
