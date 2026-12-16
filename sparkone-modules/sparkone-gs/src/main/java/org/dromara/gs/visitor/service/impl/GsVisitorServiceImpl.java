package org.dromara.gs.visitor.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.DateUtils;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.common.GsStaffGuard;
import org.dromara.gs.task.listener.GsVisitorDeactivatedListener;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.domain.bo.GsVisitorBo;
import org.dromara.gs.visitor.domain.vo.GsVisitorStatusResultVo;
import org.dromara.gs.visitor.domain.vo.GsVisitorVo;
import org.dromara.gs.visitor.event.GsVisitorVerifiedEvent;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.dromara.gs.visitor.service.GsVisitorAuthStateMachine;
import org.dromara.gs.visitor.service.IGsVisitorService;
import org.dromara.gs.visitor.util.GsVisitorSessionUtil;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

/**
 * 访问员后台管理服务。gs_visitor 是平台级表，这里不写租户条件
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
@Slf4j
public class GsVisitorServiceImpl implements IGsVisitorService {

    private final GsVisitorMapper baseMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final GsVisitorDeactivatedListener deactivatedListener;
    private final PlatformTransactionManager transactionManager;

    @Override
    public TableDataInfo<GsVisitorVo> selectPage(GsVisitorBo bo, PageQuery pageQuery) {
        GsStaffGuard.requireInternalStaff();
        IPage<GsVisitorVo> page = baseMapper.selectVoPage(pageQuery.build(), buildQueryWrapper(bo), GsVisitorVo.class);
        return TableDataInfo.build(page);
    }

    @Override
    public List<GsVisitorVo> selectList(GsVisitorBo bo) {
        GsStaffGuard.requireInternalStaff();
        return baseMapper.selectVoList(buildQueryWrapper(bo));
    }

    @Override
    public GsVisitorVo selectById(Long visitorId) {
        GsStaffGuard.requireInternalStaff();
        GsVisitorVo vo = baseMapper.selectVoById(visitorId);
        if (vo == null) {
            throw new ServiceException("访问员不存在");
        }
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approve(Long visitorId) {
        GsStaffGuard.requireInternalStaff();
        GsVisitor visitor = require(visitorId);
        review(visitor, GsVisitorConstants.AUTH_VERIFIED, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reject(Long visitorId, String reason) {
        GsStaffGuard.requireInternalStaff();
        if (StringUtils.isBlank(reason)) {
            throw new ServiceException("驳回原因不能为空");
        }
        GsVisitor visitor = require(visitorId);
        review(visitor, GsVisitorConstants.AUTH_REJECTED, reason.trim());
    }

    @Override
    public GsVisitorStatusResultVo changeStatus(Long visitorId, String status, boolean confirmReturnedTasks) {
        GsStaffGuard.requireInternalStaff();
        if (!GsVisitorConstants.STATUS_NORMAL.equals(status) && !GsVisitorConstants.STATUS_DISABLED.equals(status)) {
            throw new ServiceException("状态只能在正常和停用之间切换");
        }
        boolean disabling = GsVisitorConstants.STATUS_DISABLED.equals(status);
        long returnedTasks = new TransactionTemplate(transactionManager).execute(
            transaction -> prepareStatusChange(visitorId, status, disabling, confirmReturnedTasks));
        if (returnedTasks > 0) {
            return new GsVisitorStatusResultVo(true, returnedTasks, 0, 0, false);
        }
        if (!disabling) {
            return new GsVisitorStatusResultVo(false, 0, 0, 0, false);
        }
        try {
            var pending = deactivatedListener.withdrawAfterDisable(visitorId);
            return new GsVisitorStatusResultVo(false, 0, pending.tasks(), pending.invitations(), false);
        } catch (RuntimeException ex) {
            log.error("访问员 {} 已停用，但收回及核对未完成", visitorId, ex);
            return new GsVisitorStatusResultVo(false, 0, 0, 0, true);
        }
    }

    /** 先确认并提交账户状态，再收回各品牌的任务。 */
    private long prepareStatusChange(Long visitorId, String status, boolean disabling, boolean confirmReturnedTasks) {
        GsVisitor visitor = require(visitorId);
        if (GsVisitorConstants.STATUS_BLACKLISTED.equals(visitor.getStatus())) {
            throw new ServiceException("该访问员已被拉黑，请在黑名单中解除");
        }
        if (disabling && !confirmReturnedTasks) {
            long returnedTasks = deactivatedListener.countReturnedTasks(visitorId);
            if (returnedTasks > 0) {
                return returnedTasks;
            }
        }
        if (status.equals(visitor.getStatus())) {
            return 0;
        }
        int rows = baseMapper.update(null, new LambdaUpdateWrapper<GsVisitor>()
            .eq(GsVisitor::getVisitorId, visitorId)
            .eq(GsVisitor::getStatus, visitor.getStatus())
            .set(GsVisitor::getStatus, status));
        if (rows == 0) {
            throw new ServiceException("账号状态已变化，请刷新后重试");
        }
        if (disabling) {
            GsVisitorSessionUtil.logoutAfterCommit(visitorId);
        }
        return 0;
    }

    /** 审核：状态转移经过状态机，写审核人和审核时间 */
    private void review(GsVisitor visitor, String target, String rejectReason) {
        GsVisitorAuthStateMachine.transit(visitor.getAuthStatus(), target);
        if (!GsVisitorConstants.STATUS_NORMAL.equals(visitor.getStatus())) {
            throw new ServiceException("该访问员已停用或被拉黑，不能审核");
        }
        int rows = baseMapper.update(null, new LambdaUpdateWrapper<GsVisitor>()
            .eq(GsVisitor::getVisitorId, visitor.getVisitorId())
            .eq(GsVisitor::getAuthStatus, visitor.getAuthStatus())
            .eq(GsVisitor::getStatus, GsVisitorConstants.STATUS_NORMAL)
            .set(GsVisitor::getAuthStatus, target)
            .set(GsVisitor::getAuthReviewBy, LoginHelper.getUserId())
            .set(GsVisitor::getAuthReviewTime, DateUtils.getNowDate())
            .set(GsVisitor::getAuthRejectReason, rejectReason));
        if (rows == 0) {
            throw new ServiceException("认证状态已变化，请刷新后重试");
        }
        if (GsVisitorConstants.AUTH_VERIFIED.equals(target)) {
            // 监听方在事务提交后才处理，按租户推进该访问员的待准入任务
            eventPublisher.publishEvent(new GsVisitorVerifiedEvent(visitor.getVisitorId()));
        }
    }

    private GsVisitor require(Long visitorId) {
        GsVisitor visitor = baseMapper.selectById(visitorId);
        if (visitor == null) {
            throw new ServiceException("访问员不存在");
        }
        return visitor;
    }

    private LambdaQueryWrapper<GsVisitor> buildQueryWrapper(GsVisitorBo bo) {
        LambdaQueryWrapper<GsVisitor> lqw = new LambdaQueryWrapper<>();
        lqw.like(StrUtil.isNotBlank(bo.getMobile()), GsVisitor::getMobile, bo.getMobile());
        lqw.like(StrUtil.isNotBlank(bo.getRealName()), GsVisitor::getRealName, bo.getRealName());
        lqw.eq(StrUtil.isNotBlank(bo.getCity()), GsVisitor::getCity, bo.getCity());
        lqw.eq(StrUtil.isNotBlank(bo.getAuthStatus()), GsVisitor::getAuthStatus, bo.getAuthStatus());
        lqw.eq(StrUtil.isNotBlank(bo.getStatus()), GsVisitor::getStatus, bo.getStatus());
        lqw.orderByDesc(GsVisitor::getCreateTime);
        return lqw;
    }
}
