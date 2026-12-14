package org.dromara.gs.task.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.gs.round.domain.GsRoundStore;
import org.dromara.gs.round.mapper.GsRoundStoreMapper;
import org.dromara.gs.store.service.GsStoreUsageChecker;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.Collection;

/**
 * 门店使用情况检查的正式实现：门店出现在任何轮次名单或任务里即为已使用。
 * 标 @Primary，即使默认实现仍被注册，GsStoreServiceImpl 也一定取到这个。
 * 查询在当前租户上下文里执行，租户条件由框架自动加。
 *
 * @author jin
 */
@Primary
@Component
@RequiredArgsConstructor
public class GsStoreUsageCheckerImpl implements GsStoreUsageChecker {

    private final GsRoundStoreMapper roundStoreMapper;
    private final GsTaskMapper taskMapper;

    @Override
    public boolean isUsed(Collection<Long> storeIds) {
        if (storeIds == null || storeIds.isEmpty()) {
            return false;
        }
        return roundStoreMapper.exists(new LambdaQueryWrapper<GsRoundStore>().in(GsRoundStore::getStoreId, storeIds))
            || taskMapper.exists(new LambdaQueryWrapper<GsTask>().in(GsTask::getStoreId, storeIds));
    }
}
