package cn.iocoder.yudao.module.project.controller.admin.report;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportService;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.util.ReflectionTestUtils;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportResponseAssembler;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.mockito.MockedStatic;

import javax.annotation.Resource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProjectWorkReportControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectWorkReportController projectWorkReportController;

    @Mock
    private ProjectWorkReportService projectWorkReportService;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;
    @Mock
    private ProjectProcessTaskMapper processTaskMapper;

    @BeforeEach
    void setUp() {
        ProjectWorkReportResponseAssembler assembler = new ProjectWorkReportResponseAssembler();
        ReflectionTestUtils.setField(assembler, "projectBaseMapper", projectBaseMapper);
        ReflectionTestUtils.setField(assembler, "processTaskMapper", processTaskMapper);
        ReflectionTestUtils.setField(assembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(assembler, "deptApi", deptApi);
        ReflectionTestUtils.setField(projectWorkReportController, "responseAssembler", assembler);
    }

    @Test
    void getWorkReportSerializesQuantityAsExactFourDecimalString() throws Exception {
        when(projectWorkReportService.getWorkReport(100L)).thenReturn(ProjectWorkReportDO.builder()
                .id(100L).completedQty(new BigDecimal("99999999999999.9999")).build());
        MockMvc mvc = MockMvcBuilders.standaloneSetup(projectWorkReportController).build();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/project/work-report/get")
                        .param("id", "100"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data.completedQty").isString())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data.completedQty")
                        .value("99999999999999.9999"));
    }

    @Test
    void testPageDateFiltersUseIsoDateBinding() throws NoSuchFieldException {
        assertEquals(DateTimeFormat.ISO.DATE,
                ProjectWorkReportPageReqVO.class.getDeclaredField("reportDateBegin")
                        .getAnnotation(DateTimeFormat.class).iso());
        assertEquals(DateTimeFormat.ISO.DATE,
                ProjectWorkReportPageReqVO.class.getDeclaredField("reportDateEnd")
                        .getAnnotation(DateTimeFormat.class).iso());
    }

    @Test
    void testGetWorkReportPage() {
        stubNames();
        ProjectWorkReportPageReqVO pageReqVO = new ProjectWorkReportPageReqVO();
        PageResult<ProjectWorkReportDO> pageResult = new PageResult<>(
                Collections.singletonList(workReportDO(100L)), 1L);
        when(projectWorkReportService.getWorkReportPage(eq(pageReqVO))).thenReturn(pageResult);

        CommonResult<PageResult<ProjectWorkReportRespVO>> result =
                projectWorkReportController.getWorkReportPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals(100L, result.getData().getList().get(0).getId());
        assertEquals(10L, result.getData().getList().get(0).getProjectId());
        assertEquals(new BigDecimal("4.5000"), result.getData().getList().get(0).getWorkHours());
        assertEquals(new BigDecimal("2.2500"), result.getData().getList().get(0).getCompletedQty());
        assertCreateTime(result.getData().getList().get(0));
        assertNames(result.getData().getList().get(0));
        verify(projectWorkReportService).getWorkReportPage(eq(pageReqVO));
    }

    @Test
    void testGetWorkReport() {
        stubNames();
        when(projectWorkReportService.getWorkReport(eq(100L))).thenReturn(workReportDO(100L));

        CommonResult<ProjectWorkReportRespVO> result = projectWorkReportController.getWorkReport(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals(20L, result.getData().getProcessTaskId());
        assertEquals("normal", result.getData().getStatus());
        assertCreateTime(result.getData());
        assertNames(result.getData());
        verify(projectWorkReportService).getWorkReport(eq(100L));
    }

    @Test
    void testCreateWorkReport_usesAuthenticatedUserContext() {
        ProjectWorkReportSaveReqVO saveReqVO = new ProjectWorkReportSaveReqVO();
        saveReqVO.setProcessTaskId(20L);
        when(projectWorkReportService.createMyWorkReport(eq(30L), eq(40L), eq(saveReqVO))).thenReturn(101L);

        try (MockedStatic<cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils> security =
                     mockStatic(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.class)) {
            security.when(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils::getLoginUserId)
                    .thenReturn(30L);
            security.when(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils::getLoginUserDeptId)
                    .thenReturn(40L);

            CommonResult<Long> result = projectWorkReportController.createWorkReport(saveReqVO);

            assertTrue(result.isSuccess());
            assertEquals(101L, result.getData());
            verify(projectWorkReportService).createMyWorkReport(eq(30L), eq(40L), eq(saveReqVO));
        }
    }

    @Test
    void testUpdateWorkReport_usesAuthenticatedUserContext() {
        ProjectWorkReportSaveReqVO saveReqVO = new ProjectWorkReportSaveReqVO();
        saveReqVO.setId(101L);

        try (MockedStatic<cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils> security =
                     mockStatic(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.class)) {
            security.when(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils::getLoginUserId)
                    .thenReturn(30L);
            security.when(cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils::getLoginUserDeptId)
                    .thenReturn(40L);

            CommonResult<Boolean> result = projectWorkReportController.updateWorkReport(saveReqVO);

            assertTrue(result.isSuccess());
            assertTrue(result.getData());
            verify(projectWorkReportService).updateMyWorkReport(eq(30L), eq(40L), eq(saveReqVO));
        }
    }

    private ProjectWorkReportDO workReportDO(Long id) {
        ProjectWorkReportDO report = ProjectWorkReportDO.builder()
                .id(id)
                .projectId(10L)
                .processTaskId(20L)
                .reportUserId(30L)
                .reportDeptId(40L)
                .reportDate(LocalDate.of(2026, 7, 1))
                .workHours(new BigDecimal("4.5000"))
                .completedQty(new BigDecimal("2.2500"))
                .progressPercent(new BigDecimal("45.5000"))
                .reportContent("现场维修")
                .status("normal")
                .build();
        report.setCreateTime(LocalDateTime.of(2026, 11, 13, 13, 22, 4));
        return report;
    }

    private void assertCreateTime(ProjectWorkReportRespVO report) {
        long expected = LocalDateTime.of(2026, 11, 13, 13, 22, 4)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        assertEquals(expected, JsonUtils.parseTree(JsonUtils.toJsonString(report)).path("createTime").asLong());
    }

    private void stubNames() {
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L)
                        .projectName("维修项目").projectCode("XM-001").build()));
        when(processTaskMapper.selectFactsByAuthorizedReportTaskIds(Collections.singletonList(20L)))
                .thenReturn(Collections.singletonList(ProjectProcessTaskDO.builder().id(20L)
                        .processName("设备维修").build()));
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("张三");
        when(adminUserApi.getUserMap(Collections.singletonList(30L))).thenReturn(Collections.singletonMap(30L, user));
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(40L);
        dept.setName("维修部");
        when(deptApi.getDeptMap(Collections.singletonList(40L))).thenReturn(Collections.singletonMap(40L, dept));
    }

    private void assertNames(ProjectWorkReportRespVO response) {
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

@SpringJUnitConfig(ProjectWorkReportControllerRuntimeTest.RuntimeSecurityConfiguration.class)
class ProjectWorkReportControllerRuntimeTest {

    @Resource
    private PermissionCommonApi permissionApi;

    @Resource
    private ProjectWorkReportService projectWorkReportService;

    @Resource
    private ProjectWorkReportController controller;

    private MockMvc mockMvc;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        reset(permissionApi, projectWorkReportService);
        LoginUser loginUser = new LoginUser();
        loginUser.setId(30L);
        loginUser.setTenantId(1L);
        loginUser.setVisitTenantId(1L);
        loginUser.setUserType(UserTypeEnum.ADMIN.getValue());
        loginUser.setInfo(java.util.Collections.singletonMap(LoginUser.INFO_KEY_DEPT_ID, "40"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, java.util.Collections.emptyList()));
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
        when(permissionApi.hasAnyPermissions(30L, "project:work-report:create")).thenReturn(false);

        mockMvc.perform(post("/project/work-report/create")
                        .contentType(MediaType.APPLICATION_JSON).content(validPayload(false)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(projectWorkReportService);
    }

    @org.junit.jupiter.api.Test
    void createWithPermissionDelegatesAuthenticatedContext() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:work-report:create")).thenReturn(true);
        when(projectWorkReportService.createMyWorkReport(org.mockito.ArgumentMatchers.eq(30L),
                org.mockito.ArgumentMatchers.eq(40L),
                org.mockito.ArgumentMatchers.any(ProjectWorkReportSaveReqVO.class))).thenReturn(200L);

        mockMvc.perform(post("/project/work-report/create")
                        .contentType(MediaType.APPLICATION_JSON).content(validPayload(false)))
                .andExpect(status().isOk());

        verify(projectWorkReportService).createMyWorkReport(org.mockito.ArgumentMatchers.eq(30L),
                org.mockito.ArgumentMatchers.eq(40L),
                org.mockito.ArgumentMatchers.any(ProjectWorkReportSaveReqVO.class));
    }

    @org.junit.jupiter.api.Test
    void updateWithoutPermissionReturnsForbiddenWithoutServiceCall() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:work-report:update")).thenReturn(false);

        mockMvc.perform(put("/project/work-report/update")
                        .contentType(MediaType.APPLICATION_JSON).content(validPayload(true)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(projectWorkReportService);
    }

    @org.junit.jupiter.api.Test
    void updateWithPermissionDelegatesAuthenticatedContext() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:work-report:update")).thenReturn(true);

        mockMvc.perform(put("/project/work-report/update")
                        .contentType(MediaType.APPLICATION_JSON).content(validPayload(true)))
                .andExpect(status().isOk());

        verify(projectWorkReportService).updateMyWorkReport(org.mockito.ArgumentMatchers.eq(30L),
                org.mockito.ArgumentMatchers.eq(40L),
                org.mockito.ArgumentMatchers.any(ProjectWorkReportSaveReqVO.class));
    }

    private String validPayload(boolean update) {
        return (update ? "{\"id\":100," : "{")
                + "\"processTaskId\":20,\"reportUserId\":999,\"reportDeptId\":888,"
                + "\"reportDate\":\"2026-07-01\",\"completedQty\":3,\"workHours\":4.5,"
                + "\"progressPercent\":45,\"reportContent\":\"report\"}";
    }

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity(securedEnabled = true)
    @Import({ProjectWorkReportController.class, ProjectWorkReportResponseAssembler.class})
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
        ProjectBaseMapper projectBaseMapper() {
            return mock(ProjectBaseMapper.class);
        }

        @Bean
        ProjectProcessTaskMapper processTaskMapper() {
            return mock(ProjectProcessTaskMapper.class);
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
