package org.dromara.gs.config.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.config.domain.vo.GsAuditStep;
import org.dromara.gs.config.service.impl.GsConfigServiceImpl;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 审核步骤结构校验
 */
@Tag("dev")
@Tag("prod")
class GsAuditStepsValidatorTest {

    private static GsAuditStep step(String key, String passTo, String... returnTo) {
        return new GsAuditStep(key, "步骤" + key, passTo, new ArrayList<>(List.of(returnTo)));
    }

    private static String fail(GsAuditStep... steps) {
        return assertThrows(ServiceException.class, () -> GsAuditStepsValidator.validate(List.of(steps))).getMessage();
    }

    @Test
    void defaultConfigIsValid() {
        assertDoesNotThrow(() -> GsAuditStepsValidator.validate(GsConfigServiceImpl.defaults().getAuditSteps()));
    }

    @Test
    void singleStepIsValid() {
        assertDoesNotThrow(() -> GsAuditStepsValidator.validate(List.of(step("qc", "release", "visitor"))));
    }

    @Test
    void emptyListRejected() {
        assertThrows(ServiceException.class, () -> GsAuditStepsValidator.validate(List.of()));
        assertThrows(ServiceException.class, () -> GsAuditStepsValidator.validate(null));
    }

    @Test
    void duplicateKeyRejected() {
        assertTrue(fail(step("a", "release"), step("a", "release")).contains("重复"));
    }

    @Test
    void blankAndReservedKeyRejected() {
        assertTrue(fail(step(" ", "release")).contains("不能为空"));
        assertTrue(fail(step("release", "release")).contains("保留字"));
        assertTrue(fail(step("visitor", "release")).contains("保留字"));
    }

    @Test
    void blankNameRejected() {
        GsAuditStep s = step("a", "release");
        s.setName(" ");
        assertThrows(ServiceException.class, () -> GsAuditStepsValidator.validate(List.of(s)));
    }

    @Test
    void passToMustExistOrRelease() {
        assertTrue(fail(step("a", "nowhere")).contains("不存在"));
        assertTrue(fail(step("a", "a")).contains("自己"));
    }

    @Test
    void returnToRules() {
        assertTrue(fail(step("a", "release", "ghost")).contains("不存在"));
        assertTrue(fail(step("a", "release", "a")).contains("自己"));
        assertTrue(fail(step("a", "b", "visitor", "visitor"), step("b", "release")).contains("重复"));
        assertTrue(fail(step("a", "release", "release")).contains("不存在"));
        assertDoesNotThrow(() -> GsAuditStepsValidator.validate(List.of(step("a", "b", "visitor"), step("b", "release", "visitor", "a"))));
    }

    @Test
    void passCycleRejected() {
        assertTrue(fail(step("a", "b"), step("b", "a")).contains("成环"));
        assertTrue(fail(step("a", "release"), step("b", "c"), step("c", "b")).contains("成环"));
    }
}
