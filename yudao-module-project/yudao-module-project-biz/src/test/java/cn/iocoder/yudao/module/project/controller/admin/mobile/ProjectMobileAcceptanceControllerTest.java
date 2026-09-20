package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileAcceptanceCapacityRespVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileAcceptanceInboundCapacityRespVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptancePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectWarehouseResponseAssembler;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.project.service.quality.ProjectQualityResponseAssembler;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectProductInboundService;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceCapacityQueryService;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceService;
import cn.iocoder.yudao.module.project.service.quality.dto.ProjectAcceptanceCapacityDTO;
import cn.iocoder.yudao.module.project.service.quality.dto.ProjectAcceptanceInboundCapacityDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import javax.annotation.Resource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import javax.validation.ConstraintViolationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProjectMobileAcceptanceControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectMobileAcceptanceController controller;

    @Mock
    private ProjectAcceptanceService acceptanceService;
    @Mock
    private ProjectAcceptanceCapacityQueryService capacityQueryService;
    @Mock
    private ProjectProductInboundService productInboundService;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessTaskMapper processTaskMapper;
    @Mock
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Mock
    private ProjectReworkRecordMapper reworkRecordMapper;
    @Mock
    private ProjectMaterialMapper materialMapper;
    @Mock
    private AdminUserApi adminUserApi;

    @BeforeEach
    void setUpAssemblers() {
        ProjectResponseNameAssembler projectNameAssembler = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectNameAssembler, "projectBaseMapper", projectBaseMapper);
        ProjectQualityResponseAssembler qualityResponseAssembler = new ProjectQualityResponseAssembler();
        ReflectionTestUtils.setField(qualityResponseAssembler, "processTaskMapper", processTaskMapper);
        ReflectionTestUtils.setField(qualityResponseAssembler, "acceptanceRecordMapper", acceptanceRecordMapper);
        ReflectionTestUtils.setField(qualityResponseAssembler, "reworkRecordMapper", reworkRecordMapper);
        ReflectionTestUtils.setField(qualityResponseAssembler, "adminUserApi", adminUserApi);
        ProjectWarehouseResponseAssembler warehouseResponseAssembler = new ProjectWarehouseResponseAssembler();
        ReflectionTestUtils.setField(warehouseResponseAssembler, "projectResponseNameAssembler", projectNameAssembler);
        ReflectionTestUtils.setField(warehouseResponseAssembler, "acceptanceRecordMapper", acceptanceRecordMapper);
        ReflectionTestUtils.setField(warehouseResponseAssembler, "materialMapper", materialMapper);
        ReflectionTestUtils.setField(warehouseResponseAssembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(controller, "projectNameAssembler", projectNameAssembler);
        ReflectionTestUtils.setField(controller, "qualityResponseAssembler", qualityResponseAssembler);
        ReflectionTestUtils.setField(controller, "warehouseResponseAssembler", warehouseResponseAssembler);
    }

    @Test
    void testCapacityQueriesMapStableQuantityResponses() {
        stubProjectName();
        when(capacityQueryService.getAcceptanceCapacity(eq(10L))).thenReturn(ProjectAcceptanceCapacityDTO.builder()
                .projectId(10L).productQty(decimal("100")).acceptedQty(decimal("40"))
                .remainingQty(decimal("60")).acceptanceStatus("partial").build());
        when(capacityQueryService.getInboundCapacityList(eq(10L))).thenReturn(Collections.singletonList(
                ProjectAcceptanceInboundCapacityDTO.builder()
                        .acceptanceRecordId(101L).acceptanceNo("YS-001").acceptanceType("initial")
                        .qualifiedQty(decimal("40")).inboundQty(decimal("15")).availableQty(decimal("25"))
                        .build()));

        CommonResult<ProjectMobileAcceptanceCapacityRespVO> capacity = controller.getAcceptanceCapacity(10L);
        CommonResult<java.util.List<ProjectMobileAcceptanceInboundCapacityRespVO>> inbound =
                controller.getAcceptanceInboundCapacity(10L);

        assertEquals(decimal("60"), capacity.getData().getRemainingQty());
        assertEquals(101L, inbound.getData().get(0).getAcceptanceRecordId());
        assertEquals(decimal("25"), inbound.getData().get(0).getAvailableQty());
        assertEquals("检修项目", capacity.getData().getProjectName());
        assertEquals(10L, inbound.getData().get(0).getProjectId());
        assertEquals("检修项目", inbound.getData().get(0).getProjectName());
    }

    @Test
    void testAcceptanceQueriesDelegateAndMap() {
        stubProjectName();
        ProjectAcceptanceRecordDO record = ProjectAcceptanceRecordDO.builder()
                .id(101L).acceptanceNo("YS-001").projectId(10L).inspectorUserId(30L)
                .batchQty(decimal("40")).build();
        ProjectAcceptancePageReqVO pageReqVO = new ProjectAcceptancePageReqVO();
        when(acceptanceService.validateAcceptanceRecord(eq(101L))).thenReturn(record);
        when(acceptanceService.getAcceptanceRecordPage(eq(pageReqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(record), 1L));
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("检验员");
        when(adminUserApi.getUserList(Collections.singletonList(30L))).thenReturn(Collections.singletonList(user));

        ProjectAcceptanceRespVO detail = controller.getAcceptanceRecord(101L).getData();
        PageResult<ProjectAcceptanceRespVO> page = controller.getAcceptanceRecordPage(pageReqVO).getData();
        assertEquals("YS-001", detail.getAcceptanceNo());
        assertEquals(1L, page.getTotal());
        assertEquals(10L, detail.getProjectId());
        assertEquals("检修项目", detail.getProjectName());
        assertEquals(30L, detail.getInspectorUserId());
        assertEquals("检验员", detail.getInspectorUserName());
        assertEquals("检修项目", page.getList().get(0).getProjectName());
        assertEquals("检验员", page.getList().get(0).getInspectorUserName());
    }

    @Test
    void testProductInboundCreateGetAndConfirmUseExistingDomainService() {
        stubProjectName();
        ProjectProductInboundSaveReqVO reqVO = new ProjectProductInboundSaveReqVO();
        reqVO.setInboundNo("RK-001");
        reqVO.setProjectId(10L);
        reqVO.setInboundDate(LocalDate.of(2026, 7, 14));
        ProjectProductInboundSaveReqVO.Item reqItem = new ProjectProductInboundSaveReqVO.Item();
        reqItem.setAcceptanceRecordId(101L);
        reqItem.setMaterialId(501L);
        reqItem.setProductName("成品轴");
        reqItem.setQty(decimal("20"));
        reqVO.setItems(Collections.singletonList(reqItem));
        when(productInboundService.createProductInbound(eq(reqVO))).thenReturn(201L);
        when(productInboundService.validateProductInbound(eq(201L))).thenReturn(ProjectProductInboundDO.builder()
                .id(201L).inboundNo("RK-001").projectId(10L).status("draft").build());
        when(productInboundService.getProductInboundItemList(eq(201L))).thenReturn(Arrays.asList(
                ProjectProductInboundItemDO.builder().id(301L).inboundId(201L).acceptanceRecordId(101L)
                        .materialId(501L).productName("成品轴").qty(decimal("20")).build()));
        when(acceptanceRecordMapper.selectBatchIds(Collections.singleton(101L)))
                .thenReturn(Collections.singletonList(ProjectAcceptanceRecordDO.builder()
                        .id(101L).acceptanceNo("YS-001").build()));
        when(materialMapper.selectBatchIds(Collections.singleton(501L)))
                .thenReturn(Collections.singletonList(ProjectMaterialDO.builder()
                        .id(501L).materialName("轴类物料").build()));

        assertEquals(201L, controller.createProductInbound(reqVO).getData());
        CommonResult<ProjectProductInboundRespVO> detail = controller.getProductInbound(201L);
        assertEquals(101L, detail.getData().getItems().get(0).getAcceptanceRecordId());
        assertEquals("检修项目", detail.getData().getProjectName());
        assertEquals(501L, detail.getData().getItems().get(0).getMaterialId());
        assertEquals("轴类物料", detail.getData().getItems().get(0).getMaterialName());
        assertEquals("YS-001", detail.getData().getItems().get(0).getAcceptanceNo());
        assertEquals("成品轴", detail.getData().getItems().get(0).getProductName());
        assertEquals(decimal("20"), detail.getData().getItems().get(0).getQty());
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            assertTrue(controller.confirmProductInbound(201L).getData());
            verify(productInboundService).confirmProductInbound(eq(201L), eq(30L));
        }
    }

    private BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }

    private void stubProjectName() {
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L).projectName("检修项目").build()));
    }

}

@SpringJUnitConfig(ProjectMobileAcceptanceControllerRuntimeTest.RuntimeSecurityConfiguration.class)
class ProjectMobileAcceptanceControllerRuntimeTest {

    @Resource
    private PermissionCommonApi permissionApi;
    @Resource
    private ProjectAcceptanceService acceptanceService;
    @Resource
    private ProjectAcceptanceCapacityQueryService capacityQueryService;
    @Resource
    private ProjectProductInboundService productInboundService;
    @Resource
    private ProjectMobileAcceptanceController controller;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectProcessTaskMapper processTaskMapper;
    @Resource
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Resource
    private ProjectReworkRecordMapper reworkRecordMapper;
    @Resource
    private ProjectMaterialMapper materialMapper;
    @Resource
    private AdminUserApi adminUserApi;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reset(permissionApi, acceptanceService, capacityQueryService, productInboundService,
                projectBaseMapper, processTaskMapper, acceptanceRecordMapper, reworkRecordMapper,
                materialMapper, adminUserApi);
        LoginUser loginUser = new LoginUser();
        loginUser.setId(30L);
        loginUser.setTenantId(1L);
        loginUser.setVisitTenantId(1L);
        loginUser.setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new RuntimeExceptionHandler())
                .setValidator(validator)
                .setMessageConverters(new org.springframework.http.converter.json.MappingJackson2HttpMessageConverter(
                        JsonUtils.getObjectMapper()))
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest(name = "denies {0} without its permission")
    @MethodSource("protectedRequests")
    void everyEndpointWithoutPermissionReturns403AndDoesNotCallServices(
            String name, String permission, RequestBuilder request) throws Exception {
        when(permissionApi.hasAnyPermissions(eq(30L), eq(permission))).thenReturn(false);

        mockMvc.perform(request).andExpect(status().isForbidden());

        verifyNoInteractions(acceptanceService, capacityQueryService, productInboundService,
                projectBaseMapper, processTaskMapper, acceptanceRecordMapper, reworkRecordMapper,
                materialMapper, adminUserApi);
    }

    @Test
    void acceptanceCapacityWithPermissionDelegates() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:acceptance-record:query")).thenReturn(true);
        when(capacityQueryService.getAcceptanceCapacity(10L)).thenReturn(ProjectAcceptanceCapacityDTO.builder()
                .projectId(10L).remainingQty(decimal("6")).build());

        mockMvc.perform(get("/project/mobile/acceptance-record/capacity").param("projectId", "10"))
                .andExpect(status().isOk());

        verify(capacityQueryService).getAcceptanceCapacity(10L);
    }

    @Test
    void acceptanceInboundCapacityWithPermissionDelegates() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:product-inbound:query")).thenReturn(true);
        when(capacityQueryService.getInboundCapacityList(10L)).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/project/mobile/acceptance-record/inbound-capacity").param("projectId", "10"))
                .andExpect(status().isOk());

        verify(capacityQueryService).getInboundCapacityList(10L);
    }

    @Test
    void acceptanceControllerDoesNotExposeDirectCreateEndpoint() {
        boolean exposed = java.util.Arrays.stream(ProjectMobileAcceptanceController.class.getDeclaredMethods())
                .anyMatch(method -> method.getName().equals("createAcceptance"));
        org.junit.jupiter.api.Assertions.assertFalse(exposed);
    }

    @Test
    void acceptanceGetWithPermissionDelegates() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:acceptance-record:query")).thenReturn(true);
        when(acceptanceService.validateAcceptanceRecord(101L)).thenReturn(ProjectAcceptanceRecordDO.builder()
                .id(101L).acceptanceNo("YS-001").projectId(10L).inspectorUserId(30L).build());
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L).projectName("检修项目").build()));
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("检验员");
        when(adminUserApi.getUserList(Collections.singletonList(30L))).thenReturn(Collections.singletonList(user));

        mockMvc.perform(get("/project/mobile/acceptance-record/get").param("id", "101"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.acceptanceNo").value("YS-001"))
                .andExpect(jsonPath("$.data.projectName").value("检修项目"))
                .andExpect(jsonPath("$.data.inspectorUserName").value("检验员"));

        verify(acceptanceService).validateAcceptanceRecord(101L);
    }

    @Test
    void acceptancePageWithPermissionDelegates() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:acceptance-record:query")).thenReturn(true);
        when(acceptanceService.getAcceptanceRecordPage(any(ProjectAcceptancePageReqVO.class)))
                .thenReturn(new PageResult<>(Collections.emptyList(), 0L));

        mockMvc.perform(get("/project/mobile/acceptance-record/page")
                        .param("pageNo", "1").param("pageSize", "10"))
                .andExpect(status().isOk());

        verify(acceptanceService).getAcceptanceRecordPage(any(ProjectAcceptancePageReqVO.class));
    }

    @Test
    void processTaskAcceptanceEligibilityEntryIsRemoved() throws Exception {
        mockMvc.perform(get("/project/mobile/acceptance-record/entry-eligible"))
                .andExpect(status().isNotFound());

        verifyNoInteractions(acceptanceService);
    }

    @Test
    void productInboundCreateWithPermissionDelegates() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:product-inbound:create")).thenReturn(true);
        when(productInboundService.createProductInbound(any(ProjectProductInboundSaveReqVO.class))).thenReturn(201L);

        mockMvc.perform(post("/project/mobile/product-inbound/create")
                        .contentType(MediaType.APPLICATION_JSON).content(productInboundJson()))
                .andExpect(status().isOk());

        verify(productInboundService).createProductInbound(any(ProjectProductInboundSaveReqVO.class));
    }

    @Test
    void productInboundGetWithPermissionDelegates() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:product-inbound:query")).thenReturn(true);
        when(productInboundService.validateProductInbound(201L)).thenReturn(ProjectProductInboundDO.builder()
                .id(201L).inboundNo("RK-001").projectId(10L).build());
        when(productInboundService.getProductInboundItemList(201L)).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/project/mobile/product-inbound/get").param("id", "201"))
                .andExpect(status().isOk());

        verify(productInboundService).validateProductInbound(201L);
        verify(productInboundService).getProductInboundItemList(201L);
    }

    @Test
    void productInboundConfirmWithPermissionUsesCurrentLoginUser() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:product-inbound:update")).thenReturn(true);

        mockMvc.perform(post("/project/mobile/product-inbound/confirm").param("id", "201"))
                .andExpect(status().isOk());

        verify(productInboundService).confirmProductInbound(201L, 30L);
    }

    static Stream<Arguments> protectedRequests() {
        return Stream.of(
                Arguments.of("acceptance capacity", "project:acceptance-record:query",
                        get("/project/mobile/acceptance-record/capacity").param("projectId", "10")),
                Arguments.of("acceptance inbound capacity", "project:product-inbound:query",
                        get("/project/mobile/acceptance-record/inbound-capacity").param("projectId", "10")),
                Arguments.of("acceptance get", "project:acceptance-record:query",
                        get("/project/mobile/acceptance-record/get").param("id", "101")),
                Arguments.of("acceptance page", "project:acceptance-record:query",
                        get("/project/mobile/acceptance-record/page").param("pageNo", "1")
                                .param("pageSize", "10")),
                Arguments.of("product inbound create", "project:product-inbound:create",
                        post("/project/mobile/product-inbound/create").contentType(MediaType.APPLICATION_JSON)
                                .content(productInboundJson())),
                Arguments.of("product inbound get", "project:product-inbound:query",
                        get("/project/mobile/product-inbound/get").param("id", "201")),
                Arguments.of("product inbound confirm", "project:product-inbound:update",
                        post("/project/mobile/product-inbound/confirm").param("id", "201")));
    }

    private static String productInboundJson() {
        ProjectProductInboundSaveReqVO reqVO = new ProjectProductInboundSaveReqVO();
        reqVO.setInboundNo("RK-001");
        reqVO.setProjectId(10L);
        reqVO.setInboundDate(LocalDate.of(2026, 7, 14));
        ProjectProductInboundSaveReqVO.Item item = new ProjectProductInboundSaveReqVO.Item();
        item.setAcceptanceRecordId(101L);
        item.setMaterialId(501L);
        item.setProductName("成品轴");
        item.setQty(decimal("20"));
        reqVO.setItems(Collections.singletonList(item));
        return JsonUtils.toJsonString(reqVO);
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity(securedEnabled = true)
    @Import({ProjectMobileAcceptanceController.class, ProjectResponseNameAssembler.class,
            ProjectQualityResponseAssembler.class, ProjectWarehouseResponseAssembler.class})
    static class RuntimeSecurityConfiguration {

        @Bean
        ProjectBaseMapper projectBaseMapper() {
            return mock(ProjectBaseMapper.class);
        }

        @Bean
        ProjectProcessTaskMapper processTaskMapper() {
            return mock(ProjectProcessTaskMapper.class);
        }

        @Bean
        ProjectAcceptanceRecordMapper acceptanceRecordMapper() {
            return mock(ProjectAcceptanceRecordMapper.class);
        }

        @Bean
        ProjectReworkRecordMapper reworkRecordMapper() {
            return mock(ProjectReworkRecordMapper.class);
        }

        @Bean
        ProjectMaterialMapper materialMapper() {
            return mock(ProjectMaterialMapper.class);
        }

        @Bean
        AdminUserApi adminUserApi() {
            return mock(AdminUserApi.class);
        }

        @Bean
        PermissionCommonApi permissionApi() {
            return mock(PermissionCommonApi.class);
        }

        @Bean
        ProjectAcceptanceService acceptanceService() {
            return mock(ProjectAcceptanceService.class);
        }

        @Bean
        ProjectAcceptanceCapacityQueryService capacityQueryService() {
            return mock(ProjectAcceptanceCapacityQueryService.class);
        }

        @Bean
        ProjectProductInboundService productInboundService() {
            return mock(ProjectProductInboundService.class);
        }

        @Bean("ss")
        SecurityFrameworkService securityFrameworkService(PermissionCommonApi permissionApi) {
            return new SecurityFrameworkServiceImpl(permissionApi);
        }

        @Bean
        static MethodValidationPostProcessor methodValidationPostProcessor() {
            return new MethodValidationPostProcessor();
        }
    }

    @RestControllerAdvice
    static class RuntimeExceptionHandler {

        @ExceptionHandler(AccessDeniedException.class)
        ResponseEntity<Void> accessDenied() {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        @ExceptionHandler(ConstraintViolationException.class)
        ResponseEntity<Void> constraintViolation() {
            return ResponseEntity.badRequest().build();
        }
    }
}
