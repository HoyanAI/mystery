package org.dromara.system.utils;

import cn.hutool.core.util.StrUtil;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.dromara.system.domain.SysDept;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 部门层级工具。
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DeptHierarchyUtils {

    /**
     * 返回当前部门及其祖级部门，顺序为当前部门到最远祖级部门。
     *
     * @param dept 当前部门
     * @return 部门ID列表
     */
    public static List<Long> currentAndAncestors(SysDept dept) {
        if (dept == null || dept.getDeptId() == null) {
            return List.of();
        }

        Set<Long> deptIds = new LinkedHashSet<>();
        deptIds.add(dept.getDeptId());
        List<String> ancestors = StrUtil.splitTrim(dept.getAncestors(), ',');
        for (int i = ancestors.size() - 1; i >= 0; i--) {
            String value = ancestors.get(i);
            if (!StrUtil.isNumeric(value)) {
                continue;
            }
            Long ancestorId = Long.valueOf(value);
            if (ancestorId != 0L) {
                deptIds.add(ancestorId);
            }
        }
        return new ArrayList<>(deptIds);
    }
}
