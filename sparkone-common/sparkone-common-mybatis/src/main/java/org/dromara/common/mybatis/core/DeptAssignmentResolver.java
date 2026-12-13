package org.dromara.common.mybatis.core;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Resolves a user's department and its ancestors for department assignments. */
@Component
@RequiredArgsConstructor
public class DeptAssignmentResolver {

    private final JdbcTemplate jdbcTemplate;

    public List<Long> currentAndAncestors(Long deptId, String tenantId) {
        if (deptId == null || tenantId == null) {
            return List.of();
        }
        List<String> rows = jdbcTemplate.query(
            "SELECT ancestors FROM sys_dept WHERE dept_id = ? AND tenant_id = ? AND del_flag = '0'",
            (rs, rowNum) -> rs.getString(1), deptId, tenantId);
        return parse(deptId, rows.isEmpty() ? null : rows.get(0));
    }

    static List<Long> parse(Long deptId, String ancestors) {
        if (deptId == null) {
            return List.of();
        }
        Set<Long> ids = new LinkedHashSet<>();
        ids.add(deptId);
        if (ancestors != null) {
            for (String part : ancestors.split(",")) {
                try {
                    long id = Long.parseLong(part.trim());
                    if (id > 0) {
                        ids.add(id);
                    }
                } catch (NumberFormatException ignored) {
                    // Ignore malformed ancestor entries; the current department still matches.
                }
            }
        }
        return List.copyOf(ids);
    }
}
