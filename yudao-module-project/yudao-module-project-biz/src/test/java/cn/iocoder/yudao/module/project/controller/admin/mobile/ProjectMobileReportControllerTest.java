package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileWorkReportCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskResponseAssembler;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskService;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportResponseAssembler;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.context.annotation.Import;
import javax.annotation.Resource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProjectMobileReportControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectMobileReportController projectMobileReportController;

    @Mock
    private ProjectProcessTaskService projectProcessTaskService;
    @Mock
    private ProjectWorkReportService projectWorkReportService;
    @Mock
    private FileApi fileApi;
    @Mock
    private PermissionCommonApi permissionApi;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessTaskMapper processTaskMapper;
    @Mock
    private ProjectProcessTemplateMapper processTemplateMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;

    @BeforeEach
    void setUp() {
        ProjectProcessTaskResponseAssembler taskAssembler = new ProjectProcessTaskResponseAssembler();
        cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService quantityService =
                new cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService();
        ReflectionTestUtils.setField(quantityService, "reportMapper", mock(cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper.class));
        ReflectionTestUtils.setField(taskAssembler, "quantityService", quantityService);
        ReflectionTestUtils.setField(taskAssembler, "projectBaseMapper", projectBaseMapper);
        ReflectionTestUtils.setField(taskAssembler, "processTemplateMapper", processTemplateMapper);
        ReflectionTestUtils.setField(taskAssembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(taskAssembler, "deptApi", deptApi);
        ReflectionTestUtils.setField(projectMobileReportController, "processTaskResponseAssembler", taskAssembler);
        ProjectWorkReportResponseAssembler reportAssembler = new ProjectWorkReportResponseAssembler();
        ReflectionTestUtils.setField(reportAssembler, "projectBaseMapper", projectBaseMapper);
        ReflectionTestUtils.setField(reportAssembler, "processTaskMapper", processTaskMapper);
        ReflectionTestUtils.setField(reportAssembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(reportAssembler, "deptApi", deptApi);
        ReflectionTestUtils.setField(projectMobileReportController, "workReportResponseAssembler", reportAssembler);
    }

    @Test
    void testGetMyProcessTaskPage_usesLoginUser() {
        stubTaskNames();
        Long loginUserId = 30L;
        ProjectProcessTaskPageReqVO pageReqVO = new ProjectProcessTaskPageReqVO();
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(100L)
                .projectId(10L)
                .ownerUserId(loginUserId)
                .ownerDeptId(40L)
                .templateId(50L)
                .processCode("repair")
                .processName("Repair")
                .progressPercent(new BigDecimal("45.0000"))
                .build();
        PageResult<ProjectProcessTaskDO> pageResult = new PageResult<>(Collections.singletonList(task), 1L);
        when(projectProcessTaskService.getMyProcessTaskPage(eq(loginUserId), eq(pageReqVO))).thenReturn(pageResult);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<PageResult<ProjectProcessTaskRespVO>> result =
                    projectMobileReportController.getMyProcessTaskPage(pageReqVO);

            assertTrue(result.isSuccess());
            assertEquals(1L, result.getData().getTotal());
            assertEquals(100L, result.getData().getList().get(0).getId());
            assertEquals("repair", result.getData().getList().get(0).getProcessCode());
            assertTaskNames(result.getData().getList().get(0));
            assertEquals(new BigDecimal("45.0000"), result.getData().getList().get(0).getProgressPercent());
            verify(projectProcessTaskService).getMyProcessTaskPage(loginUserId, pageReqVO);
        }
    }

    @Test
    void testCreateMyWorkReport_usesLoginUserAndDept() {
        Long loginUserId = 30L;
        Long loginDeptId = 40L;
        ProjectMobileWorkReportCreateReqVO createReqVO = new ProjectMobileWorkReportCreateReqVO();
        createReqVO.setProcessTaskId(20L);
        createReqVO.setReportDate(LocalDate.of(2026, 7, 1));
        createReqVO.setWorkHours(new BigDecimal("4.5000"));
        createReqVO.setCompletedQty(new BigDecimal("2.2500"));
        createReqVO.setProgressPercent(new BigDecimal("45.0000"));
        createReqVO.setReportContent("Repair report");
        createReqVO.setRequestId("report-request-1");
        createReqVO.setAttachmentUrls(Collections.singletonList("site-1.jpg"));
        when(projectWorkReportService.createMyWorkReport(eq(loginUserId), eq(loginDeptId),
                org.mockito.ArgumentMatchers.any(ProjectWorkReportSaveReqVO.class))).thenReturn(200L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);
            security.when(SecurityFrameworkUtils::getLoginUserDeptId).thenReturn(loginDeptId);

            CommonResult<Long> result = projectMobileReportController.createMyWorkReport(createReqVO);

            assertTrue(result.isSuccess());
            assertEquals(200L, result.getData());
            ArgumentCaptor<ProjectWorkReportSaveReqVO> captor = ArgumentCaptor.forClass(ProjectWorkReportSaveReqVO.class);
            verify(projectWorkReportService).createMyWorkReport(eq(loginUserId), eq(loginDeptId), captor.capture());
            assertEquals(20L, captor.getValue().getProcessTaskId());
            assertEquals(loginUserId, captor.getValue().getReportUserId());
            assertEquals(loginDeptId, captor.getValue().getReportDeptId());
            assertEquals("report-request-1", captor.getValue().getRequestId());
            assertEquals(new BigDecimal("4.5000"), captor.getValue().getWorkHours());
            assertEquals(new BigDecimal("2.2500"), captor.getValue().getCompletedQty());
            assertEquals(Collections.singletonList("site-1.jpg"), captor.getValue().getAttachmentUrls());
        }
    }

    @Test
    void testGetMyProcessTask_usesLoginUser() {
        stubTaskNames();
        Long loginUserId = 30L;
        Long taskId = 100L;
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .id(taskId)
                .projectId(10L)
                .ownerUserId(loginUserId)
                .ownerDeptId(40L)
                .templateId(50L)
                .processCode("repair")
                .processName("Repair")
                .progressPercent(new BigDecimal("45.0000"))
                .build();
        when(projectProcessTaskService.getMyProcessTask(eq(loginUserId), eq(taskId))).thenReturn(task);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<ProjectProcessTaskRespVO> result = projectMobileReportController.getMyProcessTask(taskId);

            assertTrue(result.isSuccess());
            assertEquals(taskId, result.getData().getId());
            assertEquals("repair", result.getData().getProcessCode());
            assertEquals(loginUserId, result.getData().getOwnerUserId());
            assertTaskNames(result.getData());
            verify(projectProcessTaskService).getMyProcessTask(loginUserId, taskId);
        }
    }

    @Test
    void testGetMyWorkReportPage_usesLoginUser() {
        stubReportNames();
        Long loginUserId = 30L;
        ProjectWorkReportPageReqVO pageReqVO = new ProjectWorkReportPageReqVO();
        ProjectWorkReportDO workReport = ProjectWorkReportDO.builder()
                .id(200L)
                .projectId(10L)
                .processTaskId(20L)
                .reportUserId(loginUserId)
                .reportDeptId(40L)
                .reportDate(LocalDate.of(2026, 7, 1))
                .workHours(new BigDecimal("4.5000"))
                .build();
        PageResult<ProjectWorkReportDO> pageResult = new PageResult<>(Collections.singletonList(workReport), 1L);
        when(projectWorkReportService.getMyWorkReportPage(eq(loginUserId), eq(pageReqVO))).thenReturn(pageResult);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<PageResult<ProjectWorkReportRespVO>> result =
                    projectMobileReportController.getMyWorkReportPage(pageReqVO);

            assertTrue(result.isSuccess());
            assertEquals(1L, result.getData().getTotal());
            assertEquals(200L, result.getData().getList().get(0).getId());
            assertEquals(loginUserId, result.getData().getList().get(0).getReportUserId());
            assertReportNames(result.getData().getList().get(0));
            assertEquals(new BigDecimal("4.5000"), result.getData().getList().get(0).getWorkHours());
            verify(projectWorkReportService).getMyWorkReportPage(loginUserId, pageReqVO);
        }
    }

    @Test
    void testGetMyWorkReport_usesLoginUser() {
        stubReportNames();
        Long loginUserId = 30L;
        Long reportId = 200L;
        ProjectWorkReportDO workReport = ProjectWorkReportDO.builder()
                .id(reportId)
                .projectId(10L)
                .processTaskId(20L)
                .reportDeptId(40L)
                .reportUserId(loginUserId)
                .reportContent("Repair report")
                .build();
        when(projectWorkReportService.getMyWorkReport(eq(loginUserId), eq(reportId))).thenReturn(workReport);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);

            CommonResult<ProjectWorkReportRespVO> result = projectMobileReportController.getMyWorkReport(reportId);

            assertTrue(result.isSuccess());
            assertEquals(reportId, result.getData().getId());
            assertEquals("Repair report", result.getData().getReportContent());
            assertReportNames(result.getData());
            verify(projectWorkReportService).getMyWorkReport(loginUserId, reportId);
        }
    }

    @Test
    void adminWorkReportPageIncludesOtherUsersAndKeepsProjectFilter() {
        ProjectWorkReportPageReqVO query = new ProjectWorkReportPageReqVO();
        query.setProjectId(100L);
        ProjectWorkReportDO other = ProjectWorkReportDO.builder().id(200L).projectId(100L)
                .processTaskId(20L).reportUserId(31L).build();
        when(permissionApi.hasAnyRoles(30L, "tenant_admin", "super_admin")).thenReturn(true);
        when(permissionApi.hasAnyPermissions(30L, "project:work-report:query")).thenReturn(true);
        when(projectWorkReportService.getWorkReportPage(query)).thenAnswer(invocation -> {
            assertTrue(!cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder.get().enable());
            return new PageResult<>(Collections.singletonList(other), 1L);
        });

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            CommonResult<PageResult<ProjectWorkReportRespVO>> result =
                    projectMobileReportController.getMyWorkReportPage(query);
            assertEquals(31L, result.getData().getList().get(0).getReportUserId());
            verify(projectWorkReportService).getWorkReportPage(query);
        }
    }

    @Test
    void adminCanReadAnotherUsersReport() {
        ProjectWorkReportDO other = ProjectWorkReportDO.builder().id(200L).projectId(100L)
                .processTaskId(20L).reportUserId(31L).build();
        when(permissionApi.hasAnyRoles(30L, "tenant_admin", "super_admin")).thenReturn(true);
        when(permissionApi.hasAnyPermissions(30L, "project:work-report:query")).thenReturn(true);
        when(projectWorkReportService.getWorkReport(200L)).thenReturn(other);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            assertEquals(31L, projectMobileReportController.getMyWorkReport(200L).getData().getReportUserId());
            verify(projectWorkReportService).getWorkReport(200L);
        }
    }

    @Test
    void adminWithoutQueryPermissionStillUsesOwnReportScope() {
        ProjectWorkReportPageReqVO query = new ProjectWorkReportPageReqVO();
        when(permissionApi.hasAnyRoles(30L, "tenant_admin", "super_admin")).thenReturn(true);
        when(projectWorkReportService.getMyWorkReportPage(30L, query))
                .thenReturn(new PageResult<>(Collections.emptyList(), 0L));
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            assertEquals(0L, projectMobileReportController.getMyWorkReportPage(query).getData().getTotal());
            verify(projectWorkReportService).getMyWorkReportPage(30L, query);
        }
    }

    @Test
    void testUploadWorkReportPhoto_usesProjectWorkReportDirectory() throws Exception {
        byte[] content = new byte[]{1, 2, 3};
        MockMultipartFile file = new MockMultipartFile("file", "site.jpg", "image/jpeg", content);
        when(fileApi.createFile(aryEq(content), eq("site.jpg"), eq("project/work-report"), eq("image/jpeg")))
                .thenReturn("https://files.example/site.jpg");

        CommonResult<String> result = projectMobileReportController.uploadWorkReportPhoto(file);

        assertTrue(result.isSuccess());
        assertEquals("https://files.example/site.jpg", result.getData());
        verify(fileApi).createFile(aryEq(content), eq("site.jpg"), eq("project/work-report"), eq("image/jpeg"));
    }

    private void stubSharedNames() {
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L)
                        .projectName("维修项目").projectCode("XM-001").build()));
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("张三");
        when(adminUserApi.getUserMap(Collections.singletonList(30L))).thenReturn(Collections.singletonMap(30L, user));
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(40L);
        dept.setName("维修部");
        when(deptApi.getDeptMap(Collections.singletonList(40L))).thenReturn(Collections.singletonMap(40L, dept));
    }

    private void stubTaskNames() {
        stubSharedNames();
        when(processTemplateMapper.selectBatchIds(Collections.singletonList(50L)))
                .thenReturn(Collections.singletonList(ProjectProcessTemplateDO.builder().id(50L)
                        .templateName("设备维修模板").build()));
    }

    private void stubReportNames() {
        stubSharedNames();
        when(processTaskMapper.selectFactsByAuthorizedReportTaskIds(Collections.singletonList(20L)))
                .thenReturn(Collections.singletonList(ProjectProcessTaskDO.builder().id(20L)
                        .processName("设备维修").build()));
    }

    private void assertTaskNames(ProjectProcessTaskRespVO response) {
        assertEquals("维修项目", response.getProjectName());
        assertEquals("XM-001", response.getProjectCode());
        assertEquals("张三", response.getOwnerUserName());
        assertEquals("维修部", response.getOwnerDeptName());
        assertEquals("设备维修模板", response.getTemplateName());
        assertEquals("Repair", response.getProcessName());
        assertEquals(10L, response.getProjectId());
        assertEquals(30L, response.getOwnerUserId());
        assertEquals(40L, response.getOwnerDeptId());
        assertEquals(50L, response.getTemplateId());
    }

    private void assertReportNames(ProjectWorkReportRespVO response) {
        assertEquals("维修项目", response.getProjectName());
        assertEquals("XM-001", response.getProjectCode());
        assertEquals("设备维修", response.getProcessName());
        assertEquals("张三", response.getReportUserName());
        assertEquals("维修部", response.getReportDeptName());
        assertEquals(10L, response.getProjectId());
        assertEquals(20L, response.getProcessTaskId());
        assertEquals(30L, response.getReportUserId());
        assertEquals(40L, response.getReportDeptId());
    }

}

@SpringJUnitConfig(ProjectMobileReportControllerRuntimeTest.RuntimeSecurityConfiguration.class)
class ProjectMobileReportControllerRuntimeTest {

    @Resource
    private PermissionCommonApi permissionApi;

    @Resource
    private ProjectWorkReportService projectWorkReportService;

    @Resource
    private ProjectMobileReportController controller;

    private MockMvc mockMvc;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        reset(permissionApi, projectWorkReportService);
        LoginUser loginUser = new LoginUser();
        loginUser.setId(30L);
        loginUser.setTenantId(1L);
        loginUser.setVisitTenantId(1L);
        loginUser.setUserType(UserTypeEnum.ADMIN.getValue());
        loginUser.setInfo(Collections.singletonMap(LoginUser.INFO_KEY_DEPT_ID, "40"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new RuntimeExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(JsonUtils.getObjectMapper()))
                .build();
    }

    @org.junit.jupiter.api.AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @org.junit.jupiter.api.Test
    void createWithoutPermissionReturnsForbiddenWithoutServiceCall() throws Exception {
        org.mockito.Mockito.when(permissionApi.hasAnyPermissions(30L, "project:work-report:create"))
                .thenReturn(false);

        mockMvc.perform(post("/project/mobile/work-report/create")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"processTaskId\":20,\"reportDate\":\"2026-07-01\","
                                + "\"completedQty\":3,\"workHours\":4.5,\"progressPercent\":45,\"reportContent\":\"report\"}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(projectWorkReportService);
    }

    @org.junit.jupiter.api.Test
    void createWithPermissionDelegatesAndReturnsSuccess() throws Exception {
        org.mockito.Mockito.when(permissionApi.hasAnyPermissions(30L, "project:work-report:create"))
                .thenReturn(true);
        org.mockito.Mockito.when(projectWorkReportService.createMyWorkReport(org.mockito.ArgumentMatchers.eq(30L),
                org.mockito.ArgumentMatchers.eq(40L), org.mockito.ArgumentMatchers.any(ProjectWorkReportSaveReqVO.class)))
                .thenReturn(200L);

        mockMvc.perform(post("/project/mobile/work-report/create")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"processTaskId\":20,\"reportDate\":\"2026-07-01\","
                                + "\"completedQty\":3,\"workHours\":4.5,\"progressPercent\":45,\"reportContent\":\"report\"}"))
                .andExpect(status().isOk());

        org.mockito.Mockito.verify(projectWorkReportService).createMyWorkReport(org.mockito.ArgumentMatchers.eq(30L),
                org.mockito.ArgumentMatchers.eq(40L), org.mockito.ArgumentMatchers.any(ProjectWorkReportSaveReqVO.class));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity(securedEnabled = true)
    @Import({ProjectMobileReportController.class, ProjectProcessTaskResponseAssembler.class,
            ProjectWorkReportResponseAssembler.class})
    static class RuntimeSecurityConfiguration {

        @Bean
        PermissionCommonApi permissionApi() {
            return mock(PermissionCommonApi.class);
        }

        @Bean
        ProjectWorkReportService projectWorkReportService() {
            return mock(ProjectWorkReportService.class);
        }

        @Bean
        ProjectProcessTaskService projectProcessTaskService() {
            return mock(ProjectProcessTaskService.class);
        }

        @Bean
        FileApi fileApi() {
            return mock(FileApi.class);
        }

        @Bean
        ProjectBaseMapper projectBaseMapper() {
            return mock(ProjectBaseMapper.class);
        }

        @Bean
        ProjectProcessTaskMapper processTaskMapper() {
            return mock(ProjectProcessTaskMapper.class);
        }

        @Bean
        ProjectProcessTemplateMapper processTemplateMapper() {
            return mock(ProjectProcessTemplateMapper.class);
        }

        @Bean
        AdminUserApi adminUserApi() {
            return mock(AdminUserApi.class);
        }

        @Bean
        DeptApi deptApi() {
            return mock(DeptApi.class);
        }

        @Bean("ss")
        SecurityFrameworkService securityFrameworkService(PermissionCommonApi permissionApi) {
            return new SecurityFrameworkServiceImpl(permissionApi);
        }

        @Bean
        static org.springframework.validation.beanvalidation.MethodValidationPostProcessor methodValidationPostProcessor() {
            return new org.springframework.validation.beanvalidation.MethodValidationPostProcessor();
        }
    }

    @RestControllerAdvice
    static class RuntimeExceptionHandler {

        @ExceptionHandler(AccessDeniedException.class)
        ResponseEntity<Void> accessDenied() {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
    }
}
