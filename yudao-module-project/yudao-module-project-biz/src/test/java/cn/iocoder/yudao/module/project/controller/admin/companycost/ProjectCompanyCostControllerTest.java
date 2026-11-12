package cn.iocoder.yudao.module.project.controller.admin.companycost;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.*;
import cn.iocoder.yudao.module.project.service.companycost.ProjectCompanyCostService;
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

@SpringJUnitConfig(ProjectCompanyCostControllerTest.Config.class)
class ProjectCompanyCostControllerTest {
    @Resource private PermissionCommonApi permissionApi;
    @Resource private ProjectCompanyCostService service;
    @Resource private ProjectCompanyCostController controller;
    private MockMvc mvc;
    private String body;
    @BeforeEach void setup() {
        reset(permissionApi, service);
        LoginUser user = new LoginUser().setId(30L).setTenantId(1L).setVisitTenantId(1L)
                .setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new Errors())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(JsonUtils.getObjectMapper().copy()
                        .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS))).build();
        body = "{\"costType\":\"临时会务\",\"amount\":\"100.25\",\"occurDate\":\"" + LocalDate.now() + "\",\"requestId\":\"r1\"}";
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void deniedCreateDoesNotReachService() throws Exception {
        mvc.perform(post("/project/company-cost/create").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
    @Test void grantedCreateUsesAuthenticatedOperator() throws Exception {
        when(permissionApi.hasAnyPermissions(30L, "project:company-cost:create")).thenReturn(true);
        when(service.create(any(), eq(30L), isNull())).thenReturn(11L);
        mvc.perform(post("/project/company-cost/create").contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("{", "{\"operatorUserId\":999,")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(11));
        verify(service).create(argThat(req -> req.getAmount().equals(new BigDecimal("100.25"))), eq(30L), isNull());
    }
    @Test void queryPermissionAndNoModificationEndpoints() throws Exception {
        mvc.perform(get("/project/company-cost/get").param("id","1")).andExpect(status().isForbidden());
        mvc.perform(get("/project/company-cost/page")).andExpect(status().isForbidden());
        mvc.perform(get("/project/company-cost/summary")).andExpect(status().isForbidden());
        mvc.perform(put("/project/company-cost/update").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isNotFound());
        mvc.perform(delete("/project/company-cost/delete").param("id","1")).andExpect(status().isNotFound());
        mvc.perform(post("/project/company-cost/confirm").param("id","1")).andExpect(status().isNotFound());
        mvc.perform(post("/project/company-cost/cancel").param("id","1")).andExpect(status().isNotFound());
        verifyNoInteractions(service);
    }
    @Test void grantedQuerySerializesDateAndExactMoney() throws Exception {
        when(permissionApi.hasAnyPermissions(30L,"project:company-cost:query")).thenReturn(true);
        ProjectCompanyCostRespVO response = new ProjectCompanyCostRespVO(); response.setId(11L);
        response.setOccurDate(LocalDate.of(2026,9,1)); response.setAmount(new BigDecimal("9999999999999999.99"));
        when(service.get(11L)).thenReturn(response);
        mvc.perform(get("/project/company-cost/get").param("id","11")).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.amount").isString())
            .andExpect(jsonPath("$.data.amount").value("9999999999999999.99"))
            .andExpect(jsonPath("$.data.occurDate").value("2026-09-01"));
    }
    @Test void summaryRequiresQueryPermissionAndSerializesMoney() throws Exception {
        when(permissionApi.hasAnyPermissions(30L,"project:company-cost:query")).thenReturn(true);
        ProjectCompanyCostSummaryRespVO response = new ProjectCompanyCostSummaryRespVO();
        response.setTotalAmount(new BigDecimal("99999999999999999.99")); response.setTotalCount(2L);
        when(service.summary(any())).thenReturn(response);
        mvc.perform(get("/project/company-cost/summary").param("startDate","2020-01-01").param("costType","水电").param("sourceType","MANUAL"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalAmount").isString())
            .andExpect(jsonPath("$.data.totalAmount").value("99999999999999999.99")).andExpect(jsonPath("$.data.totalCount").value(2));
        verify(service).summary(argThat(query -> LocalDate.of(2020,1,1).equals(query.getStartDate())
            && "水电".equals(query.getCostType()) && "MANUAL".equals(query.getSourceType())));
    }
    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity
    @Import(ProjectCompanyCostController.class)
    static class Config {
        @Bean PermissionCommonApi permissionApi() { return mock(PermissionCommonApi.class); }
        @Bean ProjectCompanyCostService service() { return mock(ProjectCompanyCostService.class); }
        @Bean("ss") SecurityFrameworkService ss(PermissionCommonApi api) { return new SecurityFrameworkServiceImpl(api); }
    }
    @RestControllerAdvice
    static class Errors {
        @ExceptionHandler(AccessDeniedException.class)
        ResponseEntity<Void> denied() { return ResponseEntity.status(HttpStatus.FORBIDDEN).build(); }
    }
}
