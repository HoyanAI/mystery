package org.dromara.gs.visitor.util;

import cn.dev33.satoken.stp.StpUtil;
import org.dromara.common.core.enums.UserType;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 访问员令牌失效。登录标识格式为 userType:userId（见 LoginUser.getLoginId）
 *
 * @author jin
 */
public final class GsVisitorSessionUtil {

    private GsVisitorSessionUtil() {
    }

    /**
     * 让访问员的所有令牌失效。有事务时在提交之后执行，没有事务时立即执行
     */
    public static void logoutAfterCommit(Long visitorId) {
        Runnable action = () -> StpUtil.logout(UserType.VISITOR.getUserType() + ":" + visitorId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
