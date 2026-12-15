package org.dromara.system.util;

import cn.dev33.satoken.stp.StpUtil;
import org.dromara.common.core.enums.UserType;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 后台用户的登录会话。员工和客户均使用 sys_user:userId 作为登录标识。
 *
 * @author jin
 */
public final class SysUserSessionUtil {

    private SysUserSessionUtil() {
    }

    /**
     * 注销指定后台用户在所有设备上的会话。有事务时在提交后执行，避免回滚时误注销。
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
