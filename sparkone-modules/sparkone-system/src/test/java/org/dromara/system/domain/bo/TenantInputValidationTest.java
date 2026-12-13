package org.dromara.system.domain.bo;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.dromara.common.core.domain.model.PasswordLoginBody;
import org.dromara.common.core.validate.AddGroup;
import org.dromara.common.core.validate.EditGroup;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@Tag("dev")
class TenantInputValidationTest {
    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

    @AfterAll
    static void closeValidator() {
        FACTORY.close();
    }

    @Test
    void packageNameMatchesDatabaseBoundaryOnCreateAndEdit() {
        var bo = new SysTenantPackageBo();
        for (Class<?> group : new Class<?>[]{AddGroup.class, EditGroup.class}) {
            for (int length : new int[]{1, 20}) {
                bo.setPackageName("测".repeat(length));
                assertTrue(FACTORY.getValidator().validateProperty(bo, "packageName", group).isEmpty());
            }
            bo.setPackageName("测".repeat(21));
            var errors = FACTORY.getValidator().validateProperty(bo, "packageName", group);
            assertFalse(errors.isEmpty(), "overlong package names must be rejected before SQL");
            assertTrue(errors.stream().anyMatch(error -> error.getMessage().contains("20")));
        }
    }

    @Test
    void initialPasswordUsesTheSameLengthLimitsAsPasswordLogin() {
        var tenant = new SysTenantBo();
        var login = new PasswordLoginBody();
        for (int length : new int[]{0, 4, 5, 20, 24, 30, 31, 32}) {
            tenant.setPassword("a".repeat(length));
            login.setPassword(tenant.getPassword());
            boolean canCreate = FACTORY.getValidator().validateProperty(tenant, "password", AddGroup.class).isEmpty();
            boolean canLogin = FACTORY.getValidator().validateProperty(login, "password").isEmpty();
            assertEquals(canLogin, canCreate, "creation/login mismatch at length " + length);
        }
    }

    @Test
    void editingTenantMetadataDoesNotRequireAnInitialPassword() {
        assertTrue(FACTORY.getValidator().validateProperty(new SysTenantBo(), "password", EditGroup.class).isEmpty());
    }
}
