package org.dromara.gs.visitor.service.impl;

import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.constant.SystemConstants;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.DateUtils;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.gs.exam.service.GsGlobalExamGate;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.domain.GsBlacklist;
import org.dromara.gs.visitor.domain.bo.GsVisitorAuthProfileBo;
import org.dromara.gs.visitor.domain.bo.GsVisitorRegisterBo;
import org.dromara.gs.visitor.mapper.GsBlacklistMapper;
import org.dromara.gs.visitor.service.GsVisitorAuthStateMachine;
import org.dromara.gs.visitor.util.GsIdCardUtil;
import cn.hutool.core.util.DesensitizedUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.dromara.common.core.utils.MapstructUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import java.util.Date;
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
    private final GsBlacklistMapper blacklistMapper;
    private final GsVisitorSmsService smsService;
    private final GsGlobalExamGate examGate;

    /** 身份证号哈希密钥 */
    @Value("${gs.visitor.id-hash-key}")
    private String idHashKey;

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
        GsVisitor visitor = baseMapper.selectById(visitorId);
        if (visitor == null) {
            throw new ServiceException("访问员不存在");
        }
        GsVisitorProfileVo vo = MapstructUtils.convert(visitor, GsVisitorProfileVo.class);
        // 身份证号对本人也打码，不依赖 @Sensitive 的权限判断
        vo.setIdCard(StringUtils.isBlank(visitor.getIdCard()) ? null : DesensitizedUtil.idCardNum(visitor.getIdCard(), 3, 4));
        vo.setCommitmentSigned(visitor.getCommitmentSignedTime() != null);
        vo.setExamRequired(examGate.pending(visitor));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitAuthProfile(Long visitorId, GsVisitorAuthProfileBo bo) {
        GsVisitor visitor = baseMapper.selectById(visitorId);
        if (visitor == null) {
            throw new ServiceException("访问员不存在");
        }
        String current = visitor.getAuthStatus();
        GsVisitorAuthStateMachine.transit(current, GsVisitorConstants.AUTH_PENDING);
        if (!GsVisitorConstants.STATUS_NORMAL.equals(visitor.getStatus())) {
            throw new ServiceException("账号状态异常，不能提交认证");
        }
        examGate.requirePassed(visitor);
        if (!Boolean.TRUE.equals(bo.getCommitmentAccepted())) {
            throw new ServiceException("请阅读并同意承诺书");
        }
        String idCard = GsIdCardUtil.normalize(bo.getIdCard());
        if (!GsIdCardUtil.isValid(idCard)) {
            throw new ServiceException("身份证号格式不正确");
        }
        String hash = GsIdCardUtil.hash(idHashKey, idCard);
        // 与拉黑串行化：同一身份证号的提交认证和拉黑不能交错
        baseMapper.lockIdCardHash(hash);
        if (blacklistMapper.exists(new LambdaQueryWrapper<GsBlacklist>()
            .eq(GsBlacklist::getIdCardHash, hash).eq(GsBlacklist::getStatus, GsVisitorConstants.BLACKLIST_ACTIVE))) {
            throw new ServiceException("该身份证号无法认证，如有疑问请联系平台");
        }
        if (baseMapper.exists(new LambdaQueryWrapper<GsVisitor>()
            .eq(GsVisitor::getIdCardHash, hash).ne(GsVisitor::getVisitorId, visitorId))) {
            throw new ServiceException("该身份证号已被其他账号使用");
        }
        Date now = DateUtils.getNowDate();
        GsVisitor update = new GsVisitor();
        update.setRealName(bo.getRealName().trim());
        update.setIdCard(idCard);
        update.setIdCardHash(hash);
        update.setCity(bo.getCity().trim());
        update.setCommitmentVersion(GsVisitorConstants.COMMITMENT_VERSION);
        update.setCommitmentSignedTime(now);
        update.setAuthSubmitTime(now);
        update.setAuthStatus(GsVisitorConstants.AUTH_PENDING);
        // 以当前状态为条件，防止并发提交或审核同时发生；驳回原因在这里清空
        LambdaUpdateWrapper<GsVisitor> wrapper = new LambdaUpdateWrapper<GsVisitor>()
            .eq(GsVisitor::getVisitorId, visitorId)
            .eq(GsVisitor::getAuthStatus, current)
            .set(GsVisitor::getAuthRejectReason, null);
        int rows;
        try {
            rows = baseMapper.update(update, wrapper);
        } catch (DuplicateKeyException e) {
            throw new ServiceException("该身份证号已被其他账号使用");
        }
        if (rows == 0) {
            throw new ServiceException("认证状态已变化，请刷新后重试");
        }
    }

    private boolean existsMobile(String mobile) {
        return baseMapper.exists(new LambdaQueryWrapper<GsVisitor>().eq(GsVisitor::getMobile, mobile));
    }

    private static String maskMobile(String mobile) {
        return mobile.substring(0, 3) + "****" + mobile.substring(7);
    }
}
