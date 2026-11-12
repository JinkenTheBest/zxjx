package cn.iocoder.yudao.module.project.controller.admin.labor;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.module.project.controller.admin.labor.vo.*;
import cn.iocoder.yudao.module.project.service.labor.ProjectRepairLaborService;
import org.junit.jupiter.api.*;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitConfig(ProjectRepairLaborControllerTest.Config.class)
class ProjectRepairLaborControllerTest {
    @Resource private PermissionCommonApi permissionApi;
    @Resource private ProjectRepairLaborService service;
    @Resource private ProjectRepairLaborController controller;
    private MockMvc mvc;
    private String body;
    @BeforeEach void setup() {
        reset(permissionApi, service);
        LoginUser user = new LoginUser().setId(30L).setTenantId(1L).setVisitTenantId(1L)
                .setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new Errors())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(JsonUtils.getObjectMapper())).build();
        body = "{\"projectId\":7,\"amount\":\"100.25\",\"feeDate\":\"" + LocalDate.now() + "\",\"requestId\":\"r1\"}";
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void deniedCreateDoesNotReachService() throws Exception {
        mvc.perform(post("/project/repair-labor/create").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
    @Test void grantedCreateUsesAuthenticatedOperator() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:repair-labor:create")).thenReturn(true);
        when(service.createLabor(any(), eq(30L), isNull())).thenReturn(11L);
        mvc.perform(post("/project/repair-labor/create").contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("{", "{\"operatorUserId\":999,")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(11));
        verify(service).createLabor(argThat(req -> req.getAmount().equals(new BigDecimal("100.25"))), eq(30L), isNull());
    }
    @Test void invalidAmountOrMissingFieldsRejectedBeforeService() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:repair-labor:create")).thenReturn(true);
        for (String invalid : new String[]{"{}", body.replace("100.25", "-1"), body.replace("100.25", "1.001")}) {
            mvc.perform(post("/project/repair-labor/create").contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }
    @Test void queriesKeepExactAmountsWithoutExtraFinancialPermission() throws Exception {
        ProjectRepairLaborSummaryRespVO summary = new ProjectRepairLaborSummaryRespVO();
        summary.setTotalAmount(new BigDecimal("9999999999999999.99")); summary.setLocked(false);
        when(service.getSummary(7L)).thenReturn(summary);
        ProjectRepairLaborRespVO row = new ProjectRepairLaborRespVO(); row.setAmount(summary.getTotalAmount());
        when(service.getPage(any())).thenReturn(new PageResult<>(Collections.singletonList(row), 1L));
        mvc.perform(get("/project/repair-labor/summary").param("projectId", "7"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalAmount").isString())
                .andExpect(jsonPath("$.data.totalAmount").value("9999999999999999.99"));
        mvc.perform(get("/project/repair-labor/page").param("projectId", "7"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.list[0].amount").isString());
        verifyNoInteractions(permissionApi);
    }
    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity
    @Import(ProjectRepairLaborController.class)
    static class Config {
        @Bean PermissionCommonApi permissionApi() { return mock(PermissionCommonApi.class); }
        @Bean ProjectRepairLaborService service() { return mock(ProjectRepairLaborService.class); }
        @Bean("ss") SecurityFrameworkService ss(PermissionCommonApi api) { return new SecurityFrameworkServiceImpl(api); }
    }
    @RestControllerAdvice
    static class Errors {
        @ExceptionHandler(AccessDeniedException.class)
        ResponseEntity<Void> denied() { return ResponseEntity.status(HttpStatus.FORBIDDEN).build(); }
    }
}
