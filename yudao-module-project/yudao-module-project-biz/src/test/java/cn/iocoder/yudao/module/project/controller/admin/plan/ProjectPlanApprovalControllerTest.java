package cn.iocoder.yudao.module.project.controller.admin.plan;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApplicationSubmitReqVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalRespVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalService;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.util.ReflectionTestUtils;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationResponseAssembler;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import javax.annotation.Resource;
import javax.validation.Validation;
import javax.validation.Validator;
import javax.validation.ConstraintViolationException;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProjectPlanApprovalControllerTest extends BaseMockitoUnitTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @InjectMocks
    private ProjectPlanApprovalController projectPlanApprovalController;

    @Mock
    private ProjectPlanApprovalService projectPlanApprovalService;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectPlanApprovalMapper planApprovalMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private DeptApi deptApi;

    @BeforeEach
    void setUp() {
        ProjectResponseNameAssembler projectAssembler = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectAssembler, "projectBaseMapper", projectBaseMapper);
        ProjectApplicationResponseAssembler assembler = new ProjectApplicationResponseAssembler();
        ReflectionTestUtils.setField(assembler, "projectResponseNameAssembler", projectAssembler);
        ReflectionTestUtils.setField(assembler, "planApprovalMapper", planApprovalMapper);
        ReflectionTestUtils.setField(assembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(assembler, "deptApi", deptApi);
        ReflectionTestUtils.setField(projectPlanApprovalController, "applicationResponseAssembler", assembler);
    }

    @Test
    void testCancelPlanApprovalEndpointExists() throws Exception {
        Method method = ProjectPlanApprovalController.class.getDeclaredMethod(
                "cancelPlanApproval", Long.class, String.class);

        assertNotNull(method, "cancel endpoint must be exposed");
        assertEquals("/cancel", method.getAnnotation(PostMapping.class).value()[0]);
        assertEquals("@ss.hasPermission('project:plan-approval:update')",
                method.getAnnotation(PreAuthorize.class).value());
        assertEquals("id", method.getParameters()[0].getAnnotation(RequestParam.class).value());
        assertEquals("reason", method.getParameters()[1].getAnnotation(RequestParam.class).value());
    }

    @Test
    void testCancelPlanApproval_usesLoginUserAndDept() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            security.when(SecurityFrameworkUtils::getLoginUserDeptId).thenReturn(40L);

            CommonResult<Boolean> result = projectPlanApprovalController.cancelPlanApproval(100L, "计划调整");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectPlanApprovalService).cancelPlanApproval(eq(30L), eq(40L), eq(100L), eq("计划调整"));
        }
    }

    @Test
    void testCancelPlanApprovalReasonValidation() throws Exception {
        Method method = ProjectPlanApprovalController.class.getDeclaredMethod(
                "cancelPlanApproval", Long.class, String.class);

        Set<javax.validation.ConstraintViolation<ProjectPlanApprovalController>> blankViolations =
                VALIDATOR.forExecutables().validateParameters(projectPlanApprovalController, method,
                        new Object[]{100L, " "});
        assertFalse(blankViolations.isEmpty());

        Set<javax.validation.ConstraintViolation<ProjectPlanApprovalController>> tooLongViolations =
                VALIDATOR.forExecutables().validateParameters(projectPlanApprovalController, method,
                        new Object[]{100L, String.join("", Collections.nCopies(501, "x"))});
        assertFalse(tooLongViolations.isEmpty());

        Set<javax.validation.ConstraintViolation<ProjectPlanApprovalController>> validViolations =
                VALIDATOR.forExecutables().validateParameters(projectPlanApprovalController, method,
                        new Object[]{100L, "计划调整"});
        assertTrue(validViolations.isEmpty());
    }

    @Test
    void testCreatePlanApproval_usesLoginUserAndDept() {
        ProjectPlanApprovalSaveReqVO reqVO = saveReqVO();
        when(projectPlanApprovalService.createPlanApproval(eq(30L), eq(40L), eq(reqVO))).thenReturn(100L);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            security.when(SecurityFrameworkUtils::getLoginUserDeptId).thenReturn(40L);

            CommonResult<Long> result = projectPlanApprovalController.createPlanApproval(reqVO);

            assertTrue(result.isSuccess());
            assertEquals(100L, result.getData());
            verify(projectPlanApprovalService).createPlanApproval(eq(30L), eq(40L), eq(reqVO));
        }
    }

    @Test
    void testUpdatePlanApproval() {
        ProjectPlanApprovalSaveReqVO reqVO = saveReqVO();
        reqVO.setId(100L);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            security.when(SecurityFrameworkUtils::getLoginUserDeptId).thenReturn(40L);

            CommonResult<Boolean> result = projectPlanApprovalController.updatePlanApproval(reqVO);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectPlanApprovalService).updatePlanApproval(eq(30L), eq(40L), eq(reqVO));
        }
    }

    @Test
    void testSubmitPlanApproval_usesLoginUserAndDept() {
        ProjectApplicationSubmitReqVO submitReqVO = new ProjectApplicationSubmitReqVO();
        submitReqVO.setId(100L);
        Map<String, List<Long>> assignees = Collections.singletonMap("leader", Collections.singletonList(50L));
        submitReqVO.setStartUserSelectAssignees(assignees);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            security.when(SecurityFrameworkUtils::getLoginUserDeptId).thenReturn(40L);

            CommonResult<Boolean> result = projectPlanApprovalController.submitPlanApproval(submitReqVO);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectPlanApprovalService).submitPlanApproval(eq(30L), eq(40L), eq(100L), eq(assignees));
        }
    }

    @Test
    void testWithdrawPlanApproval_usesLoginUserAndDept() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            security.when(SecurityFrameworkUtils::getLoginUserDeptId).thenReturn(40L);

            CommonResult<Boolean> result = projectPlanApprovalController.withdrawPlanApproval(100L, "计划调整");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectPlanApprovalService).withdrawPlanApproval(eq(30L), eq(40L), eq(100L), eq("计划调整"));
        }
    }

    @Test
    void testGetPlanApproval() {
        stubNames();
        when(projectPlanApprovalService.validatePlanApproval(eq(100L))).thenReturn(planApprovalDO());

        CommonResult<ProjectPlanApprovalRespVO> result = projectPlanApprovalController.getPlanApproval(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("JH-001", result.getData().getPlanNo());
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), result.getData().getStatus());
        assertNames(result.getData());
        verify(projectPlanApprovalService).validatePlanApproval(100L);
    }

    @Test
    void testGetPlanApprovalPage() {
        stubNames();
        ProjectPlanApprovalPageReqVO pageReqVO = new ProjectPlanApprovalPageReqVO();
        PageResult<ProjectPlanApprovalDO> pageResult =
                new PageResult<>(Collections.singletonList(planApprovalDO()), 1L);
        when(projectPlanApprovalService.getPlanApprovalPage(eq(pageReqVO))).thenReturn(pageResult);

        CommonResult<PageResult<ProjectPlanApprovalRespVO>> result =
                projectPlanApprovalController.getPlanApprovalPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("JH-001", result.getData().getList().get(0).getPlanNo());
        assertNames(result.getData().getList().get(0));
    }

    private ProjectPlanApprovalSaveReqVO saveReqVO() {
        ProjectPlanApprovalSaveReqVO reqVO = new ProjectPlanApprovalSaveReqVO();
        reqVO.setPlanNo("JH-001");
        reqVO.setProjectId(20L);
        reqVO.setPlanType("material");
        reqVO.setContent("采购维修材料");
        return reqVO;
    }

    private ProjectPlanApprovalDO planApprovalDO() {
        return ProjectPlanApprovalDO.builder()
                .id(100L)
                .planNo("JH-001")
                .projectId(20L)
                .applicantUserId(30L)
                .applicantDeptId(40L)
                .planType("material")
                .status(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
    }

    private void stubNames() {
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(20L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(20L).projectName("维修项目").build()));
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("张三");
        when(adminUserApi.getUserMap(Collections.singletonList(30L))).thenReturn(Collections.singletonMap(30L, user));
        DeptRespDTO dept = new DeptRespDTO();
        dept.setId(40L);
        dept.setName("维修部");
        when(deptApi.getDeptMap(Collections.singletonList(40L))).thenReturn(Collections.singletonMap(40L, dept));
    }

    private void assertNames(ProjectPlanApprovalRespVO response) {
        assertEquals("维修项目", response.getProjectName());
        assertEquals("张三", response.getApplicantUserName());
        assertEquals("维修部", response.getApplicantDeptName());
        assertEquals(20L, response.getProjectId());
        assertEquals(30L, response.getApplicantUserId());
        assertEquals(40L, response.getApplicantDeptId());
    }

}

@SpringJUnitConfig(ProjectPlanApprovalControllerRuntimeTest.RuntimeSecurityConfiguration.class)
class ProjectPlanApprovalControllerRuntimeTest {

    @Resource
    private PermissionCommonApi permissionApi;

    @Resource
    private ProjectPlanApprovalService projectPlanApprovalService;

    @Resource
    private ProjectPlanApprovalController projectPlanApprovalController;

    private MockMvc mockMvc;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        clearInvocations(permissionApi, projectPlanApprovalService);
        LoginUser loginUser = new LoginUser();
        loginUser.setId(30L);
        loginUser.setTenantId(1L);
        loginUser.setVisitTenantId(1L);
        loginUser.setUserType(UserTypeEnum.ADMIN.getValue());
        loginUser.setInfo(Collections.singletonMap(LoginUser.INFO_KEY_DEPT_ID, "40"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null));
        mockMvc = MockMvcBuilders.standaloneSetup(projectPlanApprovalController)
                .setControllerAdvice(new RuntimeExceptionHandler())
                .build();
    }

    @org.junit.jupiter.api.AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testCancelPlanApprovalWithoutPermission_returnsForbidden() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:plan-approval:update")).thenReturn(false);

        mockMvc.perform(post("/project/plan-approval/cancel")
                        .param("id", "100")
                        .param("reason", "计划调整"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(projectPlanApprovalService);
    }

    @Test
    void testCancelPlanApprovalWithPermission_entersService() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:plan-approval:update")).thenReturn(true);

        mockMvc.perform(post("/project/plan-approval/cancel")
                        .param("id", "100")
                        .param("reason", "计划调整"))
                .andExpect(status().isOk());

        verify(projectPlanApprovalService).cancelPlanApproval(30L, 40L, 100L, "计划调整");
    }

    @Test
    void testCancelPlanApprovalBlankReason_isRejectedBeforeService() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:plan-approval:update")).thenReturn(true);

        mockMvc.perform(post("/project/plan-approval/cancel")
                        .param("id", "100")
                        .param("reason", " "))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(projectPlanApprovalService);
    }

    @Test
    void testCancelPlanApprovalTooLongReason_isRejectedBeforeService() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:plan-approval:update")).thenReturn(true);

        mockMvc.perform(post("/project/plan-approval/cancel")
                        .param("id", "100")
                        .param("reason", String.join("", Collections.nCopies(501, "x"))))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(projectPlanApprovalService);
    }

    @Test
    void testCancelPlanApprovalMissingId_isRejectedBeforeService() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:plan-approval:update")).thenReturn(true);

        mockMvc.perform(post("/project/plan-approval/cancel")
                        .param("reason", "计划调整"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(projectPlanApprovalService);
    }

    @Test
    void testWithdrawPlanApprovalWithPermission_entersService() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:plan-approval:update")).thenReturn(true);

        mockMvc.perform(post("/project/plan-approval/withdraw")
                        .param("id", "100")
                        .param("reason", "撤回调整"))
                .andExpect(status().isOk());

        verify(projectPlanApprovalService).withdrawPlanApproval(30L, 40L, 100L, "撤回调整");
    }

    @Test
    void testWithdrawPlanApprovalWithoutPermission_returnsForbidden() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:plan-approval:update")).thenReturn(false);

        mockMvc.perform(post("/project/plan-approval/withdraw")
                        .param("id", "100")
                        .param("reason", "撤回调整"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(projectPlanApprovalService);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity(securedEnabled = true)
    @Import({ProjectPlanApprovalController.class, ProjectApplicationResponseAssembler.class,
            ProjectResponseNameAssembler.class})
    static class RuntimeSecurityConfiguration {

        @Bean
        PermissionCommonApi permissionApi() {
            return mock(PermissionCommonApi.class);
        }

        @Bean
        ProjectPlanApprovalService projectPlanApprovalService() {
            return mock(ProjectPlanApprovalService.class);
        }

        @Bean
        ProjectBaseMapper projectBaseMapper() {
            return mock(ProjectBaseMapper.class);
        }

        @Bean
        ProjectPlanApprovalMapper planApprovalMapper() {
            return mock(ProjectPlanApprovalMapper.class);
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
