package org.dromara.gs.report.service;

import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.gs.common.GsStoreScope;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.customer.domain.GsCustomerProfile;
import org.dromara.gs.customer.mapper.GsCustomerProfileMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 报告接口的访问范围：门店范围（员工不限、客户为授权集合、访问员报错）、客户的录音与附件开关，
 * 以及“任务存在、门店在范围内、已放行”的统一检查。越权与不存在用同一句话，不泄露任务是否存在
 *
 * @author jin
 */
@Component
@RequiredArgsConstructor
public class GsReportAccess {

    public static final String NOT_FOUND = "报告不存在";

    private final GsCustomerProfileMapper profileMapper;
    private final GsTaskMapper taskMapper;

    /**
     * 当前账号的报告范围
     *
     * @param storeIds          可见门店编号；null 表示不限（员工）；空集合表示没有任何授权门店
     * @param audioAllowed      能否查看录音（员工恒为 true）
     * @param attachmentAllowed 能否查看附件（员工恒为 true）
     */
    public record Scope(Set<Long> storeIds, boolean audioAllowed, boolean attachmentAllowed) {

        public boolean staff() {
            return storeIds == null;
        }

        /** 客户没有任何授权门店 */
        public boolean empty() {
            return storeIds != null && storeIds.isEmpty();
        }

        public boolean allows(Long storeId) {
            return storeIds == null || (storeId != null && storeIds.contains(storeId));
        }
    }

    /**
     * 解析当前账号的范围。访问员、未登录直接报错；员工必须已切换到品牌租户
     */
    public Scope scope() {
        Set<Long> ids = GsStoreScope.currentStoreIds();
        GsTenantGuard.requireBrandTenant();
        if (ids == null) {
            return new Scope(null, true, true);
        }
        if (ids.isEmpty()) {
            return new Scope(ids, false, false);
        }
        GsCustomerProfile p = profileMapper.selectById(LoginHelper.getUserId());
        // 没有资料行时用建账号时的默认值：录音关、附件开
        boolean audio = p != null && "1".equals(p.getAudioAllowed());
        boolean attachment = p == null || "1".equals(p.getAttachmentAllowed());
        return new Scope(ids, audio, attachment);
    }

    /**
     * 任务必须存在、门店在范围内、已放行，否则按“报告不存在”处理。客户没有授权门店时不查库
     */
    public GsTask requireReleasedTask(Long taskId, Scope scope) {
        if (taskId == null || scope.empty()) {
            throw new ServiceException(NOT_FOUND);
        }
        GsTask task = taskMapper.selectById(taskId);
        if (task == null || !GsTaskStatus.RELEASED.equals(task.getStatus()) || !scope.allows(task.getStoreId())) {
            throw new ServiceException(NOT_FOUND);
        }
        return task;
    }
}
