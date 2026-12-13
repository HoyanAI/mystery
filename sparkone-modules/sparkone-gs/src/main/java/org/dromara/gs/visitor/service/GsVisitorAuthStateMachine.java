package org.dromara.gs.visitor.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.visitor.GsVisitorConstants;

import java.util.Map;
import java.util.Set;

/**
 * 访问员认证状态机。所有修改 auth_status 的地方都必须先经过 {@link #transit}。
 * <pre>
 * registered -> pending   访问员提交
 * rejected   -> pending   重新提交
 * pending    -> verified  审核通过
 * pending    -> rejected  审核驳回
 * </pre>
 *
 * @author jin
 */
public final class GsVisitorAuthStateMachine {

    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
        GsVisitorConstants.AUTH_REGISTERED, Set.of(GsVisitorConstants.AUTH_PENDING),
        GsVisitorConstants.AUTH_REJECTED, Set.of(GsVisitorConstants.AUTH_PENDING),
        GsVisitorConstants.AUTH_PENDING, Set.of(GsVisitorConstants.AUTH_VERIFIED, GsVisitorConstants.AUTH_REJECTED),
        GsVisitorConstants.AUTH_VERIFIED, Set.of()
    );

    private GsVisitorAuthStateMachine() {
    }

    /**
     * 校验转移是否允许，允许时返回目标状态，否则抛出业务异常
     */
    public static String transit(String current, String target) {
        if (!canTransit(current, target)) {
            throw new ServiceException("当前认证状态不允许该操作");
        }
        return target;
    }

    /**
     * 转移是否允许
     */
    public static boolean canTransit(String current, String target) {
        Set<String> allowed = current == null ? null : TRANSITIONS.get(current);
        return allowed != null && allowed.contains(target);
    }
}
