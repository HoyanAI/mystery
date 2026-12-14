package org.dromara.gs.config.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.config.domain.GsTenantConfig;
import org.dromara.gs.config.domain.bo.GsConfigBo;
import org.dromara.gs.config.domain.vo.GsAuditStep;
import org.dromara.gs.config.domain.vo.GsConfigVo;
import org.dromara.gs.config.mapper.GsTenantConfigMapper;
import org.dromara.gs.config.service.GsAuditStepsValidator;
import org.dromara.gs.config.service.IGsConfigService;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 租户配置服务。gs_tenant_config 是租户级表，这里不写 tenant_id 条件
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsConfigServiceImpl implements IGsConfigService {

    private final GsTenantConfigMapper baseMapper;
    private final GsAuditLogService auditLogService;

    @Override
    public GsConfigVo get() {
        GsTenantGuard.requireBrandTenant();
        GsTenantConfig config = baseMapper.selectOne(new LambdaQueryWrapper<>(), false);
        return config == null ? defaults() : toVo(config);
    }

    /**
     * 默认配置：两步审核（CK 评分、QC 终审）
     */
    public static GsConfigVo defaults() {
        GsConfigVo vo = new GsConfigVo();
        List<GsAuditStep> steps = new ArrayList<>();
        steps.add(new GsAuditStep("ck", "CK 评分", "qc", new ArrayList<>(List.of("visitor"))));
        steps.add(new GsAuditStep("qc", "QC 终审", "release", new ArrayList<>(List.of("visitor", "ck"))));
        vo.setAuditSteps(steps);
        vo.setReminderHoursEnabled(true);
        vo.setReminderHours(72);
        vo.setReminderDaysEnabled(true);
        vo.setReminderDays(7);
        vo.setQcSampleRate(20);
        vo.setPriceApprovalRatio(new BigDecimal("30"));
        vo.setRepeatLimitMonths(6);
        vo.setAppealWindowDays(7);
        vo.setInvitationExpireHours(48);
        vo.setPassLine(new BigDecimal("80"));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void save(GsConfigBo bo) {
        GsTenantGuard.requireBrandTenant();
        GsAuditStepsValidator.validate(bo.getAuditSteps());
        GsConfigVo before = get();
        GsTenantConfig exist = baseMapper.selectOne(new LambdaQueryWrapper<>(), false);
        if (exist == null) {
            try {
                baseMapper.insert(fill(new GsTenantConfig(), bo));
            } catch (DuplicateKeyException e) {
                throw new ServiceException("配置刚被其他人保存，请刷新后重试");
            }
        } else {
            GsTenantConfig c = fill(new GsTenantConfig(), bo);
            baseMapper.update(null, new LambdaUpdateWrapper<GsTenantConfig>()
                .eq(GsTenantConfig::getConfigId, exist.getConfigId())
                .set(GsTenantConfig::getAuditSteps, c.getAuditSteps())
                .set(GsTenantConfig::getReminderHoursEnabled, c.getReminderHoursEnabled())
                .set(GsTenantConfig::getReminderHours, c.getReminderHours())
                .set(GsTenantConfig::getReminderDaysEnabled, c.getReminderDaysEnabled())
                .set(GsTenantConfig::getReminderDays, c.getReminderDays())
                .set(GsTenantConfig::getQcSampleRate, c.getQcSampleRate())
                .set(GsTenantConfig::getPriceApprovalRatio, c.getPriceApprovalRatio())
                .set(GsTenantConfig::getRepeatLimitMonths, c.getRepeatLimitMonths())
                .set(GsTenantConfig::getAppealWindowDays, c.getAppealWindowDays())
                .set(c.getInvitationExpireHours() != null, GsTenantConfig::getInvitationExpireHours, c.getInvitationExpireHours())
                .set(c.getPassLine() != null, GsTenantConfig::getPassLine, c.getPassLine()));
        }
        auditLogService.record(GsAuditLogService.BIZ_CONFIG, 0L, "save", before, get(), null);
    }

    private static GsTenantConfig fill(GsTenantConfig c, GsConfigBo bo) {
        c.setAuditSteps(QuestionnaireJson.write(bo.getAuditSteps()));
        c.setReminderHoursEnabled(bo.getReminderHoursEnabled());
        c.setReminderHours(bo.getReminderHours());
        c.setReminderDaysEnabled(bo.getReminderDaysEnabled());
        c.setReminderDays(bo.getReminderDays());
        c.setQcSampleRate(bo.getQcSampleRate());
        c.setPriceApprovalRatio(bo.getPriceApprovalRatio());
        c.setRepeatLimitMonths(bo.getRepeatLimitMonths());
        c.setAppealWindowDays(bo.getAppealWindowDays());
        c.setInvitationExpireHours(bo.getInvitationExpireHours());
        c.setPassLine(bo.getPassLine());
        return c;
    }

    private static GsConfigVo toVo(GsTenantConfig c) {
        GsConfigVo vo = new GsConfigVo();
        vo.setAuditSteps(QuestionnaireJson.MAPPER.readValue(c.getAuditSteps(), new TypeReference<List<GsAuditStep>>() {
        }));
        vo.setReminderHoursEnabled(c.getReminderHoursEnabled());
        vo.setReminderHours(c.getReminderHours());
        vo.setReminderDaysEnabled(c.getReminderDaysEnabled());
        vo.setReminderDays(c.getReminderDays());
        vo.setQcSampleRate(c.getQcSampleRate());
        vo.setPriceApprovalRatio(c.getPriceApprovalRatio());
        vo.setRepeatLimitMonths(c.getRepeatLimitMonths());
        vo.setAppealWindowDays(c.getAppealWindowDays());
        if (c.getInvitationExpireHours() != null) {
            vo.setInvitationExpireHours(c.getInvitationExpireHours());
        }
        if (c.getPassLine() != null) {
            vo.setPassLine(c.getPassLine());
        }
        return vo;
    }
}
