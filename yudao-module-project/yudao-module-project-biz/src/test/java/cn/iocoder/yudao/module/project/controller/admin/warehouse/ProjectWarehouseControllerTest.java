package cn.iocoder.yudao.module.project.controller.admin.warehouse;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.*;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseLifecycleService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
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
import java.util.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitConfig(ProjectWarehouseControllerTest.Config.class)
class ProjectWarehouseControllerTest {
    @Resource private PermissionCommonApi permissionApi;
    @Resource private ProjectWarehouseService service;
    @Resource private ProjectWarehouseLifecycleService lifecycle;
    @Resource private ProjectWarehouseController controller;
    private MockMvc mvc;
    private final Set<String> permissions = new HashSet<>();
    private static final String BODY = "{\"name\":\"一号仓\"}";
    private static final String[] SELECTOR_PERMISSIONS = {"project:warehouse:query", "project:warehouse:create",
            "project:warehouse:update", "project:product-inbound:create", "project:product-inbound:update",
            "project:material-requisition:create", "project:material-requisition:update",
            "project:product-outbound:create", "project:product-outbound:update"};
    private static final String[] NAVIGATION_PERMISSIONS = {"project:warehouse:query",
            "project:product-inbound:query", "project:product-inbound:create", "project:product-inbound:update",
            "project:product-outbound:query", "project:product-outbound:create", "project:product-outbound:update",
            "project:material:query", "project:stock-ledger:query"};

    @BeforeEach
    void setup() {
        reset(permissionApi, service, lifecycle);
        permissions.clear();
        for (String permission : SELECTOR_PERMISSIONS) {
            when(permissionApi.hasAnyPermissions(30L, permission)).thenAnswer(call -> permissions.contains(permission));
        }
        when(permissionApi.hasAnyPermissions(30L, SELECTOR_PERMISSIONS))
                .thenAnswer(call -> Arrays.stream(SELECTOR_PERMISSIONS).anyMatch(permissions::contains));
        when(permissionApi.hasAnyPermissions(30L, NAVIGATION_PERMISSIONS))
                .thenAnswer(call -> Arrays.stream(NAVIGATION_PERMISSIONS).anyMatch(permissions::contains));
        LoginUser user = new LoginUser().setId(30L).setTenantId(1L)
                .setVisitTenantId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new Errors())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(JsonUtils.getObjectMapper())).build();
    }

    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }

    @Test
    void warehouseUpdatePermissionCanChangeStatusWithLongStringId() throws Exception {
        permissions.add("project:warehouse:update");
        mvc.perform(put("/project/warehouse/update-status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"9007199254740993\",\"status\":1}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(true));
        verify(lifecycle).updateStatus(9007199254740993L,1);
    }

    @ParameterizedTest
    @ValueSource(strings={"project:warehouse:query", "project:warehouse:create", "project:product-inbound:update", "project:material:query"})
    void otherMenuPermissionsDoNotGrantWarehouseStatusUpdate(String permission) throws Exception {
        permissions.add(permission);
        mvc.perform(put("/project/warehouse/update-status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":7,\"status\":1}")).andExpect(status().isForbidden());
        verifyNoInteractions(lifecycle);
    }

    @ParameterizedTest
    @ValueSource(strings={"{}", "{\"id\":0,\"status\":1}", "{\"id\":7}", "{\"status\":1}",
            "{\"id\":7,\"status\":2}", "{\"id\":7,\"status\":-1}", "{\"id\":7,\"status\":null}",
            "{\"id\":7,\"status\":1.9}", "{\"id\":7,\"status\":0.1}"})
    void invalidStatusRequestIsRejectedBeforeLifecycleService(String body) throws Exception {
        permissions.add("project:warehouse:update");
        mvc.perform(put("/project/warehouse/update-status").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(lifecycle);
    }

    @Test
    void noMenuPermissionRejectsEveryEndpointBeforeService() throws Exception {
        mvc.perform(post("/project/warehouse/create").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        mvc.perform(put("/project/warehouse/update").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":7,\"name\":\"一号仓\"}")).andExpect(status().isForbidden());
        mvc.perform(get("/project/warehouse/get").param("id", "7")).andExpect(status().isForbidden());
        mvc.perform(get("/project/warehouse/page")).andExpect(status().isForbidden());
        mvc.perform(get("/project/warehouse/simple-list")).andExpect(status().isForbidden());
        mvc.perform(get("/project/warehouse/navigation-list")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"project:warehouse:query", "project:warehouse:create", "project:warehouse:update",
            "project:product-inbound:create", "project:product-inbound:update", "project:material-requisition:create",
            "project:material-requisition:update", "project:product-outbound:create", "project:product-outbound:update"})
    void selectorAcceptsEachExistingOperationPermissionWithoutIndividualWarehouseAcl(String permission) throws Exception {
        permissions.add(permission);
        when(service.getWarehouseSimpleList()).thenReturn(Collections.singletonList(
                ProjectWarehouseDO.builder().id(7L).code("WHabc").name("一号仓").status(0).build()));
        mvc.perform(get("/project/warehouse/simple-list")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(7))
                .andExpect(jsonPath("$.data[0].code").value("WHabc"))
                .andExpect(jsonPath("$.data[0].name").value("一号仓"));
        if (!Arrays.asList(NAVIGATION_PERMISSIONS).contains(permission)) {
            mvc.perform(get("/project/warehouse/get").param("id", "7")).andExpect(status().isForbidden());
        }
        verify(service).getWarehouseSimpleList();
    }

    @ParameterizedTest
    @ValueSource(strings = {"project:warehouse:query", "project:product-inbound:query", "project:product-inbound:create",
            "project:product-inbound:update", "project:product-outbound:query", "project:product-outbound:create",
            "project:product-outbound:update", "project:material:query", "project:stock-ledger:query"})
    void navigationPermissionsAllowDirectoryAndHistoryDetailWithoutGrantingMaintenance(String permission) throws Exception {
        permissions.add(permission);
        when(service.getWarehouse(7L)).thenReturn(ProjectWarehouseDO.builder()
                .id(7L).code("WHabc").name("历史仓库").status(1).build());
        ProjectWarehouseDO active = ProjectWarehouseDO.builder().id(8L).code("WHactive").name("可用仓库").status(0).build();
        active.setTenantId(1L); active.setCreator("敏感审计用户"); active.setCreateTime(java.time.LocalDateTime.now());
        when(service.getWarehouseNavigationList()).thenReturn(Arrays.asList(active,
                ProjectWarehouseDO.builder().id(7L).code("WHabc").name("历史仓库").status(1).build()));
        mvc.perform(get("/project/warehouse/navigation-list")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].id").value(8))
                .andExpect(jsonPath("$.data[0].code").value("WHactive"))
                .andExpect(jsonPath("$.data[0].name").value("可用仓库"))
                .andExpect(jsonPath("$.data[0].status").value(0))
                .andExpect(jsonPath("$.data[1].status").value(1))
                .andExpect(jsonPath("$.data[0].tenantId").doesNotExist())
                .andExpect(jsonPath("$.data[0].creator").doesNotExist())
                .andExpect(jsonPath("$.data[0].createTime").doesNotExist());
        mvc.perform(get("/project/warehouse/get").param("id", "7")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("历史仓库"))
                .andExpect(jsonPath("$.data.status").value(1));
        if (!permission.equals("project:warehouse:query")) {
            mvc.perform(get("/project/warehouse/page")).andExpect(status().isForbidden());
        }
        mvc.perform(post("/project/warehouse/create").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        mvc.perform(put("/project/warehouse/update").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":7,\"name\":\"越权修改\"}")).andExpect(status().isForbidden());
        verify(service, never()).createWarehouse(any());
        verify(service, never()).updateWarehouse(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"project:material-requisition:create", "project:material-requisition:update", "project:material-requisition:query"})
    void requisitionPermissionAloneDoesNotGrantWarehouseNavigationOrDetail(String permission) throws Exception {
        permissions.add(permission);
        mvc.perform(get("/project/warehouse/navigation-list")).andExpect(status().isForbidden());
        mvc.perform(get("/project/warehouse/get").param("id", "7")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void createAndUpdateCannotDeserializeClientCodeStatusTenantOrAudit() throws Exception {
        permissions.addAll(Arrays.asList("project:warehouse:create", "project:warehouse:update"));
        when(service.createWarehouse(any())).thenReturn(7L);
        String unsafe = "{\"id\":7,\"name\":\"一号仓\",\"code\":\"default\",\"status\":1,\"tenantId\":999,\"creator\":\"hacker\"}";
        mvc.perform(post("/project/warehouse/create").contentType(MediaType.APPLICATION_JSON).content(unsafe))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(7));
        mvc.perform(put("/project/warehouse/update").contentType(MediaType.APPLICATION_JSON).content(unsafe))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(true));
        ArgumentCaptor<ProjectWarehouseSaveReqVO> saved = ArgumentCaptor.forClass(ProjectWarehouseSaveReqVO.class);
        verify(service).createWarehouse(saved.capture());
        assertEquals("一号仓", saved.getValue().getName());
        verify(service).updateWarehouse(any());
    }

    @Test
    void queryReturnsStableWarehouseContractWithoutTenantInternals() throws Exception {
        permissions.add("project:warehouse:query");
        ProjectWarehouseDO warehouse = ProjectWarehouseDO.builder().id(7L).code("WHabc").name("一号仓").status(1).build();
        warehouse.setTenantId(1L);
        when(service.getWarehouse(7L)).thenReturn(warehouse);
        when(service.getWarehousePage(any())).thenReturn(new PageResult<>(Collections.singletonList(warehouse), 1L));
        mvc.perform(get("/project/warehouse/get").param("id", "7")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("WHabc"))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.tenantId").doesNotExist());
        mvc.perform(get("/project/warehouse/page")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    void invalidNameUpdateIdAndStatusAreRejectedBeforeService() throws Exception {
        permissions.addAll(Arrays.asList("project:warehouse:create", "project:warehouse:update", "project:warehouse:query"));
        for (String invalid : Arrays.asList("{}", "{\"name\":\" \"}",
                BODY.replace("一号仓", String.join("", Collections.nCopies(201, "仓"))))) {
            mvc.perform(post("/project/warehouse/create").contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(put("/project/warehouse/update").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/project/warehouse/get").param("id", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/project/warehouse/page").param("status", "2")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity(securedEnabled = true)
    @Import(ProjectWarehouseController.class)
    static class Config {
        @Bean PermissionCommonApi permissionApi() { return mock(PermissionCommonApi.class); }
        @Bean ProjectWarehouseService service() { return mock(ProjectWarehouseService.class); }
        @Bean ProjectWarehouseLifecycleService lifecycle() { return mock(ProjectWarehouseLifecycleService.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper warehouseMapper() {
            return mock(cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper.class);
        }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseLifecycleMapper lifecycleMapper() {
            return mock(cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseLifecycleMapper.class);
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
