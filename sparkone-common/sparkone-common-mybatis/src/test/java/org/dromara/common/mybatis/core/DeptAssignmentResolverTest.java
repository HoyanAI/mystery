package org.dromara.common.mybatis.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DeptAssignmentResolverTest {

    @Test
    void includesCurrentAndAncestorDepartmentsWithoutZeroOrDuplicates() {
        assertEquals(List.of(20L, 1L, 2L),
            DeptAssignmentResolver.parse(20L, "0,1,2,20,invalid"));
    }

    @Test
    void handlesMissingDepartmentOrAncestors() {
        assertEquals(List.of(20L), DeptAssignmentResolver.parse(20L, null));
        assertEquals(List.of(), DeptAssignmentResolver.parse(null, "0,1"));
    }
}
