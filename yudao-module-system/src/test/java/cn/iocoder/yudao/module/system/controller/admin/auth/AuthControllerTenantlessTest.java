package cn.iocoder.yudao.module.system.controller.admin.auth;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnoreAspect;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.controller.admin.auth.vo.AuthLoginReqVO;
import cn.iocoder.yudao.module.system.controller.admin.auth.vo.AuthLoginRespVO;
import cn.iocoder.yudao.module.system.service.auth.AdminAuthService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class AuthControllerTenantlessTest {

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void loginEnablesTenantIgnoreOnlyAroundTheAuthenticationCall() {
        AdminAuthService authService = mock(AdminAuthService.class);
        when(authService.login(any(AuthLoginReqVO.class))).thenAnswer(invocation -> {
            assertTrue(TenantContextHolder.isIgnore());
            return new AuthLoginRespVO();
        });
        AuthController target = new AuthController();
        ReflectionTestUtils.setField(target, "authService", authService);

        new SpringUtil().setApplicationContext(new StaticApplicationContext());
        AspectJProxyFactory proxyFactory = new AspectJProxyFactory(target);
        proxyFactory.addAspect(new TenantIgnoreAspect());
        AuthController controller = (AuthController) proxyFactory.getProxy();

        CommonResult<AuthLoginRespVO> result = controller.login(new AuthLoginReqVO());

        assertFalse(TenantContextHolder.isIgnore());
        assertTrue(result.isSuccess());
        verify(authService).login(any(AuthLoginReqVO.class));
    }
}
