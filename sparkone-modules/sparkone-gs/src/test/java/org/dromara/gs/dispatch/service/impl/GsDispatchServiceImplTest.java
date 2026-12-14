package org.dromara.gs.dispatch.service.impl;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("dev")
@Tag("prod")
class GsDispatchServiceImplTest {

    @Test
    void escapeLikeEscapesWildcardsAndBackslash() {
        assertEquals("a\\%b\\_c\\\\d", GsDispatchServiceImpl.escapeLike("a%b_c\\d"));
        assertEquals("张三", GsDispatchServiceImpl.escapeLike("张三"));
    }
}
