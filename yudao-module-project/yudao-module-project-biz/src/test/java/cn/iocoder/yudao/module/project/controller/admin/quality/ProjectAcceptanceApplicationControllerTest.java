package cn.iocoder.yudao.module.project.controller.admin.quality;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationRespVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationProcessReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationSubmitReqVO;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceApplicationService;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceApplicationStatusEnum;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.project.service.quality.ProjectQualityResponseAssembler;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authorization.method.AuthorizationManagerBeforeMethodInterceptor;
import org.springframework.security.authorization.method.PreAuthorizeAuthorizationManager;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProjectAcceptanceApplicationControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAcceptanceApplicationController controller;

    @Mock
    private ProjectAcceptanceApplicationService service;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessTaskMapper processTaskMapper;
    @Mock
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Mock
    private ProjectReworkRecordMapper reworkRecordMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceProgressQueryService acceptanceProgressQueryService;

    @BeforeEach
    void setUpAssemblers() {
        ProjectResponseNameAssembler projectNameAssembler = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectNameAssembler, "projectBaseMapper", projectBaseMapper);
        ProjectQualityResponseAssembler qualityResponseAssembler = new ProjectQualityResponseAssembler();
        ReflectionTestUtils.setField(qualityResponseAssembler, "processTaskMapper", processTaskMapper);
        ReflectionTestUtils.setField(qualityResponseAssembler, "acceptanceRecordMapper", acceptanceRecordMapper);
        ReflectionTestUtils.setField(qualityResponseAssembler, "reworkRecordMapper", reworkRecordMapper);
        ReflectionTestUtils.setField(qualityResponseAssembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(qualityResponseAssembler, "acceptanceProgressQueryService", acceptanceProgressQueryService);
        ReflectionTestUtils.setField(controller, "projectNameAssembler", projectNameAssembler);
        ReflectionTestUtils.setField(controller, "qualityResponseAssembler", qualityResponseAssembler);
    }

    @Test
    void getAndPagePreserveApplicationFactsAndFillNames() {
        ProjectAcceptanceApplicationDO record = ProjectAcceptanceApplicationDO.builder()
                .id(100L).acceptanceNo("SQ-001").projectId(10L).applicantUserId(30L)
                .inspectorUserId(30L).status(ProjectAcceptanceApplicationStatusEnum.PROCESSING.getStatus()).build();
        ProjectAcceptanceApplicationPageReqVO request = new ProjectAcceptanceApplicationPageReqVO();
        when(service.validateApplication(100L)).thenReturn(record);
        when(service.getApplicationPage(request)).thenReturn(new PageResult<>(Collections.singletonList(record), 1L));
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L).projectName("检修项目").build()));
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("验收人员");
        when(adminUserApi.getUserList(Collections.singletonList(30L))).thenReturn(Collections.singletonList(user));

        ProjectAcceptanceApplicationRespVO detail = controller.get(100L).getData();
        PageResult<ProjectAcceptanceApplicationRespVO> page = controller.page(request).getData();

        assertEquals(1L, page.getTotal());
        for (ProjectAcceptanceApplicationRespVO response : Arrays.asList(detail, page.getList().get(0))) {
            assertEquals(100L, response.getId());
            assertEquals("SQ-001", response.getAcceptanceNo());
            assertEquals(10L, response.getProjectId());
            assertEquals("检修项目", response.getProjectName());
            assertEquals(30L, response.getApplicantUserId());
            assertEquals(30L, response.getInspectorUserId());
            assertEquals("验收人员", response.getApplicantUserName());
            assertEquals("验收人员", response.getInspectorUserName());
            assertEquals(ProjectAcceptanceApplicationStatusEnum.PROCESSING.getStatus(), response.getStatus());
        }
        verify(service).validateApplication(100L);
        verify(service).getApplicationPage(request);
        verify(acceptanceProgressQueryService, org.mockito.Mockito.times(2)).fill(Collections.singletonList(detail));
    }

    @Test
    void h5CompatibilityRoutesAndOrdinaryReadsUseTheSameQueryPermission() throws Exception {
        String route = "/project/acceptance-application";
        String query = "project:acceptance-application:query";
        String legacyH5Query = "project:acceptance-application:h5-query";
        AtomicReference<String> grantedPermission = new AtomicReference<>(query);
        PermissionCommonApi permissionApi = mock(PermissionCommonApi.class);
        when(permissionApi.hasAnyPermissions(eq(30L), any(String.class)))
                .thenAnswer(call -> grantedPermission.get().equals(call.getArgument(1)));
        ProjectAcceptanceApplicationDO record = ProjectAcceptanceApplicationDO.builder()
                .id(100L).projectId(10L).acceptanceNo("SQ-001").status("submitted").build();
        when(service.getApplicationPage(any())).thenReturn(new PageResult<>(Collections.singletonList(record), 1L));
        when(service.getMyApplicationPage(any())).thenReturn(new PageResult<>(Collections.emptyList(), 0L));
        when(service.validateApplication(100L)).thenReturn(record);
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L))).thenReturn(
                Collections.singletonList(ProjectBaseDO.builder().id(10L).projectName("检修项目").build()));

        try (GenericApplicationContext context = new GenericApplicationContext()) {
            MockMvc mvc = securedMockMvc(context, permissionApi);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    new LoginUser().setId(30L), null, Collections.emptyList()));

            mvc.perform(get(route + "/h5-page").param("status", "submitted").param("projectId", "10"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.list[0].projectName").value("检修项目"));
            mvc.perform(get(route + "/h5-get").param("id", "100"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.acceptanceNo").value("SQ-001"));
            mvc.perform(get(route + "/page")).andExpect(status().isOk());
            mvc.perform(get(route + "/my-page")).andExpect(status().isOk());
            mvc.perform(get(route + "/get").param("id", "100")).andExpect(status().isOk());

            grantedPermission.set(legacyH5Query);
            mvc.perform(get(route + "/page")).andExpect(status().isForbidden());
            mvc.perform(get(route + "/my-page")).andExpect(status().isForbidden());
            mvc.perform(get(route + "/get").param("id", "100")).andExpect(status().isForbidden());
            mvc.perform(get(route + "/h5-page")).andExpect(status().isForbidden());
            mvc.perform(get(route + "/h5-get").param("id", "100")).andExpect(status().isForbidden());

            grantedPermission.set("project:acceptance-application:create");
            mvc.perform(get(route + "/page")).andExpect(status().isForbidden());
            mvc.perform(get(route + "/get").param("id", "100")).andExpect(status().isForbidden());
            mvc.perform(get(route + "/h5-page")).andExpect(status().isForbidden());
            mvc.perform(get(route + "/h5-get").param("id", "100")).andExpect(status().isForbidden());
        } finally {
            SecurityContextHolder.clearContext();
        }

        ArgumentCaptor<ProjectAcceptanceApplicationPageReqVO> requests =
                ArgumentCaptor.forClass(ProjectAcceptanceApplicationPageReqVO.class);
        verify(service, times(2)).getApplicationPage(requests.capture());
        assertEquals("submitted", requests.getAllValues().get(0).getStatus());
        assertEquals(10L, requests.getAllValues().get(0).getProjectId());
        verify(service).getMyApplicationPage(any());
        verify(service, times(2)).validateApplication(100L);
    }

    private MockMvc securedMockMvc(GenericApplicationContext context, PermissionCommonApi permissionApi) {
        context.getBeanFactory().registerSingleton("ss", new SecurityFrameworkServiceImpl(permissionApi));
        context.refresh();
        DefaultMethodSecurityExpressionHandler expressions = new DefaultMethodSecurityExpressionHandler();
        expressions.setApplicationContext(context);
        PreAuthorizeAuthorizationManager authorizer = new PreAuthorizeAuthorizationManager();
        authorizer.setExpressionHandler(expressions);
        ProxyFactory proxy = new ProxyFactory(controller);
        proxy.setProxyTargetClass(true);
        proxy.addAdvisor(AuthorizationManagerBeforeMethodInterceptor.preAuthorize(authorizer));
        return MockMvcBuilders.standaloneSetup(proxy.getProxy()).setControllerAdvice(new PermissionErrors()).build();
    }

    @RestControllerAdvice
    static class PermissionErrors {
        @ExceptionHandler(AccessDeniedException.class)
        @ResponseStatus(HttpStatus.FORBIDDEN)
        void denied() {
        }
    }

    @Test
    void createSubmitAndProcessDelegateCurrentUserWithoutClientIdentityFields() {
        ProjectAcceptanceApplicationCreateReqVO createReq = new ProjectAcceptanceApplicationCreateReqVO();
        ProjectAcceptanceApplicationSubmitReqVO submitReq = new ProjectAcceptanceApplicationSubmitReqVO();
        submitReq.setId(100L);
        ProjectAcceptanceApplicationProcessReqVO processReq = new ProjectAcceptanceApplicationProcessReqVO();
        processReq.setId(100L);
        when(service.createApplication(eq(30L), eq(createReq))).thenReturn(100L);

        try (MockedStatic<cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils> security =
                     mockStatic(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.class)) {
            security.when(() -> getLoginUserId()).thenReturn(30L);
            CommonResult<Long> result = controller.create(createReq);
            CommonResult<Boolean> submitResult = controller.submit(submitReq);
            CommonResult<Boolean> processResult = controller.process(processReq);

            assertTrue(result.isSuccess());
            assertTrue(submitResult.isSuccess());
            assertTrue(processResult.isSuccess());
        }
        verify(service).createApplication(eq(30L), eq(createReq));
        verify(service).submitApplication(eq(30L), eq(100L));
        verify(service).processApplication(eq(30L), eq(processReq));
    }

    @Test
    void commandPermissionsSeparateApplicationCreationFromQualityProcessing() throws Exception {
        assertEquals("@ss.hasPermission('project:acceptance-application:create')",
                permissionOf("create", ProjectAcceptanceApplicationCreateReqVO.class));
        assertEquals("@ss.hasPermission('project:acceptance-application:create')",
                permissionOf("submit", ProjectAcceptanceApplicationSubmitReqVO.class));
        assertEquals("@ss.hasPermission('project:acceptance-application:process')",
                permissionOf("process", ProjectAcceptanceApplicationProcessReqVO.class));
    }

    @Test
    void capacityPermissionAllowsCreateOrQueryAndPreservesExactStrings() throws Exception {
        assertEquals("@ss.hasAnyPermissions('project:acceptance-application:create', 'project:acceptance-application:query')",
                permissionOf("capacity", Long.class));
        cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceApplicationCapacityService capacity =
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceApplicationCapacityService.class);
        ReflectionTestUtils.setField(controller, "capacityService", capacity);
        when(capacity.getCapacity(9007199254740993L)).thenReturn(
                cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationCapacityRespVO.builder()
                        .projectId("9007199254740993").projectType("REPAIR").productQty("99999999999999.9999")
                        .appliedQty("0.0001").remainingQty("99999999999999.9998").build());
        assertEquals("99999999999999.9998", controller.capacity(9007199254740993L).getData().getRemainingQty());
        assertEquals("9007199254740993", controller.capacity(9007199254740993L).getData().getProjectId());
    }

    private String permissionOf(String methodName, Class<?> requestType) throws Exception {
        PreAuthorize annotation = ProjectAcceptanceApplicationController.class
                .getDeclaredMethod(methodName, requestType)
                .getAnnotation(PreAuthorize.class);
        return annotation == null ? null : annotation.value();
    }

}
