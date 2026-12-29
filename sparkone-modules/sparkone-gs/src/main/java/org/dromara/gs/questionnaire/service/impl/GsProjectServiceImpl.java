package org.dromara.gs.questionnaire.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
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
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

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
    private final GsTaskMapper taskMapper;

    @Override
    public TableDataInfo<GsProjectVo> selectPage(GsProjectBo bo, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        LambdaQueryWrapper<GsProject> lqw = new LambdaQueryWrapper<GsProject>()
            .like(StrUtil.isNotBlank(bo.getProjectName()), GsProject::getProjectName, bo.getProjectName())
            .eq(StrUtil.isNotBlank(bo.getStatus()), GsProject::getStatus, bo.getStatus())
            .orderByDesc(GsProject::getProjectId);
        Page<GsProjectVo> page = baseMapper.selectVoPage(pageQuery.build(), lqw);
        if (bo.isIncludeProgress()) {
            fillProgress(page.getRecords());
        }
        return TableDataInfo.build(page);
    }

    /** 仅统计本页项目，并遵循原轮次、任务列表的权限。 */
    private void fillProgress(List<GsProjectVo> projects) {
        if (projects.isEmpty()) {
            return;
        }
        Map<Long, GsProjectVo> byId = projects.stream()
            .collect(Collectors.toMap(GsProjectVo::getProjectId, Function.identity()));
        if (StpUtil.hasPermission("gs:round:list")) {
            projects.forEach(project -> project.setRunningRoundCount(0L));
            for (Map<String, Object> row : roundMapper.selectMaps(new QueryWrapper<GsRound>()
                .select("project_id", "count(*) as cnt")
                .in("project_id", byId.keySet())
                .eq("status", GsRoundStatus.RUNNING)
                .groupBy("project_id"))) {
                GsProjectVo project = byId.get(((Number) row.get("project_id")).longValue());
                project.setRunningRoundCount(((Number) row.get("cnt")).longValue());
            }
        }
        if (StpUtil.hasPermission("gs:task:list")) {
            projects.forEach(project -> {
                project.setTaskCount(0L);
                project.setReleasedTaskCount(0L);
            });
            // 与项目工作台状态统计一致，汇总所有任务状态，包含已取消。
            for (Map<String, Object> row : taskMapper.selectMaps(new QueryWrapper<GsTask>()
                .select("project_id", "status", "count(*) as cnt")
                .in("project_id", byId.keySet())
                .groupBy("project_id", "status"))) {
                GsProjectVo project = byId.get(((Number) row.get("project_id")).longValue());
                long count = ((Number) row.get("cnt")).longValue();
                project.setTaskCount(project.getTaskCount() + count);
                if (GsTaskStatus.RELEASED.equals(row.get("status"))) {
                    project.setReleasedTaskCount(count);
                }
            }
        }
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
