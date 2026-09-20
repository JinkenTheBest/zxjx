package cn.iocoder.yudao.module.project.controller.admin.delivery;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffRespVO;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.enums.ProjectDeliverySignoffStatusEnum;
import cn.iocoder.yudao.module.project.service.delivery.ProjectDeliverySignoffService;
import cn.iocoder.yudao.module.project.service.delivery.ProjectDeliverySignoffResponseAssembler;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;

import java.time.LocalDate;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProjectDeliverySignoffControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectDeliverySignoffController projectDeliverySignoffController;

    @Mock
    private ProjectDeliverySignoffService projectDeliverySignoffService;

    @Mock
    private ProjectDeliverySignoffResponseAssembler responseAssembler;
    @Mock
    private ProjectResponseNameAssembler projectNameAssembler;

    @BeforeEach
    void setUpResponseAssemblers() {
        lenient().when(responseAssembler.fill(any(ProjectDeliverySignoffRespVO.class))).thenAnswer(returnsFirstArg());
        lenient().when(responseAssembler.fill(any(PageResult.class))).thenAnswer(returnsFirstArg());
        lenient().when(projectNameAssembler.fill(any(ProjectDeliverySignoffRespVO.class))).thenAnswer(returnsFirstArg());
        lenient().when(projectNameAssembler.fill(any(PageResult.class))).thenAnswer(returnsFirstArg());
    }

    @Test
    void testCreateSignoff_usesLoginUser() {
        ProjectDeliverySignoffSaveReqVO reqVO = saveReqVO();
        when(projectDeliverySignoffService.createSignoff(eq(30L), eq(reqVO))).thenReturn(100L);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Long> result = projectDeliverySignoffController.createSignoff(reqVO);

            assertTrue(result.isSuccess());
            assertEquals(100L, result.getData());
            verify(projectDeliverySignoffService).createSignoff(eq(30L), eq(reqVO));
        }
    }

    @Test
    void testGetSignoff() {
        when(projectDeliverySignoffService.validateDeliverySignoff(eq(100L))).thenReturn(signoffDO());

        CommonResult<ProjectDeliverySignoffRespVO> result = projectDeliverySignoffController.getSignoff(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("QS-001", result.getData().getSignoffNo());
        verify(projectDeliverySignoffService).validateDeliverySignoff(eq(100L));
        verify(responseAssembler).fill(any(ProjectDeliverySignoffRespVO.class));
    }

    @Test
    void testGetSignoffPage() {
        ProjectDeliverySignoffPageReqVO pageReqVO = new ProjectDeliverySignoffPageReqVO();
        PageResult<ProjectDeliverySignoffDO> pageResult =
                new PageResult<>(Collections.singletonList(signoffDO()), 1L);
        when(projectDeliverySignoffService.getDeliverySignoffPage(eq(pageReqVO))).thenReturn(pageResult);

        CommonResult<PageResult<ProjectDeliverySignoffRespVO>> result =
                projectDeliverySignoffController.getSignoffPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("QS-001", result.getData().getList().get(0).getSignoffNo());
        verify(projectDeliverySignoffService).getDeliverySignoffPage(eq(pageReqVO));
        verify(responseAssembler).fill(any(PageResult.class));
    }

    @Test
    void testUpdateSignoff_usesLoginUser() {
        ProjectDeliverySignoffSaveReqVO reqVO = saveReqVO();
        reqVO.setId(100L);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectDeliverySignoffController.updateSignoff(reqVO);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectDeliverySignoffService).updateSignoff(eq(30L), eq(reqVO));
        }
    }

    @Test
    void testConfirmAndCancelSignoff_useLoginUser() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            assertTrue(projectDeliverySignoffController.confirmSignoff(100L, "确认").isSuccess());
            assertTrue(projectDeliverySignoffController.cancelSignoff(100L, "取消").isSuccess());

            verify(projectDeliverySignoffService).confirmSignoff(eq(30L), eq(100L), eq("确认"));
            verify(projectDeliverySignoffService).cancelSignoff(eq(30L), eq(100L), eq("取消"));
        }
    }

    private ProjectDeliverySignoffSaveReqVO saveReqVO() {
        ProjectDeliverySignoffSaveReqVO reqVO = new ProjectDeliverySignoffSaveReqVO();
        reqVO.setSignoffNo("QS-001");
        reqVO.setProjectId(10L);
        reqVO.setOutboundId(20L);
        reqVO.setSignoffDate(LocalDate.of(2026, 7, 9));
        return reqVO;
    }

    private ProjectDeliverySignoffDO signoffDO() {
        return ProjectDeliverySignoffDO.builder()
                .id(100L)
                .signoffNo("QS-001")
                .projectId(10L)
                .outboundId(20L)
                .status(ProjectDeliverySignoffStatusEnum.SIGNED.getStatus())
                .build();
    }

}

@SpringJUnitConfig(ProjectDeliverySignoffControllerRuntimeTest.RuntimeSecurityConfiguration.class)
class ProjectDeliverySignoffControllerRuntimeTest {

    @javax.annotation.Resource
    private PermissionCommonApi permissionApi;
    @javax.annotation.Resource
    private ProjectDeliverySignoffService projectDeliverySignoffService;
    @javax.annotation.Resource
    private ProjectDeliverySignoffResponseAssembler responseAssembler;
    @javax.annotation.Resource
    private ProjectDeliverySignoffController controller;

    private MockMvc mockMvc;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        reset(permissionApi, projectDeliverySignoffService, responseAssembler);
        when(responseAssembler.fill(any(ProjectDeliverySignoffRespVO.class))).thenAnswer(returnsFirstArg());
        when(responseAssembler.fill(any(PageResult.class))).thenAnswer(returnsFirstArg());
        LoginUser loginUser = new LoginUser();
        loginUser.setId(30L);
        loginUser.setTenantId(1L);
        loginUser.setVisitTenantId(1L);
        loginUser.setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                loginUser, null, java.util.Collections.emptyList()));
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
    void mutationEndpointsReturn403WithoutUpdatePermission() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:delivery-signoff:update")).thenReturn(false);
        String payload = "{\"id\":100,\"signoffNo\":\"QS-001\",\"projectId\":10,"
                + "\"outboundId\":20,\"signoffDate\":\"2026-07-09\"}";

        mockMvc.perform(put("/project/delivery-signoff/update").contentType(MediaType.APPLICATION_JSON)
                        .content(payload)).andExpect(status().isForbidden());
        mockMvc.perform(post("/project/delivery-signoff/confirm").param("id", "100"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/project/delivery-signoff/cancel").param("id", "100")
                        .param("reason", "取消")).andExpect(status().isForbidden());

        org.mockito.Mockito.verifyNoInteractions(projectDeliverySignoffService, responseAssembler);
    }

    @org.junit.jupiter.api.Test
    void createAndQueryEndpointsReturn403WithoutTheirPermissions() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:delivery-signoff:create")).thenReturn(false);
        when(permissionApi.hasAnyPermissions(30L, "project:delivery-signoff:query")).thenReturn(false);

        mockMvc.perform(post("/project/delivery-signoff/create").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signoffNo\":\"QS-001\",\"projectId\":10,\"outboundId\":20,"
                                + "\"signoffDate\":\"2026-07-09\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/project/delivery-signoff/get").param("id", "100"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/project/delivery-signoff/page").param("pageNo", "1").param("pageSize", "10"))
                .andExpect(status().isForbidden());

        org.mockito.Mockito.verifyNoInteractions(projectDeliverySignoffService, responseAssembler);
    }

    @org.junit.jupiter.api.Test
    void createAndQueryEndpointsAllowWithPermissionAndDelegate() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:delivery-signoff:create")).thenReturn(true);
        when(permissionApi.hasAnyPermissions(30L, "project:delivery-signoff:query")).thenReturn(true);
        when(projectDeliverySignoffService.createSignoff(eq(30L), org.mockito.ArgumentMatchers.any(
                ProjectDeliverySignoffSaveReqVO.class))).thenReturn(100L);
        when(projectDeliverySignoffService.validateDeliverySignoff(eq(100L))).thenReturn(signoffDO());
        when(projectDeliverySignoffService.getDeliverySignoffPage(org.mockito.ArgumentMatchers.any(
                ProjectDeliverySignoffPageReqVO.class))).thenReturn(new PageResult<>(Collections.singletonList(
                signoffDO()), 1L));

        mockMvc.perform(post("/project/delivery-signoff/create").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signoffNo\":\"QS-001\",\"projectId\":10,\"outboundId\":20,"
                                + "\"signoffDate\":\"2026-07-09\"}"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"code\":0,\"data\":100}"));
        mockMvc.perform(get("/project/delivery-signoff/get").param("id", "100"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"code\":0,\"data\":{\"id\":100}}"));
        mockMvc.perform(get("/project/delivery-signoff/page").param("pageNo", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"code\":0,\"data\":{\"total\":1}}"));

        verify(projectDeliverySignoffService).createSignoff(eq(30L),
                org.mockito.ArgumentMatchers.any(ProjectDeliverySignoffSaveReqVO.class));
        verify(projectDeliverySignoffService).validateDeliverySignoff(eq(100L));
        verify(projectDeliverySignoffService).getDeliverySignoffPage(
                org.mockito.ArgumentMatchers.argThat(request -> request.getPageNo() == 1
                        && request.getPageSize() == 10));
    }

    private ProjectDeliverySignoffDO signoffDO() {
        return ProjectDeliverySignoffDO.builder()
                .id(100L)
                .signoffNo("QS-001")
                .projectId(10L)
                .outboundId(20L)
                .status(ProjectDeliverySignoffStatusEnum.SIGNED.getStatus())
                .build();
    }

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity(securedEnabled = true)
    @Import(ProjectDeliverySignoffController.class)
    static class RuntimeSecurityConfiguration {
        @Bean
        PermissionCommonApi permissionApi() {
            return mock(PermissionCommonApi.class);
        }

        @Bean
        ProjectDeliverySignoffService projectDeliverySignoffService() {
            return mock(ProjectDeliverySignoffService.class);
        }

        @Bean
        ProjectDeliverySignoffResponseAssembler responseAssembler() {
            return mock(ProjectDeliverySignoffResponseAssembler.class);
        }

        @Bean
        ProjectResponseNameAssembler projectNameAssembler() {
            ProjectResponseNameAssembler assembler = mock(ProjectResponseNameAssembler.class);
            when(assembler.fill(any(ProjectDeliverySignoffRespVO.class))).thenAnswer(returnsFirstArg());
            when(assembler.fill(any(PageResult.class))).thenAnswer(returnsFirstArg());
            return assembler;
        }

        @Bean("ss")
        SecurityFrameworkService securityFrameworkService(PermissionCommonApi permissionCommonApi) {
            return new SecurityFrameworkServiceImpl(permissionCommonApi);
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
