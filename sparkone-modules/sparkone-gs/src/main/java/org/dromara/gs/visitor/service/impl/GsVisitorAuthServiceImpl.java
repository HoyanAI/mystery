package org.dromara.gs.visitor.service.impl;

import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.constant.SystemConstants;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.DateUtils;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.domain.bo.GsVisitorRegisterBo;
import org.dromara.gs.visitor.domain.vo.GsVisitorProfileVo;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.dromara.gs.visitor.service.GsVisitorSmsService;
import org.dromara.gs.visitor.service.IGsVisitorAuthService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 访问员注册、登录相关服务
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsVisitorAuthServiceImpl implements IGsVisitorAuthService {

    private final GsVisitorMapper baseMapper;
    private final GsVisitorSmsService smsService;

    @Override
    public void register(GsVisitorRegisterBo bo) {
        if (!smsService.verify(bo.getMobile(), GsVisitorConstants.SMS_SCENE_REGISTER, bo.getSmsCode())) {
            throw new ServiceException("短信验证码错误或已过期");
        }
        if (existsMobile(bo.getMobile())) {
            throw new ServiceException("该手机号已注册");
        }
        GsVisitor visitor = new GsVisitor();
        visitor.setMobile(bo.getMobile());
        visitor.setEmail(bo.getEmail());
        visitor.setPassword(BCrypt.hashpw(bo.getPassword()));
        visitor.setNickName(StringUtils.blankToDefault(bo.getNickName(), maskMobile(bo.getMobile())));
        visitor.setAuthStatus(GsVisitorConstants.AUTH_REGISTERED);
        visitor.setStatus(SystemConstants.NORMAL);
        try {
            baseMapper.insert(visitor);
        } catch (DuplicateKeyException e) {
            // 并发注册同一手机号时由唯一索引兜底
            throw new ServiceException("该手机号已注册");
        }
    }

    @Override
    public GsVisitor loadForLogin(String mobile) {
        return baseMapper.selectOne(new LambdaQueryWrapper<GsVisitor>().eq(GsVisitor::getMobile, mobile));
    }

    @Override
    public void recordLogin(Long visitorId, String ip) {
        GsVisitor visitor = new GsVisitor();
        visitor.setVisitorId(visitorId);
        visitor.setLoginIp(ip);
        visitor.setLoginDate(DateUtils.getNowDate());
        baseMapper.updateById(visitor);
    }

    @Override
    public GsVisitorProfileVo getProfile(Long visitorId) {
        GsVisitorProfileVo vo = baseMapper.selectVoById(visitorId);
        if (vo == null) {
            throw new ServiceException("访问员不存在");
        }
        return vo;
    }

    private boolean existsMobile(String mobile) {
        return baseMapper.exists(new LambdaQueryWrapper<GsVisitor>().eq(GsVisitor::getMobile, mobile));
    }

    private static String maskMobile(String mobile) {
        return mobile.substring(0, 3) + "****" + mobile.substring(7);
    }
}
