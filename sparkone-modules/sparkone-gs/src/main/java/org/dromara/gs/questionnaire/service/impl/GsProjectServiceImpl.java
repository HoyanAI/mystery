package org.dromara.gs.questionnaire.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.MapstructUtils;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.questionnaire.domain.GsProject;
import org.dromara.gs.questionnaire.domain.GsQuestionnaire;
import org.dromara.gs.questionnaire.domain.bo.GsProjectBo;
import org.dromara.gs.questionnaire.domain.vo.GsProjectVo;
import org.dromara.gs.questionnaire.mapper.GsProjectMapper;
import org.dromara.gs.questionnaire.mapper.GsQuestionnaireMapper;
import org.dromara.gs.questionnaire.service.IGsProjectService;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * 项目服务。gs_project 是租户级表，这里不写 tenant_id 条件
 *
 * @author jin
 */
@RequiredArgsConstructor
@Service
public class GsProjectServiceImpl implements IGsProjectService {

    private final GsProjectMapper baseMapper;
    private final GsQuestionnaireMapper questionnaireMapper;
    private final GsRoundMapper roundMapper;

    @Override
    public TableDataInfo<GsProjectVo> selectPage(GsProjectBo bo, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        LambdaQueryWrapper<GsProject> lqw = new LambdaQueryWrapper<GsProject>()
            .like(StrUtil.isNotBlank(bo.getProjectName()), GsProject::getProjectName, bo.getProjectName())
            .eq(StrUtil.isNotBlank(bo.getStatus()), GsProject::getStatus, bo.getStatus())
            .orderByDesc(GsProject::getProjectId);
        Page<GsProjectVo> page = baseMapper.selectVoPage(pageQuery.build(), lqw);
        return TableDataInfo.build(page);
    }

    @Override
    public GsProjectVo selectById(Long projectId) {
        GsTenantGuard.requireBrandTenant();
        GsProjectVo vo = baseMapper.selectVoById(projectId);
        if (vo == null) {
            throw new ServiceException("项目不存在");
        }
        return vo;
    }

    @Override
    public void insert(GsProjectBo bo) {
        GsTenantGuard.requireBrandTenant();
        GsProject project = MapstructUtils.convert(bo, GsProject.class);
        project.setProjectId(null);
        project.setProjectName(bo.getProjectName().trim());
        project.setStatus("0");
        baseMapper.insert(project);
    }

    @Override
    public void update(GsProjectBo bo) {
        GsTenantGuard.requireBrandTenant();
        if (bo.getProjectId() == null || baseMapper.selectById(bo.getProjectId()) == null) {
            throw new ServiceException("项目不存在");
        }
        baseMapper.update(null, new LambdaUpdateWrapper<GsProject>()
            .eq(GsProject::getProjectId, bo.getProjectId())
            .set(GsProject::getProjectName, bo.getProjectName().trim())
            .set(GsProject::getContractInfo, bo.getContractInfo())
            .set(GsProject::getRemark, bo.getRemark()));
    }

    @Override
    public void updateStatus(Long projectId, String status) {
        GsTenantGuard.requireBrandTenant();
        if (!"0".equals(status) && !"1".equals(status)) {
            throw new ServiceException("状态取值不正确");
        }
        if (baseMapper.update(null, new LambdaUpdateWrapper<GsProject>()
            .eq(GsProject::getProjectId, projectId).set(GsProject::getStatus, status)) == 0) {
            throw new ServiceException("项目不存在");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteByIds(Collection<Long> projectIds) {
        GsTenantGuard.requireBrandTenant();
        if (CollUtil.isEmpty(projectIds)) {
            throw new ServiceException("请选择要删除的项目");
        }
        Set<Long> ids = new HashSet<>(projectIds);
        if (baseMapper.selectCount(new LambdaQueryWrapper<GsProject>().in(GsProject::getProjectId, ids)) != ids.size()) {
            throw new ServiceException("项目不存在");
        }
        if (questionnaireMapper.selectCount(new LambdaQueryWrapper<GsQuestionnaire>().in(GsQuestionnaire::getProjectId, ids)) > 0) {
            throw new ServiceException("项目下还有问卷，不能删除");
        }
        if (roundMapper.selectCount(new LambdaQueryWrapper<GsRound>().in(GsRound::getProjectId, ids)) > 0) {
            throw new ServiceException("项目下已有轮次，不能删除");
        }
        baseMapper.deleteByIds(ids);
    }
}
