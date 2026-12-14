package org.dromara.gs.config.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.config.domain.vo.GsAuditStep;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 审核步骤结构校验：至少一步；key 非空、唯一、不能是保留字；名称非空；
 * passTo 是 release 或其他已存在步骤；returnTo 是 visitor 或其他已存在步骤，不指向自己、不重复；
 * 沿 passTo 从任一步出发都必须到达 release（不成环）。
 *
 * @author jin
 */
public final class GsAuditStepsValidator {

    public static final String RELEASE = "release";
    public static final String VISITOR = "visitor";
    public static final int MAX_STEPS = 10;
    private static final Pattern KEY = Pattern.compile("^[A-Za-z0-9_-]{1,32}$");

    private GsAuditStepsValidator() {
    }

    /**
     * 校验，不合法时抛业务异常
     */
    public static void validate(List<GsAuditStep> steps) {
        if (steps == null || steps.isEmpty()) {
            throw new ServiceException("审核步骤至少需要一步");
        }
        if (steps.size() > MAX_STEPS) {
            throw new ServiceException("审核步骤最多 " + MAX_STEPS + " 步");
        }
        Set<String> keys = new HashSet<>();
        for (GsAuditStep s : steps) {
            if (s == null || s.getKey() == null || s.getKey().isBlank()) {
                throw new ServiceException("步骤标识不能为空");
            }
            if (!KEY.matcher(s.getKey()).matches()) {
                throw new ServiceException("步骤标识只能含字母、数字、下划线、短横线，最长 32 位：" + s.getKey());
            }
            if (RELEASE.equals(s.getKey()) || VISITOR.equals(s.getKey())) {
                throw new ServiceException("步骤标识不能使用保留字：" + s.getKey());
            }
            if (!keys.add(s.getKey())) {
                throw new ServiceException("步骤标识重复：" + s.getKey());
            }
            if (s.getName() == null || s.getName().isBlank() || s.getName().trim().length() > 50) {
                throw new ServiceException("步骤名称不能为空且不超过 50 个字符：" + s.getKey());
            }
        }
        Map<String, String> next = new HashMap<>();
        for (GsAuditStep s : steps) {
            String passTo = s.getPassTo();
            if (passTo == null || passTo.isBlank()) {
                throw new ServiceException("步骤 " + s.getKey() + " 未设置通过去向");
            }
            if (s.getKey().equals(passTo)) {
                throw new ServiceException("步骤 " + s.getKey() + " 的通过去向不能是自己");
            }
            if (!RELEASE.equals(passTo) && !keys.contains(passTo)) {
                throw new ServiceException("步骤 " + s.getKey() + " 的通过去向不存在：" + passTo);
            }
            next.put(s.getKey(), passTo);
            Set<String> seen = new HashSet<>();
            for (String r : s.getReturnTo() == null ? List.<String>of() : s.getReturnTo()) {
                if (r == null || !(VISITOR.equals(r) || keys.contains(r))) {
                    throw new ServiceException("步骤 " + s.getKey() + " 的退回去向不存在：" + r);
                }
                if (r.equals(s.getKey())) {
                    throw new ServiceException("步骤 " + s.getKey() + " 的退回去向不能是自己");
                }
                if (!seen.add(r)) {
                    throw new ServiceException("步骤 " + s.getKey() + " 的退回去向重复：" + r);
                }
            }
        }
        for (String start : keys) {
            String cur = start;
            int hops = 0;
            while (!RELEASE.equals(cur)) {
                cur = next.get(cur);
                if (++hops > steps.size()) {
                    throw new ServiceException("审核步骤的通过路径成环，请检查步骤：" + start);
                }
            }
        }
    }
}
