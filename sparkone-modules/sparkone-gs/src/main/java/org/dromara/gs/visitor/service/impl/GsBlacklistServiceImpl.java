package org.dromara.gs.visitor.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.DateUtils;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.common.GsStaffGuard;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsBlacklist;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.domain.bo.GsBlacklistBo;
import org.dromara.gs.visitor.domain.vo.GsBlacklistVo;
import org.dromara.gs.visitor.event.GsVisitorDeactivatedEvent;
import org.dromara.gs.visitor.mapper.GsBlacklistMapper;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.dromara.gs.visitor.service.IGsBlacklistService;
import org.dromara.gs.visitor.util.GsIdCardUtil;
import org.dromara.gs.visitor.util.GsVisitorSessionUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 平台黑名单服务。gs_visitor_blacklist、gs_visitor 都是平台级表，这里不写租户条件
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsBlacklistServiceImpl implements IGsBlacklistService {

    private final GsBlacklistMapper baseMapper;
    private final GsVisitorMapper visitorMapper;
    private final ApplicationEventPublisher eventPublisher;

    /** 身份证号哈希密钥 */
    @Value("${gs.visitor.id-hash-key}")
    private String idHashKey;

    @Override
    public TableDataInfo<GsBlacklistVo> selectPage(GsBlacklistBo bo, PageQuery pageQuery) {
        GsStaffGuard.requireInternalStaff();
        LambdaQueryWrapper<GsBlacklist> lqw = new LambdaQueryWrapper<>();
        lqw.like(StrUtil.isNotBlank(bo.getRealName()), GsBlacklist::getRealName, bo.getRealName());
        lqw.eq(StrUtil.isNotBlank(bo.getStatus()), GsBlacklist::getStatus, bo.getStatus());
        lqw.orderByDesc(GsBlacklist::getCreateTime);
        IPage<GsBlacklistVo> page = baseMapper.selectVoPage(pageQuery.build(), lqw, GsBlacklistVo.class);
        return TableDataInfo.build(page);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void add(GsBlacklistBo bo) {
        GsStaffGuard.requireInternalStaff();
        if (StringUtils.isBlank(bo.getReason())) {
            throw new ServiceException("拉黑原因不能为空");
        }
        String idCard;
        String realName = bo.getRealName();
        Long visitorId = bo.getVisitorId();
        if (visitorId != null) {
            GsVisitor visitor = visitorMapper.selectById(visitorId);
            if (visitor == null) {
                throw new ServiceException("访问员不存在");
            }
            if (StringUtils.isBlank(visitor.getIdCard())) {
                throw new ServiceException("该访问员尚未提交身份证号，请直接按身份证号拉黑");
            }
            idCard = visitor.getIdCard();
            if (StringUtils.isBlank(realName)) {
                realName = visitor.getRealName();
            }
        } else {
            idCard = bo.getIdCard();
        }
        if (!GsIdCardUtil.isValid(idCard)) {
            throw new ServiceException("身份证号格式不正确");
        }
        idCard = GsIdCardUtil.normalize(idCard);
        String hash = GsIdCardUtil.hash(idHashKey, idCard);
        // 与访问员提交认证串行化
        visitorMapper.lockIdCardHash(hash);
        if (hasActive(hash)) {
            throw new ServiceException("该身份证号已在黑名单中");
        }
        List<GsVisitor> matched = visitorMapper.selectList(new LambdaQueryWrapper<GsVisitor>().eq(GsVisitor::getIdCardHash, hash));

        GsBlacklist entity = new GsBlacklist();
        entity.setIdCardHash(hash);
        entity.setIdCard(idCard);
        entity.setRealName(realName);
        entity.setVisitorId(matched.isEmpty() ? visitorId : matched.get(0).getVisitorId());
        entity.setReason(bo.getReason().trim());
        entity.setStatus(GsVisitorConstants.BLACKLIST_ACTIVE);
        // 记下命中访问员原来的状态，解除时恢复（多个命中时取第一个，同一身份证号至多一个未删除访问员）
        if (!matched.isEmpty()) {
            entity.setVisitorPrevStatus(matched.get(0).getStatus());
        }
        try {
            baseMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            throw new ServiceException("该身份证号已在黑名单中");
        }
        for (GsVisitor visitor : matched) {
            visitorMapper.update(null, new LambdaUpdateWrapper<GsVisitor>()
                .eq(GsVisitor::getVisitorId, visitor.getVisitorId())
                .set(GsVisitor::getStatus, GsVisitorConstants.STATUS_BLACKLISTED));
            eventPublisher.publishEvent(new GsVisitorDeactivatedEvent(visitor.getVisitorId(), "拉黑：" + entity.getReason()));
            GsVisitorSessionUtil.logoutAfterCommit(visitor.getVisitorId());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void release(Long blacklistId, String reason) {
        GsStaffGuard.requireInternalStaff();
        if (StringUtils.isBlank(reason)) {
            throw new ServiceException("解除原因不能为空");
        }
        GsBlacklist record = baseMapper.selectById(blacklistId);
        if (record == null) {
            throw new ServiceException("黑名单记录不存在");
        }
        int rows = baseMapper.update(null, new LambdaUpdateWrapper<GsBlacklist>()
            .eq(GsBlacklist::getBlacklistId, blacklistId)
            .eq(GsBlacklist::getStatus, GsVisitorConstants.BLACKLIST_ACTIVE)
            .set(GsBlacklist::getStatus, GsVisitorConstants.BLACKLIST_RELEASED)
            .set(GsBlacklist::getReleaseBy, LoginHelper.getUserId())
            .set(GsBlacklist::getReleaseTime, DateUtils.getNowDate())
            .set(GsBlacklist::getReleaseReason, reason.trim()));
        if (rows == 0) {
            throw new ServiceException("该记录已解除");
        }
        // 只恢复仍处于已拉黑状态的访问员，恢复为拉黑前的状态（为空按正常）
        String restore = StringUtils.isBlank(record.getVisitorPrevStatus())
            || GsVisitorConstants.STATUS_BLACKLISTED.equals(record.getVisitorPrevStatus())
            ? GsVisitorConstants.STATUS_NORMAL : record.getVisitorPrevStatus();
        visitorMapper.update(null, new LambdaUpdateWrapper<GsVisitor>()
            .eq(GsVisitor::getIdCardHash, record.getIdCardHash())
            .eq(GsVisitor::getStatus, GsVisitorConstants.STATUS_BLACKLISTED)
            .set(GsVisitor::getStatus, restore));
    }

    private boolean hasActive(String hash) {
        return baseMapper.exists(new LambdaQueryWrapper<GsBlacklist>()
            .eq(GsBlacklist::getIdCardHash, hash)
            .eq(GsBlacklist::getStatus, GsVisitorConstants.BLACKLIST_ACTIVE));
    }
}
