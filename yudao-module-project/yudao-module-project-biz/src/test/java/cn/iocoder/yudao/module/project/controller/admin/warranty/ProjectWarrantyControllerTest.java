package cn.iocoder.yudao.module.project.controller.admin.warranty;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.warranty.ProjectWarrantyDO;
import cn.iocoder.yudao.module.project.service.warranty.ProjectWarrantyService;
import cn.iocoder.yudao.module.project.service.warranty.ProjectWarrantyResponseAssembler;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.http.ResponseEntity;

import javax.annotation.Resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitConfig(ProjectWarrantyControllerTest.RuntimeSecurityConfiguration.class)
class ProjectWarrantyControllerTest {

    @Resource
    private PermissionCommonApi permissionApi;
    @Resource
    private ProjectWarrantyService projectWarrantyService;
    @Resource
    private ProjectWarrantyResponseAssembler responseAssembler;
    @Resource
    private ProjectWarrantyController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reset(permissionApi, projectWarrantyService, responseAssembler);
        when(responseAssembler.fill(any(ProjectWarrantyRespVO.class))).thenAnswer(returnsFirstArg());
        when(responseAssembler.fill(any(PageResult.class))).thenAnswer(returnsFirstArg());
        LoginUser loginUser = new LoginUser().setId(30L).setTenantId(1L)
                .setVisitTenantId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, java.util.Collections.emptyList()));
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new RuntimeExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(JsonUtils.getObjectMapper()))
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void queryPermissionGuardsGetAndPageWithoutServiceInteraction() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:warranty:query")).thenReturn(false);

        mockMvc.perform(get("/project/warranty/get").param("id", "300"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/project/warranty/page").param("pageNo", "1").param("pageSize", "20"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(projectWarrantyService, responseAssembler);
    }

    @Test
    void queryPermissionAllowsControllerToDelegateBothReadRoutes() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:warranty:query")).thenReturn(true);
        when(projectWarrantyService.getWarranty(300L)).thenReturn(ProjectWarrantyDO.builder()
                .id(300L).projectId(100L).build());
        when(projectWarrantyService.getWarrantyPage(any())).thenReturn(new PageResult<>(
                java.util.Collections.emptyList(), 0L));

        mockMvc.perform(get("/project/warranty/get").param("id", "300"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0));
        mockMvc.perform(get("/project/warranty/page").param("pageNo", "1").param("pageSize", "20"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0));

        verify(projectWarrantyService).getWarranty(300L);
        verify(projectWarrantyService).getWarrantyPage(any());
        verify(responseAssembler).fill(any(ProjectWarrantyRespVO.class));
        verify(responseAssembler).fill(any(PageResult.class));
    }

    @Test
    void createPermissionUsesAuthenticatedUserAndDoesNotAcceptOperatorFromPayload() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:warranty:create")).thenReturn(true);
        when(projectWarrantyService.createWarranty(eq(30L), any(ProjectWarrantyCreateReqVO.class)))
                .thenReturn(300L);

        mockMvc.perform(post("/project/warranty/create").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signoffId\":200,\"operatorUserId\":9999}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").value(300));

        ArgumentCaptor<ProjectWarrantyCreateReqVO> captor =
                ArgumentCaptor.forClass(ProjectWarrantyCreateReqVO.class);
        verify(projectWarrantyService).createWarranty(eq(30L), captor.capture());
        assertEquals(200L, captor.getValue().getSignoffId());
    }

    @Test
    void updatePermissionUsesAuthenticatedUserForEveryAction() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:warranty:update")).thenReturn(true);
        String body = "{\"warrantyId\":300,\"responsibleUserId\":31,"
                + "\"content\":\"设备无法启动\",\"attachmentRefs\":[]}";

        mockMvc.perform(post("/project/warranty/open-case").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mockMvc.perform(post("/project/warranty/start-handling").contentType(MediaType.APPLICATION_JSON)
                        .content(body)).andExpect(status().isOk());
        mockMvc.perform(post("/project/warranty/resolve").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mockMvc.perform(post("/project/warranty/close").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        verify(projectWarrantyService).openCase(eq(30L), any());
        verify(projectWarrantyService).startHandling(eq(30L), any());
        verify(projectWarrantyService).resolve(eq(30L), any());
        verify(projectWarrantyService).close(eq(30L), any());
    }

    @Test
    void createAndUpdatePermissionsDenyBeforeServiceInvocation() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:warranty:create")).thenReturn(false);
        when(permissionApi.hasAnyPermissions(30L, "project:warranty:update")).thenReturn(false);
        String body = "{\"warrantyId\":300,\"content\":\"设备无法启动\",\"attachmentRefs\":[]}";

        mockMvc.perform(post("/project/warranty/create").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signoffId\":200}")).andExpect(status().isForbidden());
        mockMvc.perform(post("/project/warranty/open-case").contentType(MediaType.APPLICATION_JSON)
                        .content(body)).andExpect(status().isForbidden());

        verifyNoInteractions(projectWarrantyService, responseAssembler);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity(securedEnabled = true)
    @Import(ProjectWarrantyController.class)
    static class RuntimeSecurityConfiguration {

        @Bean
        PermissionCommonApi permissionApi() {
            return mock(PermissionCommonApi.class);
        }

        @Bean
        ProjectWarrantyService projectWarrantyService() {
            return mock(ProjectWarrantyService.class);
        }

        @Bean
        ProjectWarrantyResponseAssembler responseAssembler() {
            return mock(ProjectWarrantyResponseAssembler.class);
        }

        @Bean
        ProjectResponseNameAssembler projectNameAssembler() {
            ProjectResponseNameAssembler assembler = mock(ProjectResponseNameAssembler.class);
            when(assembler.fill(any(ProjectWarrantyRespVO.class))).thenAnswer(returnsFirstArg());
            when(assembler.fill(any(PageResult.class))).thenAnswer(returnsFirstArg());
            return assembler;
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
