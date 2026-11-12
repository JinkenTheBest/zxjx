package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.ProjectOutsourcingOrderController;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingOrderRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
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
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitConfig(ProjectOutsourcingProjectProductContractTest.Config.class)
class ProjectOutsourcingProjectProductContractTest {
    @Resource private PermissionCommonApi permissionApi;
    @Resource private ProjectOutsourcingProjectProductService service;
    @Resource private ProjectOutsourcingOrderController controller;
    private MockMvc mvc;
    private final Set<String> permissions = new HashSet<>();

    @BeforeEach void setup() {
        reset(permissionApi, service);
        permissions.clear();
        when(permissionApi.hasAnyPermissions(39L, "project:outsourcing-order:create", "project:outsourcing-order:update", "project:outsourcing-order:query"))
            .thenAnswer(invocation -> permissions.contains("project:outsourcing-order:create")
                || permissions.contains("project:outsourcing-order:update") || permissions.contains("project:outsourcing-order:query"));
        LoginUser user = new LoginUser().setId(39L).setTenantId(1L).setVisitTenantId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new Errors())
            .setMessageConverters(new MappingJackson2HttpMessageConverter(JsonUtils.getObjectMapper())).build();
    }
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }

    @ParameterizedTest
    @ValueSource(strings = {"project:outsourcing-order:create", "project:outsourcing-order:update", "project:outsourcing-order:query"})
    void eachOrderPermissionAllowsUnnamedProductWithExactQuantity(String permission) throws Exception {
        permissions.add(permission);
        when(service.getProjectProduct(1L)).thenReturn(ProjectBaseDO.builder()
            .productQty(new BigDecimal("90071992547409.1234")).productUnit("件").build());
        mvc.perform(get("/project/outsourcing/order/project-product").param("projectId", "1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.productName").doesNotExist())
            .andExpect(jsonPath("$.data.productQty").isString())
            .andExpect(jsonPath("$.data.productQty").value("90071992547409.1234"))
            .andExpect(jsonPath("$.data.productUnit").value("件"));
        verify(service).getProjectProduct(1L);
    }
    @Test void missingOrderPermissionRejectsBeforeService() throws Exception {
        permissions.add("project:base:query");
        mvc.perform(get("/project/outsourcing/order/project-product").param("projectId", "1"))
            .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
    @Test void invalidProjectIdRejectsBeforeService() throws Exception {
        permissions.add("project:outsourcing-order:create");
        mvc.perform(get("/project/outsourcing/order/project-product").param("projectId", "0"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
    @Test void orderProductQuantitySnapshotUsesExactJsonString() throws Exception {
        ProjectOutsourcingOrderRespVO response = new ProjectOutsourcingOrderRespVO();
        response.setProductQtySnapshot(new BigDecimal("90071992547409.1234"));
        com.fasterxml.jackson.databind.JsonNode json = JsonUtils.getObjectMapper().readTree(JsonUtils.toJsonString(response));
        assertTrue(json.get("productQtySnapshot").isTextual());
        assertEquals("90071992547409.1234", json.get("productQtySnapshot").asText());
    }
    @ParameterizedTest
    @CsvSource({"issue,false", "receipt,false", "reconciliation,false", "issue,true", "receipt,true", "reconciliation,true"})
    void virtualDocumentsExposeOrderProductSnapshotWithoutMaterialLookup(String type, boolean named) throws Exception {
        cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper orders =
            mock(cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper.class);
        cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO order =
            cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO.builder()
                .id(1L).virtualFlow(true).productQtySnapshot(new BigDecimal("90071992547409.1234"))
                .productNameSnapshot(named ? "项目产品" : null).productUnitSnapshot("件").build();
        when(orders.selectList(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.toolkit.support.SFunction.class), org.mockito.ArgumentMatchers.eq(Collections.singleton(1L))))
            .thenReturn(Collections.singletonList(order));
        ProjectOutsourcingResponseAssembler assembler = new ProjectOutsourcingResponseAssembler();
        org.springframework.test.util.ReflectionTestUtils.setField(assembler, "orderMapper", orders);
        Object response;
        if ("issue".equals(type)) {
            cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingIssueRespVO issue =
                new cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingIssueRespVO();
            issue.setOrderId(1L);
            assembler.fillIssues(Collections.singletonList(issue)); response = issue;
        } else if ("receipt".equals(type)) {
            cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReceiptRespVO receipt =
                new cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReceiptRespVO();
            receipt.setOrderId(1L);
            assembler.fillReceipts(Collections.singletonList(receipt)); response = receipt;
        } else {
            cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationRespVO reconciliation =
                new cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationRespVO();
            reconciliation.setOrderId(1L);
            assembler.fillReconciliations(Collections.singletonList(reconciliation)); response = reconciliation;
        }
        com.fasterxml.jackson.databind.JsonNode json = JsonUtils.getObjectMapper().readTree(JsonUtils.toJsonString(response));
        assertNotNull(json.get("productQtySnapshot"));
        assertTrue(json.get("productQtySnapshot").isTextual());
        assertEquals("90071992547409.1234", json.get("productQtySnapshot").asText());
        assertEquals("件", json.get("productUnitSnapshot").asText());
        if (named) {
            assertEquals("项目产品", json.get("productNameSnapshot").asText());
        } else {
            assertTrue(!json.has("productNameSnapshot") || json.get("productNameSnapshot").isNull());
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity(securedEnabled = true)
    @Import(ProjectOutsourcingOrderController.class)
    static class Config {
        @Bean PermissionCommonApi permissionApi() { return mock(PermissionCommonApi.class); }
        @Bean ProjectOutsourcingProjectProductService productService() { return mock(ProjectOutsourcingProjectProductService.class); }
        @Bean ProjectOutsourcingOrderService orderService() { return mock(ProjectOutsourcingOrderService.class); }
        @Bean ProjectOutsourcingResponseAssembler responseAssembler() { return mock(ProjectOutsourcingResponseAssembler.class); }
        @Bean ProjectResponseNameAssembler projectNameAssembler() { return mock(ProjectResponseNameAssembler.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper projects() { return mock(cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper orders() { return mock(cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper plans() { return mock(cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper.class); }
        @Bean cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper logs() { return mock(cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper.class); }
        @Bean cn.iocoder.yudao.module.system.api.user.AdminUserApi users() { return mock(cn.iocoder.yudao.module.system.api.user.AdminUserApi.class); }
        @Bean("ss") SecurityFrameworkService ss(PermissionCommonApi api) { return new SecurityFrameworkServiceImpl(api); }
        @Bean static org.springframework.validation.beanvalidation.MethodValidationPostProcessor validator() {
            return new org.springframework.validation.beanvalidation.MethodValidationPostProcessor();
        }
    }
    @RestControllerAdvice
    static class Errors {
        @ExceptionHandler(AccessDeniedException.class) ResponseEntity<Void> denied() { return ResponseEntity.status(HttpStatus.FORBIDDEN).build(); }
        @ExceptionHandler(ConstraintViolationException.class) ResponseEntity<Void> invalid() { return ResponseEntity.badRequest().build(); }
    }
}
