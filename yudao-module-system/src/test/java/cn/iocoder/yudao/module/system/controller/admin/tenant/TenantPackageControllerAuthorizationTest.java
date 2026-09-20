package cn.iocoder.yudao.module.system.controller.admin.tenant;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.handler.AccessDeniedHandlerImpl;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.TenantDO;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.TenantPackageDO;
import cn.iocoder.yudao.module.system.service.tenant.TenantPackageService;
import cn.iocoder.yudao.module.system.service.tenant.TenantService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.annotation.security.PermitAll;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.mock;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = TenantPackageControllerAuthorizationTest.SecurityTestConfiguration.class)
public class TenantPackageControllerAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private PermissionCommonApi permissionApi;
    @Autowired
    private TenantPackageService tenantPackageService;
    @Autowired
    private TenantService tenantService;
    @Autowired
    private ApplicationContext applicationContext;

    @BeforeEach
    void setUp() {
        reset(permissionApi, tenantPackageService, tenantService);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest(name = "super_admin can invoke {0}")
    @MethodSource("managementRequests")
    void superAdminCanInvokeManagementEndpoints(String endpoint, Supplier<RequestBuilder> request) throws Exception {
        authenticate(100L, true, true);
        stubPackageService();

        mockMvc.perform(request.get())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code", is(0)));
    }

    @ParameterizedTest(name = "tenant admin with forged permission is denied at {0}")
    @MethodSource("managementRequests")
    void tenantAdminWithForgedPermissionCannotInvokeManagementEndpoints(
            String endpoint, Supplier<RequestBuilder> request) throws Exception {
        authenticate(200L, false, true);

        mockMvc.perform(request.get())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code", is(403)));

        verify(permissionApi).hasAnyRoles(eq(200L), any());
        verifyNoInteractions(tenantPackageService);
    }

    @ParameterizedTest(name = "user without permission is denied at {0}")
    @MethodSource("managementRequests")
    void userWithoutPermissionCannotInvokeManagementEndpoints(
            String endpoint, Supplier<RequestBuilder> request) throws Exception {
        authenticate(300L, false, false);

        mockMvc.perform(request.get())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code", is(403)));

        verify(permissionApi).hasAnyRoles(eq(300L), any());
        verifyNoInteractions(tenantPackageService);
    }

    @Test
    void publicTenantDiscoveryEndpointsRemainAccessibleWithoutAuthentication() throws Exception {
        TenantDO tenant = TenantDO.builder().id(1L).name("tenant-a").status(0).build();
        when(tenantService.getTenantByName(eq("tenant-a"))).thenReturn(tenant);
        when(tenantService.getTenantListByStatus(eq(0))).thenReturn(Collections.singletonList(tenant));
        when(tenantService.getTenantByWebsite(eq("tenant-a.example"))).thenReturn(tenant);

        mockMvc.perform(get("/system/tenant/get-id-by-name").param("name", "tenant-a"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code", is(0)))
                .andExpect(jsonPath("$.data", is(1)));
        mockMvc.perform(get("/system/tenant/simple-list"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code", is(0)));
        mockMvc.perform(get("/system/tenant/get-by-website").param("website", "tenant-a.example"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code", is(0)))
                .andExpect(jsonPath("$.data.id", is(1)));
    }

    @Test
    void methodSecurityProxyRejectsDirectInvocationForOrdinaryTenantAdmin() {
        authenticate(200L, false, true);
        assertThrows(AccessDeniedException.class,
                () -> applicationContext.getBean(TenantPackageController.class).getTenantPackage(1L));
    }

    @Test
    void managementAndDiscoveryAnnotationsRemainExplicit() throws Exception {
        List<String> managementMethods = Arrays.asList(
                "createTenantPackage", "updateTenantPackage", "deleteTenantPackage",
                "deleteTenantPackageList", "getTenantPackage", "getTenantPackagePage",
                "getTenantPackageList");
        for (String methodName : managementMethods) {
            java.lang.reflect.Method method = Arrays.stream(TenantPackageController.class.getDeclaredMethods())
                    .filter(candidate -> candidate.getName().equals(methodName)).findFirst().orElse(null);
            assertNotNull(method, methodName);
            PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);
            assertNotNull(preAuthorize, methodName);
            assertEquals("@ss.hasRole('super_admin')", preAuthorize.value(), methodName);
        }
        for (String methodName : Arrays.asList("getTenantIdByName", "getTenantSimpleList", "getTenantByWebsite")) {
            java.lang.reflect.Method method = Arrays.stream(TenantController.class.getDeclaredMethods())
                    .filter(candidate -> candidate.getName().equals(methodName)).findFirst().orElse(null);
            assertNotNull(method, methodName);
            assertNotNull(method.getAnnotation(PermitAll.class), methodName);
        }
    }

    static Stream<Arguments> managementRequests() {
        String body = JsonUtils.toJsonString(new cn.iocoder.yudao.module.system.controller.admin.tenant.vo.packages.TenantPackageSaveReqVO()
                .setName("test-package").setStatus(0).setMenuIds(Collections.singleton(7800L)));
        return Stream.of(
                Arguments.of("create", (Supplier<RequestBuilder>) () -> post("/system/tenant-package/create")
                        .contentType(MediaType.APPLICATION_JSON).content(body)),
                Arguments.of("update", (Supplier<RequestBuilder>) () -> put("/system/tenant-package/update")
                        .contentType(MediaType.APPLICATION_JSON).content(body)),
                Arguments.of("delete", (Supplier<RequestBuilder>) () -> delete("/system/tenant-package/delete")
                        .param("id", "1")),
                Arguments.of("delete-list", (Supplier<RequestBuilder>) () -> delete("/system/tenant-package/delete-list")
                        .param("ids", "1", "2")),
                Arguments.of("get", (Supplier<RequestBuilder>) () -> get("/system/tenant-package/get")
                        .param("id", "1")),
                Arguments.of("page", (Supplier<RequestBuilder>) () -> get("/system/tenant-package/page")
                        .param("pageNo", "1").param("pageSize", "10")),
                Arguments.of("simple-list", (Supplier<RequestBuilder>) () -> get("/system/tenant-package/simple-list")));
    }

    private void authenticate(Long userId, boolean superAdmin, boolean forgedPermission) {
        LoginUser loginUser = new LoginUser().setId(userId).setTenantId(10L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
        when(permissionApi.hasAnyRoles(eq(userId), any())).thenReturn(superAdmin);
        when(permissionApi.hasAnyPermissions(eq(userId), any())).thenReturn(forgedPermission);
    }

    private void stubPackageService() {
        TenantPackageDO tenantPackage = TenantPackageDO.builder().id(1L).name("test").status(0)
                .menuIds(Collections.singleton(7800L)).build();
        when(tenantPackageService.createTenantPackage(any())).thenReturn(1L);
        when(tenantPackageService.getTenantPackage(anyLong())).thenReturn(tenantPackage);
        when(tenantPackageService.getTenantPackagePage(any())).thenReturn(new PageResult<>(
                Collections.singletonList(tenantPackage), 1L));
        when(tenantPackageService.getTenantPackageListByStatus(eq(0)))
                .thenReturn(Collections.singletonList(tenantPackage));
    }

    @Configuration(proxyBeanMethods = false)
    @org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity(securedEnabled = true)
    static class SecurityTestConfiguration {

        @Bean
        PermissionCommonApi permissionApi() {
            return mock(PermissionCommonApi.class);
        }

        @Bean("ss")
        SecurityFrameworkService securityFrameworkService(PermissionCommonApi permissionApi) {
            return new SecurityFrameworkServiceImpl(permissionApi);
        }

        @Bean
        TenantPackageService tenantPackageService() {
            return mock(TenantPackageService.class);
        }

        @Bean
        TenantService tenantService() {
            return mock(TenantService.class);
        }

        @Bean
        TenantPackageController tenantPackageController() {
            return new TenantPackageController();
        }

        @Bean
        TenantController tenantController() {
            return new TenantController();
        }

        @Bean
        AccessDeniedHandlerImpl accessDeniedHandler() {
            return new AccessDeniedHandlerImpl();
        }

        @Bean
        HandlerExceptionResolver methodSecurityExceptionResolver(AccessDeniedHandlerImpl accessDeniedHandler) {
            return (request, response, handler, exception) -> {
                if (!(exception instanceof org.springframework.security.access.AccessDeniedException)) {
                    return null;
                }
                try {
                    response.setStatus(javax.servlet.http.HttpServletResponse.SC_FORBIDDEN);
                    accessDeniedHandler.handle(request, response,
                            (org.springframework.security.access.AccessDeniedException) exception);
                } catch (Exception ex) {
                    throw new IllegalStateException("Failed to render access denied response", ex);
                }
                return new ModelAndView();
            };
        }

        @Bean
        MockMvc mockMvc(ApplicationContext context, HandlerExceptionResolver methodSecurityExceptionResolver) {
            return MockMvcBuilders.standaloneSetup(new AuthorizationTestController(context))
                    .setHandlerExceptionResolvers(methodSecurityExceptionResolver)
                    .build();
        }
    }

    /**
     * Keeps the HTTP assertions on MockMvc while delegating every request to the actual
     * Spring-managed controller proxy, so method security is exercised at the real method boundary.
     */
    @org.springframework.web.bind.annotation.RestController
    @org.springframework.web.bind.annotation.RequestMapping
    static class AuthorizationTestController {

        private final ApplicationContext context;

        AuthorizationTestController(ApplicationContext context) {
            this.context = context;
        }

        @org.springframework.web.bind.annotation.PostMapping("/system/tenant-package/create")
        CommonResult<?> createTenantPackage(
                @org.springframework.web.bind.annotation.RequestBody
                cn.iocoder.yudao.module.system.controller.admin.tenant.vo.packages.TenantPackageSaveReqVO reqVO) {
            return context.getBean(TenantPackageController.class).createTenantPackage(reqVO);
        }

        @org.springframework.web.bind.annotation.PutMapping("/system/tenant-package/update")
        CommonResult<?> updateTenantPackage(
                @org.springframework.web.bind.annotation.RequestBody
                cn.iocoder.yudao.module.system.controller.admin.tenant.vo.packages.TenantPackageSaveReqVO reqVO) {
            return context.getBean(TenantPackageController.class).updateTenantPackage(reqVO);
        }

        @org.springframework.web.bind.annotation.DeleteMapping("/system/tenant-package/delete")
        CommonResult<?> deleteTenantPackage(@org.springframework.web.bind.annotation.RequestParam("id") Long id) {
            return context.getBean(TenantPackageController.class).deleteTenantPackage(id);
        }

        @org.springframework.web.bind.annotation.DeleteMapping("/system/tenant-package/delete-list")
        CommonResult<?> deleteTenantPackageList(
                @org.springframework.web.bind.annotation.RequestParam("ids") List<Long> ids) {
            return context.getBean(TenantPackageController.class).deleteTenantPackageList(ids);
        }

        @org.springframework.web.bind.annotation.GetMapping("/system/tenant-package/get")
        CommonResult<?> getTenantPackage(@org.springframework.web.bind.annotation.RequestParam("id") Long id) {
            return context.getBean(TenantPackageController.class).getTenantPackage(id);
        }

        @org.springframework.web.bind.annotation.GetMapping("/system/tenant-package/page")
        CommonResult<?> getTenantPackagePage(
                cn.iocoder.yudao.module.system.controller.admin.tenant.vo.packages.TenantPackagePageReqVO pageVO) {
            return context.getBean(TenantPackageController.class).getTenantPackagePage(pageVO);
        }

        @org.springframework.web.bind.annotation.GetMapping("/system/tenant-package/simple-list")
        CommonResult<?> getTenantPackageList() {
            return context.getBean(TenantPackageController.class).getTenantPackageList();
        }

        @org.springframework.web.bind.annotation.GetMapping("/system/tenant/get-id-by-name")
        CommonResult<?> getTenantIdByName(
                @org.springframework.web.bind.annotation.RequestParam("name") String name) {
            return context.getBean(TenantController.class).getTenantIdByName(name);
        }

        @org.springframework.web.bind.annotation.GetMapping("/system/tenant/simple-list")
        CommonResult<?> getTenantSimpleList() {
            return context.getBean(TenantController.class).getTenantSimpleList();
        }

        @org.springframework.web.bind.annotation.GetMapping("/system/tenant/get-by-website")
        CommonResult<?> getTenantByWebsite(
                @org.springframework.web.bind.annotation.RequestParam("website") String website) {
            return context.getBean(TenantController.class).getTenantByWebsite(website);
        }
    }
}
