package org.dromara.web.service.impl;

import cn.hutool.crypto.digest.BCrypt;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.enums.LoginType;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.gs.visitor.domain.bo.GsVisitorLoginBo;
import org.dromara.system.domain.vo.SysClientVo;
import org.dromara.web.domain.vo.LoginVo;
import org.dromara.web.service.IAuthStrategy;
import org.springframework.stereotype.Service;

/**
 * 访问员密码登录（授权类型 visitor_password）
 *
 * @author jin
 */
@Service("visitor_password" + IAuthStrategy.BASE_NAME)
@RequiredArgsConstructor
public class VisitorPasswordAuthStrategy implements IAuthStrategy {

    private final VisitorLoginSupport support;

    @Override
    public LoginVo login(String body, SysClientVo client) {
        GsVisitorLoginBo bo = support.parse(body);
        if (StringUtils.isBlank(bo.getPassword())) {
            throw new ServiceException("密码不能为空");
        }
        return support.login(bo, client, LoginType.PASSWORD,
            visitor -> !BCrypt.checkpw(bo.getPassword(), visitor.getPassword()));
    }
}
