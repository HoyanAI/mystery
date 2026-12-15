package org.dromara.gs.store;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.dromara.gs.store.controller.GsStoreController;
import org.dromara.gs.store.domain.bo.GsStoreBo;
import org.dromara.gs.store.domain.bo.GsStoreStatusBo;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.validation.annotation.Validated;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 校验控制器实际使用的分组，防止服务层的空白状态处理被入参校验拦截。 */
@Tag("dev")
@Tag("prod")
class GsStoreValidationTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = FACTORY.getValidator();

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    private static boolean valid(String action, String status, String city) throws NoSuchMethodException {
        GsStoreBo bo = new GsStoreBo();
        bo.setStoreCode("GS001");
        bo.setStoreName("测试店");
        bo.setCity(city);
        bo.setStatus(status);
        Class<?>[] groups = GsStoreController.class.getMethod(action, GsStoreBo.class)
            .getParameters()[0].getAnnotation(Validated.class).value();
        return VALIDATOR.validate(bo, groups).isEmpty();
    }

    @Test
    void editAcceptsBlankStatus() throws NoSuchMethodException {
        assertTrue(valid("edit", "", "杭州"));
        assertTrue(valid("edit", "  ", "杭州"));
    }

    @Test
    void addAndStatusChangeStillRejectBlanks() throws NoSuchMethodException {
        GsStoreStatusBo change = new GsStoreStatusBo();
        for (String blank : new String[]{"", "  "}) {
            assertFalse(valid("add", blank, "杭州"));
            change.setStatus(blank);
            assertFalse(VALIDATOR.validate(change).isEmpty());
        }
    }

    @Test
    void bothActionsKeepCommonConstraints() throws NoSuchMethodException {
        for (String action : new String[]{"add", "edit"}) {
            assertTrue(valid(action, null, "杭州"));
            assertTrue(valid(action, "0", "杭州"));
            assertTrue(valid(action, "1", "杭州"));
            assertFalse(valid(action, "2", "杭州"));
            assertFalse(valid(action, " 0 ", "杭州"));
            assertFalse(valid(action, "0", " "));
        }
    }
}
