package org.dromara.gs.customer.util;

import cn.dev33.satoken.stp.StpUtil;
import org.dromara.common.core.enums.UserType;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 客户账号令牌失效。客户是后台用户，登录标识格式为 sys_user:userId（见 LoginUser.getLoginId）
 *
 * @author jin
 */
public final class GsCustomerSessionUtil {

    private GsCustomerSessionUtil() {
    }

    /**
     * 让客户账号的所有令牌失效。有事务时在提交之后执行，没有事务时立即执行
     */
    public static void logoutAfterCommit(Long userId) {
        Runnable action = () -> StpUtil.logout(UserType.SYS_USER.getUserType() + ":" + userId);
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
