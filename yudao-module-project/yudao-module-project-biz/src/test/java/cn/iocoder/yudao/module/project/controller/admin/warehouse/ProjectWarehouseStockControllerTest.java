package cn.iocoder.yudao.module.project.controller.admin.warehouse;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.infra.logger.ApiErrorLogCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.json.databind.NumberSerializer;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.*;
import cn.iocoder.yudao.framework.web.core.handler.GlobalExceptionHandler;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseStockRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ledger.ProjectStockLedgerController;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseStockQueryService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseBatchQueryService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import com.fasterxml.jackson.databind.module.SimpleModule;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.*;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;

import static org.mockito.Mockito.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitConfig(ProjectWarehouseStockControllerTest.Config.class)
class ProjectWarehouseStockControllerTest {
    @Resource private PermissionCommonApi permissionApi;
    @Resource private ProjectWarehouseStockQueryService service;
    @Resource private ProjectWarehouseStockController controller;
    private MockMvc mvc;
    private final Set<String> permissions = new HashSet<>();
    private static final String[] STOCK_PERMISSIONS = {"project:warehouse:query", "project:material:query",
            "project:product-inbound:create", "project:product-inbound:update",
            "project:material-requisition:create", "project:material-requisition:update",
            "project:product-outbound:create", "project:product-outbound:update"};

    @BeforeEach
    void setup() {
        reset(permissionApi, service);
        permissions.clear();
        when(permissionApi.hasAnyPermissions(30L, STOCK_PERMISSIONS))
                .thenAnswer(call -> Arrays.stream(STOCK_PERMISSIONS).anyMatch(permissions::contains));
        LoginUser user = new LoginUser().setId(30L).setTenantId(1L).setVisitTenantId(1L)
                .setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        SimpleModule longNumbers = new SimpleModule().addSerializer(Long.class, NumberSerializer.INSTANCE);
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(
                        new GlobalExceptionHandler("ph2-030-stock-query", mock(ApiErrorLogCommonApi.class)))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(
                        JsonUtils.getObjectMapper().copy().registerModule(longNumbers))).build();
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void noPermissionOrUnrelatedWarehouseMaintenancePermissionRejectsBeforeService() throws Exception {
        mvc.perform(get("/project/warehouse/stock").param("warehouseId", "7").param("materialId", "20"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(403));
        permissions.add("project:warehouse:create");
        permissions.add("project:warehouse:update");
        mvc.perform(get("/project/warehouse/stock").param("warehouseId", "7").param("materialId", "20"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(403));
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"project:warehouse:query", "project:material:query", "project:product-inbound:create",
            "project:product-inbound:update", "project:material-requisition:create", "project:material-requisition:update",
            "project:product-outbound:create", "project:product-outbound:update"})
    void eachAuthorizedMenuCanReadStockWithoutIndividualWarehouseAcl(String permission) throws Exception {
        permissions.add(permission);
        when(service.getStock(7L, 20L)).thenReturn(response(7L, 20L));
        mvc.perform(get("/project/warehouse/stock").param("warehouseId", "7").param("materialId", "20"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.warehouseId").value(7))
                .andExpect(jsonPath("$.data.currentStock").value(10.125))
                .andExpect(jsonPath("$.data.availableStock").value(8.5))
                .andExpect(jsonPath("$.data.unit").value("张"))
                .andExpect(jsonPath("$.data.tenantId").doesNotExist());
        verify(service).getStock(7L, 20L);
        when(service.getStockPage(any())).thenReturn(new PageResult<>(Collections.singletonList(response(7L, 20L)), 2L));
        mvc.perform(get("/project/warehouse/stock-page").param("warehouseId", "7").param("pageNo", "2").param("pageSize", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.list[0].warehouseId").value(7));
        verify(service).getStockPage(argThat(request -> request.getWarehouseId() == 7L
                && request.getPageNo() == 2 && request.getPageSize() == 1));
    }

    @Test
    void missingMalformedAndNonpositiveIdsRejectBeforeService() throws Exception {
        permissions.add("project:warehouse:query");
        mvc.perform(get("/project/warehouse/stock").param("warehouseId", "7"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value(containsString("仓库库存查询失败")));
        for (String invalid : Arrays.asList("0", "-1", "abc", "9223372036854775808")) {
            mvc.perform(get("/project/warehouse/stock").param("warehouseId", invalid).param("materialId", "20"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(400))
                    .andExpect(jsonPath("$.msg").value(containsString("仓库库存查询失败")))
                    .andExpect(jsonPath("$.msg").value(not(containsString("java.lang"))));
            mvc.perform(get("/project/warehouse/stock").param("warehouseId", "7").param("materialId", invalid))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(400))
                    .andExpect(jsonPath("$.msg").value(containsString("仓库库存查询失败")))
                    .andExpect(jsonPath("$.msg").value(not(containsString("java.lang"))));
        }
        verifyNoInteractions(service);
    }

    @Test
    void largeIdsRetainAllDigitsThroughExistingLongSerializer() throws Exception {
        permissions.add("project:material:query");
        when(service.getStock(9223372036854775806L, 9223372036854775805L))
                .thenReturn(response(9223372036854775806L, 9223372036854775805L));
        mvc.perform(get("/project/warehouse/stock").param("warehouseId", "9223372036854775806")
                        .param("materialId", "9223372036854775805"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.warehouseId").value("9223372036854775806"))
                .andExpect(jsonPath("$.data.materialId").value("9223372036854775805"));
    }

    @Test
    void businessFailureIsNotSuccessfulZeroStock() throws Exception {
        permissions.add("project:warehouse:query");
        when(service.getStock(7L, 20L)).thenThrow(new ServiceException(500, "仓库库存查询失败：库存数据读取失败，请联系管理员"));
        mvc.perform(get("/project/warehouse/stock").param("warehouseId", "7").param("materialId", "20"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.msg").value("仓库库存查询失败：库存数据读取失败，请联系管理员"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void stockPageRequiresExistingStockReadPermission() throws Exception {
        mvc.perform(get("/project/warehouse/stock-page").param("warehouseId", "7"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(403));
        verifyNoInteractions(service);
    }

    @Test
    void stockPageRejectsMissingInvalidWarehouseAndInvalidPaginationWithChineseNode() throws Exception {
        permissions.add("project:warehouse:query");
        for (String warehouseId : Arrays.asList("", "0", "-1", "abc", "9223372036854775808")) {
            mvc.perform(get("/project/warehouse/stock-page").param("warehouseId", warehouseId))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(400))
                    .andExpect(jsonPath("$.msg").value(containsString("仓库库存查询失败")))
                    .andExpect(jsonPath("$.msg").value(not(containsString("java.lang"))));
        }
        mvc.perform(get("/project/warehouse/stock-page").param("warehouseId", "7").param("pageSize", "201"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value(containsString("仓库库存查询失败")));
        verifyNoInteractions(service);
    }

    @Test
    void ledgerWarehouseFilterRejectsMalformedIdsWithoutLeakingConversionErrors() throws Exception {
        MockMvc ledgerMvc = MockMvcBuilders.standaloneSetup(new ProjectStockLedgerController())
                .setControllerAdvice(new GlobalExceptionHandler("ph2-035-ledger", mock(ApiErrorLogCommonApi.class))).build();
        for (String invalid : Arrays.asList("abc", "9223372036854775808", "0", "-1")) {
            ledgerMvc.perform(get("/project/stock-ledger/page").param("warehouseId", invalid))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(400))
                    .andExpect(jsonPath("$.msg").value(containsString("库存流水查询失败")))
                    .andExpect(jsonPath("$.msg").value(not(containsString("java.lang"))));
        }
    }

    private ProjectWarehouseStockRespVO response(Long warehouseId, Long materialId) {
        ProjectWarehouseStockRespVO result = new ProjectWarehouseStockRespVO();
        result.setWarehouseId(warehouseId); result.setWarehouseCode("A"); result.setWarehouseName("原料仓");
        result.setMaterialId(materialId); result.setMaterialName("钢板"); result.setUnit("张");
        result.setCurrentStock(new BigDecimal("10.12500000")); result.setAvailableStock(new BigDecimal("8.50000000"));
        return result;
    }

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity(securedEnabled = true)
    @Import(ProjectWarehouseStockController.class)
    static class Config {
        @Bean PermissionCommonApi permissionApi() { return mock(PermissionCommonApi.class); }
        @Bean ProjectWarehouseStockQueryService service() { return mock(ProjectWarehouseStockQueryService.class); }
        @Bean static org.springframework.beans.factory.config.BeanFactoryPostProcessor batchQueryServiceMock() {
            return beanFactory -> beanFactory.registerSingleton("batchQueryService", mock(ProjectWarehouseBatchQueryService.class));
        }
        @Bean ProjectWarehouseService warehouseService() { return mock(ProjectWarehouseService.class); }
        @Bean ProjectMaterialMapper materialMapper() { return mock(ProjectMaterialMapper.class); }
        @Bean ProjectStockBalanceMapper balanceMapper() { return mock(ProjectStockBalanceMapper.class); }
        @Bean("ss") SecurityFrameworkService ss(PermissionCommonApi api) { return new SecurityFrameworkServiceImpl(api); }
        @Bean static org.springframework.validation.beanvalidation.MethodValidationPostProcessor validator() {
            return new org.springframework.validation.beanvalidation.MethodValidationPostProcessor();
        }
    }

}
