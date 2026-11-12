package cn.iocoder.yudao.module.project.controller.admin.warehouse;

import cn.iocoder.yudao.framework.common.biz.infra.logger.ApiErrorLogCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.framework.web.core.handler.GlobalExceptionHandler;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseBatchRespVO;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseStockRespVO;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseBatchQueryService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseStockQueryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProjectWarehouseBatchControllerTest {

    private static final String[] STOCK_PERMISSIONS = {"project:warehouse:query", "project:material:query",
            "project:product-inbound:create", "project:product-inbound:update",
            "project:material-requisition:create", "project:material-requisition:update",
            "project:product-outbound:create", "project:product-outbound:update"};

    private final Set<String> permissions = new HashSet<>();
    private AnnotationConfigApplicationContext context;
    private ProjectWarehouseBatchQueryService service;
    private ProjectWarehouseStockQueryService stockService;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        service = mock(ProjectWarehouseBatchQueryService.class);
        stockService = mock(ProjectWarehouseStockQueryService.class);
        PermissionCommonApi permissionApi = mock(PermissionCommonApi.class);
        when(permissionApi.hasAnyPermissions(30L, STOCK_PERMISSIONS))
                .thenAnswer(call -> Arrays.stream(STOCK_PERMISSIONS).anyMatch(permissions::contains));
        context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("permissionApi", permissionApi);
        context.getBeanFactory().registerSingleton("batchQueryService", service);
        context.getBeanFactory().registerSingleton("stockQueryService", stockService);
        context.register(Config.class, ProjectWarehouseStockController.class);
        context.refresh();
        LoginUser user = new LoginUser().setId(30L).setTenantId(1L).setVisitTenantId(1L)
                .setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        mvc = MockMvcBuilders.standaloneSetup(context.getBean(ProjectWarehouseStockController.class))
                .setControllerAdvice(new GlobalExceptionHandler("ph2-035-batch", mock(ApiErrorLogCommonApi.class)))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(JsonUtils.getObjectMapper())).build();
        when(service.getBatchPage(any())).thenReturn(new PageResult<>(Collections.singletonList(response()), 1L));
        when(service.getBatchDetail("7", "30")).thenReturn(detail());
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void batchPageRouteIsAvailable() throws Exception {
        permissions.add("project:warehouse:query");
        mvc.perform(get("/project/warehouse/batch-page").param("warehouseId", "7").param("materialId", "20"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].batchId").value("30"));
        verify(service).getBatchPage(argThat(request -> "7".equals(request.getWarehouseId())
                && "20".equals(request.getMaterialId()) && request.getPageNo() == 1 && request.getPageSize() == 10));
    }

    @Test
    void batchDetailRouteIsAvailable() throws Exception {
        permissions.add("project:warehouse:query");
        mvc.perform(get("/project/warehouse/batch-detail").param("warehouseId", "7").param("batchId", "30"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.batchId").value("30"))
                .andExpect(jsonPath("$.data.currentStock").value("12.5000"))
                .andExpect(jsonPath("$.data.consumptions").isEmpty())
                .andExpect(jsonPath("$.data.priceRevisions").isEmpty());
        verify(service).getBatchDetail("7", "30");
    }

    @ParameterizedTest
    @ValueSource(strings = {"project:warehouse:query", "project:material:query", "project:product-inbound:create",
            "project:product-inbound:update", "project:material-requisition:create", "project:material-requisition:update",
            "project:product-outbound:create", "project:product-outbound:update"})
    void eachExistingStockPermissionAllowsBothBatchRoutes(String permission) throws Exception {
        permissions.add(permission);
        mvc.perform(get("/project/warehouse/batch-page").param("warehouseId", "7").param("materialId", "20")
                        .param("pageNo", "2").param("pageSize", "200"))
                .andExpect(jsonPath("$.code").value(0));
        mvc.perform(get("/project/warehouse/batch-detail").param("warehouseId", "7").param("batchId", "30"))
                .andExpect(jsonPath("$.code").value(0));
        verify(service).getBatchPage(argThat(request -> request.getPageNo() == 2 && request.getPageSize() == 200));
        verify(service).getBatchDetail("7", "30");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "project:warehouse:create", "project:warehouse:update", "project:stock-initialization:create"})
    void noStockPermissionRejectsBothRoutesBeforeReadingFacts(String permission) throws Exception {
        permissions.add(permission);
        mvc.perform(get("/project/warehouse/batch-page").param("warehouseId", "7").param("materialId", "20"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(403));
        mvc.perform(get("/project/warehouse/batch-detail").param("warehouseId", "7").param("batchId", "30"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(403));
        verifyNoInteractions(service, stockService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0", "-1", "201", "abc", "2147483648"})
    void invalidPageSizeHasBatchChineseNodeAndNeverReadsFacts(String pageSize) throws Exception {
        permissions.add("project:warehouse:query");
        mvc.perform(get("/project/warehouse/batch-page").param("warehouseId", "7").param("materialId", "20")
                        .param("pageSize", pageSize))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value(containsString("仓库批次查询失败")))
                .andExpect(jsonPath("$.msg").value(not(containsString("java.lang"))));
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0", "-1", "abc", "2147483648"})
    void invalidPageNumberHasBatchChineseNodeAndNeverReadsFacts(String pageNo) throws Exception {
        permissions.add("project:warehouse:query");
        mvc.perform(get("/project/warehouse/batch-page").param("warehouseId", "7").param("materialId", "20")
                        .param("pageNo", pageNo))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value(containsString("仓库批次查询失败")));
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"warehouseId", "batchId"})
    void missingDetailIdHasBatchChineseNode(String missing) throws Exception {
        permissions.add("project:warehouse:query");
        mvc.perform(get("/project/warehouse/batch-detail")
                        .param("warehouseId".equals(missing) ? "batchId" : "warehouseId", "7"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value(containsString("仓库批次查询失败")))
                .andExpect(jsonPath("$.msg").value(not(containsString("java.lang"))));
        verifyNoInteractions(service);
    }

    @Test
    void longIdsAndPrecisePricesRemainStringsAtHttpBoundary() throws Exception {
        permissions.add("project:warehouse:query");
        ProjectWarehouseBatchRespVO.Detail detail = detail();
        detail.setBatchId("9223372036854775805");
        detail.setWarehouseId("9223372036854775806");
        detail.setOriginalUnitPrice("1234567890123456.12345678");
        detail.setRemainingQty("0.0000");
        when(service.getBatchDetail("9223372036854775806", "9223372036854775805")).thenReturn(detail);
        mvc.perform(get("/project/warehouse/batch-detail").param("warehouseId", "9223372036854775806")
                        .param("batchId", "9223372036854775805"))
                .andExpect(jsonPath("$.data.warehouseId").value("9223372036854775806"))
                .andExpect(jsonPath("$.data.batchId").value("9223372036854775805"))
                .andExpect(jsonPath("$.data.originalUnitPrice").value("1234567890123456.12345678"))
                .andExpect(jsonPath("$.data.remainingQty").value("0.0000"));
        mvc.perform(get("/project/warehouse/batch-page").param("warehouseId", "9223372036854775806")
                        .param("materialId", "9223372036854775804"))
                .andExpect(jsonPath("$.code").value(0));
        verify(service).getBatchPage(argThat(request -> "9223372036854775806".equals(request.getWarehouseId())
                && "9223372036854775804".equals(request.getMaterialId())));
    }

    @Test
    void businessFailuresStayFailuresWithChineseNode() throws Exception {
        permissions.add("project:warehouse:query");
        String message = "仓库批次查询失败：批次来源记录缺失，请联系管理员";
        when(service.getBatchPage(any())).thenThrow(new ServiceException(400, message));
        when(service.getBatchDetail("7", "30")).thenThrow(new ServiceException(400, message));
        mvc.perform(get("/project/warehouse/batch-page").param("warehouseId", "7").param("materialId", "20"))
                .andExpect(jsonPath("$.code").value(400)).andExpect(jsonPath("$.msg").value(message))
                .andExpect(jsonPath("$.data").doesNotExist());
        mvc.perform(get("/project/warehouse/batch-detail").param("warehouseId", "7").param("batchId", "30"))
                .andExpect(jsonPath("$.code").value(400)).andExpect(jsonPath("$.msg").value(message))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void oldStockRoutesKeepTheirResponseAndChineseErrorNode() throws Exception {
        permissions.add("project:warehouse:query");
        ProjectWarehouseStockRespVO stock = new ProjectWarehouseStockRespVO();
        stock.setWarehouseId(7L);
        stock.setCurrentStock(new BigDecimal("12.5000"));
        when(stockService.getStock(7L, 20L)).thenReturn(stock);
        when(stockService.getStockPage(any())).thenReturn(new PageResult<>(Collections.singletonList(stock), 1L));
        mvc.perform(get("/project/warehouse/stock").param("warehouseId", "7").param("materialId", "20"))
                .andExpect(jsonPath("$.code").value(0)).andExpect(jsonPath("$.data.currentStock").value(12.5));
        mvc.perform(get("/project/warehouse/stock-page").param("warehouseId", "7"))
                .andExpect(jsonPath("$.code").value(0)).andExpect(jsonPath("$.data.total").value(1));
        mvc.perform(get("/project/warehouse/stock").param("warehouseId", "abc").param("materialId", "20"))
                .andExpect(jsonPath("$.code").value(400)).andExpect(jsonPath("$.msg").value(containsString("仓库库存查询失败")));
        mvc.perform(get("/project/warehouse/stock").param("warehouseId", "7"))
                .andExpect(jsonPath("$.code").value(400)).andExpect(jsonPath("$.msg").value(containsString("仓库库存查询失败")));
        mvc.perform(get("/project/warehouse/stock-page").param("warehouseId", "7").param("pageSize", "201"))
                .andExpect(jsonPath("$.code").value(400)).andExpect(jsonPath("$.msg").value(containsString("仓库库存查询失败")));
        verifyNoInteractions(service);
    }

    private ProjectWarehouseBatchRespVO response() {
        ProjectWarehouseBatchRespVO result = new ProjectWarehouseBatchRespVO();
        result.setBatchId("30");
        result.setWarehouseId("7");
        result.setMaterialId("20");
        result.setOriginalUnitPrice("1.23456789");
        result.setRemainingQty("5.0000");
        return result;
    }

    private ProjectWarehouseBatchRespVO.Detail detail() {
        ProjectWarehouseBatchRespVO.Detail result = new ProjectWarehouseBatchRespVO.Detail();
        result.setBatchId("30");
        result.setCurrentStock("12.5000");
        result.setConsumptions(Collections.emptyList());
        result.setPriceRevisions(Collections.emptyList());
        return result;
    }

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity(securedEnabled = true)
    static class Config {
        @Bean("ss")
        SecurityFrameworkService security(PermissionCommonApi api) {
            return new SecurityFrameworkServiceImpl(api);
        }

        @Bean
        static MethodValidationPostProcessor validator() {
            return new MethodValidationPostProcessor();
        }
    }
}
