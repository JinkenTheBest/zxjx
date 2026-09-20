package cn.iocoder.yudao.module.project.controller.admin.ai;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.apilog.core.filter.ApiAccessLogFilter;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import org.junit.jupiter.api.Test;

import javax.servlet.http.HttpServletRequest;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectAiQwenCredentialApiAccessLogTest extends BaseMockitoUnitTest {

    @Test
    void rotateAnnotationSanitizesApiKeyAndEnablesSafeResponseAudit() throws Exception {
        Class<?> rotateReq = requiredClass(
                "cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiQwenCredentialRotateReqVO");
        Method rotate = ProjectAiQwenCredentialController.class.getDeclaredMethod("rotateCredential",
                rotateReq);
        ApiAccessLog annotation = rotate.getAnnotation(ApiAccessLog.class);
        assertTrue(annotation.responseEnable());
        assertFalse(annotation.requestEnable());
        assertTrue(java.util.Arrays.asList(annotation.sanitizeKeys()).contains("apiKey"));

        Class<?> statusReq = requiredClass(
                "cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiQwenCredentialStatusReqVO");
        Method status = ProjectAiQwenCredentialController.class.getDeclaredMethod("updateStatus",
                statusReq);
        assertTrue(status.getAnnotation(ApiAccessLog.class).responseEnable());
    }

    @Test
    void accessLogFilterRemovesApiKeyFromRequestPayloadBeforePersistence() throws Exception {
        Method sanitize = ApiAccessLogFilter.class.getDeclaredMethod("sanitizeJson", String.class, String[].class);
        sanitize.setAccessible(true);
        String sanitized = (String) sanitize.invoke(null,
                "{\"apiKey\":\"candidate-key\",\"expectedVersion\":3}",
                new String[]{"apiKey"});

        assertFalse(sanitized.contains("candidate-key"));
        assertFalse(sanitized.contains("apiKey"));
        assertTrue(sanitized.contains("expectedVersion"));
    }

    @Test
    void malformedRotateRequestDoesNotEnterPersistedRequestParams() throws Exception {
        Method rotate = ProjectAiQwenCredentialController.class.getDeclaredMethod("rotateCredential",
                requiredClass("cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiQwenCredentialRotateReqVO"));
        Object handler = new org.springframework.web.method.HandlerMethod(new ProjectAiQwenCredentialController(), rotate);
        HttpServletRequest request = (HttpServletRequest) Proxy.newProxyInstance(
                HttpServletRequest.class.getClassLoader(), new Class<?>[]{HttpServletRequest.class},
                (proxy, method, args) -> {
                    if ("getAttribute".equals(method.getName()) && args != null && args.length == 1) {
                        if ("HANDLER_METHOD".equals(args[0])) {
                            return handler;
                        }
                        if ("login_user_type".equals(args[0])) {
                            return 1;
                        }
                    }
                    if (method.getReturnType() == boolean.class) {
                        return false;
                    }
                    if (method.getReturnType() == int.class) {
                        return 0;
                    }
                    if (method.getReturnType() == long.class) {
                        return 0L;
                    }
                    return null;
                });

        Class<?> filterType = ApiAccessLogFilter.class;
        Method build = filterType.getDeclaredMethod("buildApiAccessLog",
                cn.iocoder.yudao.framework.common.biz.infra.logger.dto.ApiAccessLogCreateReqDTO.class,
                HttpServletRequest.class, java.time.LocalDateTime.class, java.util.Map.class, String.class,
                Exception.class);
        build.setAccessible(true);
        cn.iocoder.yudao.framework.common.biz.infra.logger.dto.ApiAccessLogCreateReqDTO accessLog =
                new cn.iocoder.yudao.framework.common.biz.infra.logger.dto.ApiAccessLogCreateReqDTO();
        Object filter = new ApiAccessLogFilter(null, "project", null);
        try {
            assertTrue((Boolean) build.invoke(filter, accessLog, request, java.time.LocalDateTime.now(),
                    java.util.Collections.emptyMap(), "{\"apiKey\":\"candidate-key\"", null));
        } catch (InvocationTargetException ex) {
            throw new AssertionError("ApiAccessLogFilter build failed", ex.getCause());
        }
        assertTrue(accessLog.getRequestParams() == null || !accessLog.getRequestParams().contains("candidate-key"));
    }

    private Class<?> requiredClass(String name) {
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException ex) {
            throw new AssertionError("Missing required type: " + name, ex);
        }
    }

}
