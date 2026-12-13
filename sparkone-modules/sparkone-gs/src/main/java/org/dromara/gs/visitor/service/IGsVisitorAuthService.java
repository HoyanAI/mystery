package org.dromara.gs.visitor.service;

import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.domain.bo.GsVisitorAuthProfileBo;
import org.dromara.gs.visitor.domain.bo.GsVisitorRegisterBo;
import org.dromara.gs.visitor.domain.vo.GsVisitorProfileVo;

/**
 * 访问员注册、登录相关服务
 *
 * @author jin
 */
public interface IGsVisitorAuthService {

    /**
     * 注册。校验注册场景的短信验证码，手机号平台内唯一
     */
    void register(GsVisitorRegisterBo bo);

    /**
     * 按手机号取登录用的访问员（含密码）。不存在返回 null
     */
    GsVisitor loadForLogin(String mobile);

    /**
     * 记录最后登录的 IP 和时间
     */
    void recordLogin(Long visitorId, String ip);

    /**
     * 访问员本人的个人信息
     */
    GsVisitorProfileVo getProfile(Long visitorId);

    /**
     * 访问员提交认证资料。只允许已注册或已驳回的访问员提交，提交后进入待审核
     */
    void submitAuthProfile(Long visitorId, GsVisitorAuthProfileBo bo);
}
