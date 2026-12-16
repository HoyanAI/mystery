package org.dromara.gs.round.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.questionnaire.domain.GsProject;
import org.dromara.gs.questionnaire.mapper.GsProjectMapper;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.domain.vo.GsRoundOptionVo;
import org.dromara.gs.round.domain.vo.GsRoundProjectOptionVo;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.springframework.stereotype.Service;

import java.util.List;

/** 各岗位使用的品牌内轮次及项目选项。 */
@Service
@RequiredArgsConstructor
public class GsRoundOptionsService {

    private final GsRoundMapper roundMapper;
    private final GsProjectMapper projectMapper;

    /** 派店只使用执行中的轮次。 */
    public TableDataInfo<GsRoundOptionVo> dispatchRounds(String keyword, PageQuery pageQuery) {
        return rounds(keyword, List.of(GsRoundStatus.RUNNING), pageQuery);
    }

    /** 审核工作台与 QC 共用执行中和收尾轮次。 */
    public TableDataInfo<GsRoundOptionVo> reviewRounds(String keyword, PageQuery pageQuery) {
        return rounds(keyword, List.of(GsRoundStatus.RUNNING, GsRoundStatus.CLOSING), pageQuery);
    }

    private TableDataInfo<GsRoundOptionVo> rounds(String keyword, List<String> statuses, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        var page = roundMapper.selectPage(pageQuery.build(), new LambdaQueryWrapper<GsRound>()
            .select(GsRound::getRoundId, GsRound::getRoundName)
            .in(GsRound::getStatus, statuses)
            .like(StrUtil.isNotBlank(keyword), GsRound::getRoundName, keyword)
            .orderByDesc(GsRound::getRoundId));
        return TableDataInfo.build(page.convert(r -> new GsRoundOptionVo(r.getRoundId(), r.getRoundName())));
    }

    /** 列表仅查有关联轮次的项目；新增和编辑可选尚无轮次的项目。 */
    public TableDataInfo<GsRoundProjectOptionVo> projects(String keyword, boolean hasRounds, PageQuery pageQuery) {
        GsTenantGuard.requireBrandTenant();
        var page = projectMapper.selectPage(pageQuery.build(), new LambdaQueryWrapper<GsProject>()
            .select(GsProject::getProjectId, GsProject::getProjectName)
            .exists(hasRounds, "select 1 from gs_round r where r.project_id = gs_project.project_id")
            .eq(!hasRounds, GsProject::getStatus, "0")
            .like(StrUtil.isNotBlank(keyword), GsProject::getProjectName, keyword)
            .orderByDesc(GsProject::getProjectId));
        return TableDataInfo.build(page.convert(p -> new GsRoundProjectOptionVo(p.getProjectId(), p.getProjectName())));
    }
}
