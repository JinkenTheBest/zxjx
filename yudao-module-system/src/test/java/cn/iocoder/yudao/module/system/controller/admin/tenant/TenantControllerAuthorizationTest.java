package cn.iocoder.yudao.module.system.controller.admin.tenant;

import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import javax.annotation.security.PermitAll;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

public class TenantControllerAuthorizationTest {

    @Test
    public void managementEndpointsRequirePlatformSuperAdminRole() {
        List<String> methodNames = Arrays.asList(
                "createTenant", "updateTenant", "deleteTenant", "deleteTenantList",
                "getTenant", "getTenantPage", "exportTenantExcel");

        for (String methodName : methodNames) {
            Method method = findMethod(methodName);
            assertNotNull(method, methodName);
            PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);
            assertNotNull(preAuthorize, methodName);
            assertEquals("@ss.hasRole('super_admin')", preAuthorize.value(), methodName);
        }
    }

    @Test
    public void discoveryEndpointsRemainPublicAndTenantIgnored() {
        List<String> methodNames = Arrays.asList(
                "getTenantIdByName", "getTenantSimpleList", "getTenantByWebsite");

        for (String methodName : methodNames) {
            Method method = findMethod(methodName);
            assertNotNull(method, methodName);
            assertNotNull(method.getAnnotation(PermitAll.class), methodName);
            assertNotNull(method.getAnnotation(TenantIgnore.class), methodName);
            assertNull(method.getAnnotation(PreAuthorize.class), methodName);
        }
    }

    private Method findMethod(String methodName) {
        return Arrays.stream(TenantController.class.getDeclaredMethods())
                .filter(method -> method.getName().equals(methodName))
                .findFirst().orElse(null);
    }
}
