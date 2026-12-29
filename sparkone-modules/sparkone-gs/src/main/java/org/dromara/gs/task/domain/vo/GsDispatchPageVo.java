package org.dromara.gs.task.domain.vo;

import lombok.Getter;
import org.dromara.common.mybatis.core.page.TableDataInfo;

import java.util.Map;

@Getter
public class GsDispatchPageVo extends TableDataInfo<GsTaskVo> {

    private final Map<String, Long> stageCounts;

    public GsDispatchPageVo(TableDataInfo<GsTaskVo> page, Map<String, Long> stageCounts) {
        super(page.getRows(), page.getTotal());
        this.stageCounts = stageCounts;
    }
}
