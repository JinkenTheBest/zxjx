package cn.iocoder.yudao.module.project.controller.admin.ai;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.service.ai.credential.ProjectAiQwenCredentialService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.invocation.Invocation;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockingDetails;

class ProjectAiQwenCredentialControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAiQwenCredentialController controller;
    @Mock
    private ProjectAiQwenCredentialService credentialService;

    @Test
    void getUsesExactRootPathAndSharedQueryPermission() throws Exception {
        Method method = declaredMethod("getCredential");
        GetMapping mapping = method.getAnnotation(GetMapping.class);
        assertNotNull(mapping);
        assertEquals(0, mapping.value().length);
        assertNull(method.getAnnotation(PreAuthorize.class));
    }

    @Test
    void rotateUsesPutPayloadWithoutTenantIdAndDelegatesExactVersion() throws Exception {
        Class<?> reqType = requiredClass("cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiQwenCredentialRotateReqVO");
        Method method = declaredMethod("rotateCredential");
        PutMapping mapping = method.getAnnotation(PutMapping.class);
        assertNotNull(mapping);
        assertEquals("/rotate", mapping.value()[0]);
        assertEquals("@ss.hasPermission('project:ai-credential:update')",
                method.getAnnotation(PreAuthorize.class).value());
        assertFalse(Arrays.stream(reqType.getDeclaredFields()).map(Field::getName).anyMatch("tenantId"::equals));
        Object request = newRequest(reqType, "candidate-key", 3L);
        method.invoke(controller, request);
        assertInvocation("rotateCredential", "candidate-key", 3L);
    }

    @Test
    void statusUsesPutStatusPayloadWithoutApiKeyAndDelegatesExactVersion() throws Exception {
        Class<?> reqType = requiredClass("cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiQwenCredentialStatusReqVO");
        Method method = declaredMethod("updateStatus");
        PutMapping mapping = method.getAnnotation(PutMapping.class);
        assertNotNull(mapping);
        assertEquals("/status", mapping.value()[0]);
        assertEquals("@ss.hasPermission('project:ai-credential:update')",
                method.getAnnotation(PreAuthorize.class).value());
        assertFalse(Arrays.stream(reqType.getDeclaredFields()).map(Field::getName).anyMatch("apiKey"::equals));
        Object request = newRequest(reqType, 1, 3L);
        method.invoke(controller, request);
        assertInvocation("updateStatus", 1, 3L);
    }

    private Method declaredMethod(String name) {
        return Arrays.stream(ProjectAiQwenCredentialController.class.getDeclaredMethods())
                .filter(method -> method.getName().equals(name)).findFirst()
                .orElseThrow(() -> new AssertionError("Missing controller method: " + name));
    }

    private Class<?> requiredClass(String name) throws Exception {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException ex) {
            throw new AssertionError("Missing request VO: " + name, ex);
        }
    }

    private Object newRequest(Class<?> type, Object firstValue, Long version) throws Exception {
        Constructor<?> constructor = type.getDeclaredConstructor();
        constructor.setAccessible(true);
        Object request = constructor.newInstance();
        Field first = type.getDeclaredFields()[0];
        first.setAccessible(true);
        first.set(request, firstValue);
        Field expectedVersion = type.getDeclaredField("expectedVersion");
        expectedVersion.setAccessible(true);
        expectedVersion.set(request, version);
        return request;
    }

    private void assertInvocation(String methodName, Object... expectedArguments) {
        assertTrue(mockingDetails(credentialService).getInvocations().stream()
                .anyMatch(invocation -> matches(invocation, methodName, expectedArguments)));
    }

    private boolean matches(Invocation invocation, String methodName, Object... expectedArguments) {
        if (!invocation.getMethod().getName().equals(methodName)
                || invocation.getArguments().length != expectedArguments.length) {
            return false;
        }
        for (int i = 0; i < expectedArguments.length; i++) {
            Object actual = invocation.getArguments()[i];
            if (!expectedArguments[i].equals(actual)) {
                return false;
            }
        }
        return true;
    }

}
