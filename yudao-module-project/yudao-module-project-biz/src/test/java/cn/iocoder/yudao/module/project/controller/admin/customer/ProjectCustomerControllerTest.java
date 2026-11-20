package cn.iocoder.yudao.module.project.controller.admin.customer;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.module.project.dal.dataobject.customer.ProjectCustomerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.ProjectCustomerRespVO;
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.ProjectCustomerProjectRespVO;
import cn.iocoder.yudao.module.project.service.customer.ProjectCustomerService;
import cn.iocoder.yudao.module.project.service.customer.ProjectCustomerStatisticsService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.validation.ConstraintViolationException;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitConfig(ProjectCustomerControllerTest.Config.class)
class ProjectCustomerControllerTest {
    @Resource private PermissionCommonApi permissionApi;
    @Resource private ProjectCustomerService service;
    @Resource private ProjectCustomerStatisticsService statistics;
    @Resource private ProjectCustomerController controller;
    private MockMvc mvc;
    private final Set<String> permissions = new HashSet<>();
    private static final String BODY = "{\"customerName\":\"客户甲\",\"customerDate\":\"2020-01-02\"}";

    @BeforeEach
    void setup() {
        reset(permissionApi, service, statistics);
        permissions.clear();
        for (String permission : Arrays.asList("project:customer:create", "project:customer:update", "project:customer:query")) {
            when(permissionApi.hasAnyPermissions(30L, permission)).thenAnswer(invocation -> permissions.contains(permission));
        }
        when(permissionApi.hasAnyPermissions(30L, "project:customer:query", "project:base:create", "project:base:update",
                "project:contract:query", "project:contract:create", "project:contract:update",
                "project:product-outbound:create", "project:product-outbound:update",
                "project:delivery-signoff:create", "project:delivery-signoff:update"))
                .thenAnswer(invocation -> permissions.contains("project:customer:query")
                        || permissions.contains("project:base:create") || permissions.contains("project:base:update")
                        || permissions.contains("project:contract:query") || permissions.contains("project:contract:create")
                        || permissions.contains("project:contract:update") || permissions.contains("project:product-outbound:create")
                        || permissions.contains("project:product-outbound:update")
                        || permissions.contains("project:delivery-signoff:create") || permissions.contains("project:delivery-signoff:update"));
        LoginUser user = new LoginUser().setId(30L).setTenantId(1L)
                .setVisitTenantId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new Errors())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(JsonUtils.getObjectMapper())).build();
    }

    @AfterEach
    void cleanup() { SecurityContextHolder.clearContext(); }

    @ParameterizedTest
    @ValueSource(strings = {"get", "page"})
    void customerAmountsAreExactStringsThroughJackson(String endpoint) throws Exception {
        permissions.add("project:customer:query");
        ProjectCustomerDO customer = ProjectCustomerDO.builder().id(7L).customerName("精确金额客户").build();
        when(service.getCustomer(7L)).thenReturn(customer);
        when(service.getCustomerPage(any())).thenReturn(new PageResult<>(Collections.singletonList(customer), 1L));
        doAnswer(invocation -> {
            List<ProjectCustomerRespVO> responses = invocation.getArgument(0);
            responses.forEach(response -> {
                response.setTotalCostAmount(new BigDecimal("9999999999999999.99"));
                response.setProfitAmount(new BigDecimal("-9999999999999999.99"));
            });
            return null;
        }).when(statistics).fillStatistics(any());
        String path = "get".equals(endpoint) ? "$.data" : "$.data.list[0]";
        mvc.perform(get("/project/customer/" + endpoint).param("id", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(path + ".totalCostAmount").isString())
                .andExpect(jsonPath(path + ".totalCostAmount").value("9999999999999999.99"))
                .andExpect(jsonPath(path + ".profitAmount").isString())
                .andExpect(jsonPath(path + ".profitAmount").value("-9999999999999999.99"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"project:contract:query", "project:contract:create", "project:contract:update",
            "project:product-outbound:create", "project:product-outbound:update",
            "project:delivery-signoff:create", "project:delivery-signoff:update"})
    void businessPermissionOnlyAllowsCustomerSimpleList(String permission) throws Exception {
        permissions.add(permission);
        ProjectCustomerDO customer = new ProjectCustomerDO(); customer.setId(7L); customer.setCustomerName("选择客户");
        when(service.getCustomerSimpleList()).thenReturn(Collections.singletonList(customer));
        mvc.perform(get("/project/customer/simple-list")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].customerName").value("选择客户"))
                .andExpect(jsonPath("$.data[0].customerDate").doesNotExist());
        mvc.perform(get("/project/customer/get").param("id", "7")).andExpect(status().isForbidden());
        mvc.perform(get("/project/customer/page")).andExpect(status().isForbidden());
    }

    @Test
    void customerProjectDecimalsAreExactStringsThroughJackson() throws Exception {
        permissions.add("project:customer:query");
        ProjectCustomerProjectRespVO project = BeanUtils.toBean(ProjectBaseDO.builder().id(21L)
                .receivedAmount(new BigDecimal("9999999999999999.99")).build(), ProjectCustomerProjectRespVO.class);
        project.setTotalCostAmount(new BigDecimal("0.00"));
        project.setProfitAmount(new BigDecimal("-9999999999999999.99"));
        project.setProductQty(new BigDecimal("99999999999999.9999"));
        when(statistics.getProjectPage(any())).thenReturn(new PageResult<>(Collections.singletonList(project), 1L));
        mvc.perform(get("/project/customer/project-page").param("customerId", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].receivedAmount").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.list[0].totalCostAmount").isString())
                .andExpect(jsonPath("$.data.list[0].totalCostAmount").value("0.00"))
                .andExpect(jsonPath("$.data.list[0].profitAmount").isString())
                .andExpect(jsonPath("$.data.list[0].profitAmount").value("-9999999999999999.99"))
                .andExpect(jsonPath("$.data.list[0].productQty").isString())
                .andExpect(jsonPath("$.data.list[0].productQty").value("99999999999999.9999"));
    }

    @Test
    void queryPermissionAloneAllowsProjectFinanceAndValidatesCustomerId() throws Exception {
        permissions.add("project:customer:query");
        cn.iocoder.yudao.module.project.controller.admin.customer.vo.ProjectCustomerProjectRespVO project =
                new cn.iocoder.yudao.module.project.controller.admin.customer.vo.ProjectCustomerProjectRespVO();
        project.setId(21L); project.setProfitAmount(new java.math.BigDecimal("100"));
        when(statistics.getProjectPage(any())).thenReturn(new PageResult<>(Collections.singletonList(project), 1L));
        mvc.perform(get("/project/customer/project-page").param("customerId", "7"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].profitAmount").isString())
                .andExpect(jsonPath("$.data.list[0].profitAmount").value("100"));
        mvc.perform(get("/project/customer/project-page")).andExpect(status().isBadRequest());
        mvc.perform(get("/project/customer/project-page").param("customerId", "0")).andExpect(status().isBadRequest());
        verify(statistics, times(1)).getProjectPage(any());
    }

    @Test
    void noPermissionDeniesEveryEndpointBeforeServiceInvocation() throws Exception {
        mvc.perform(post("/project/customer/create").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        mvc.perform(put("/project/customer/update").contentType(MediaType.APPLICATION_JSON)
                .content(BODY.replace("{", "{\"id\":7,"))).andExpect(status().isForbidden());
        mvc.perform(get("/project/customer/get").param("id", "7")).andExpect(status().isForbidden());
        mvc.perform(get("/project/customer/page")).andExpect(status().isForbidden());
        mvc.perform(get("/project/customer/project-page").param("customerId", "7"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/project/customer/simple-list")).andExpect(status().isForbidden());
        verifyNoInteractions(service, statistics);
    }

    @Test
    void customerPermissionsAllowMatchingOperations() throws Exception {
        permissions.addAll(Arrays.asList("project:customer:create", "project:customer:update", "project:customer:query"));
        when(service.createCustomer(any())).thenReturn(7L);
        when(service.getCustomer(7L)).thenReturn(ProjectCustomerDO.builder().id(7L).customerName("客户甲")
                .customerDate(LocalDate.of(2020, 1, 2)).build());
        when(service.getCustomerPage(any())).thenReturn(new PageResult<>(Collections.emptyList(), 0L));
        mvc.perform(post("/project/customer/create").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(7));
        mvc.perform(put("/project/customer/update").contentType(MediaType.APPLICATION_JSON)
                .content(BODY.replace("{", "{\"id\":7,")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(true));
        mvc.perform(get("/project/customer/get").param("id", "7"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.customerName").value("客户甲"));
        mvc.perform(get("/project/customer/page")).andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        verify(service).createCustomer(any());
        verify(service).updateCustomer(any());
        verify(service).getCustomer(7L);
        verify(service).getCustomerPage(any());
        verify(statistics, times(2)).fillStatistics(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"project:customer:query", "project:base:create", "project:base:update"})
    void selectorAllowsEachConfirmedPermissionAndOnlyReturnsIdName(String permission) throws Exception {
        permissions.add(permission);
        when(service.getCustomerSimpleList()).thenReturn(Collections.singletonList(ProjectCustomerDO.builder()
                .id(7L).customerName("客户甲").customerDate(LocalDate.of(2020, 1, 2)).build()));
        mvc.perform(get("/project/customer/simple-list")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(7))
                .andExpect(jsonPath("$.data[0].customerName").value("客户甲"))
                .andExpect(jsonPath("$.data[0].customerDate").doesNotExist());
        if (!permission.equals("project:customer:query")) {
            mvc.perform(get("/project/customer/get").param("id", "7")).andExpect(status().isForbidden());
        }
        verify(service).getCustomerSimpleList();
    }

    @Test
    void createPermissionDoesNotGrantUpdateOrQuery() throws Exception {
        permissions.add("project:customer:create");
        mvc.perform(put("/project/customer/update").contentType(MediaType.APPLICATION_JSON)
                .content(BODY.replace("{", "{\"id\":7,"))).andExpect(status().isForbidden());
        mvc.perform(get("/project/customer/get").param("id", "7")).andExpect(status().isForbidden());
        mvc.perform(get("/project/customer/simple-list")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void requiredFieldsLengthAndUpdateIdAreValidatedBeforeService() throws Exception {
        permissions.addAll(Arrays.asList("project:customer:create", "project:customer:update", "project:customer:query"));
        for (String invalid : Arrays.asList("{}", BODY.replace("客户甲", " "),
                BODY.replace("2020-01-02", "bad-date"), BODY.replace("客户甲", String.join("", Collections.nCopies(256, "甲"))))) {
            mvc.perform(post("/project/customer/create").contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(put("/project/customer/update").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/project/customer/get").param("id", "0")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity(securedEnabled = true)
    @Import(ProjectCustomerController.class)
    static class Config {
        @Bean PermissionCommonApi permissionApi() { return mock(PermissionCommonApi.class); }
        @Bean ProjectCustomerService customerService() { return mock(ProjectCustomerService.class); }
        @Bean ProjectCustomerStatisticsService statisticsService() { return mock(ProjectCustomerStatisticsService.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper projectBaseMapper() {
            return mock(cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper.class);
        }
        @Bean("ss") SecurityFrameworkService ss(PermissionCommonApi api) { return new SecurityFrameworkServiceImpl(api); }
        @Bean static org.springframework.validation.beanvalidation.MethodValidationPostProcessor validator() {
            return new org.springframework.validation.beanvalidation.MethodValidationPostProcessor();
        }
    }

    @RestControllerAdvice
    static class Errors {
        @ExceptionHandler(AccessDeniedException.class)
        ResponseEntity<Void> denied() { return ResponseEntity.status(HttpStatus.FORBIDDEN).build(); }
        @ExceptionHandler(ConstraintViolationException.class)
        ResponseEntity<Void> invalid() { return ResponseEntity.badRequest().build(); }
    }
}
