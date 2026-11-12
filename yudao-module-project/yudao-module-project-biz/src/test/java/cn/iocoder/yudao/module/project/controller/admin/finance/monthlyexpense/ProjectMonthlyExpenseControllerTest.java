package cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.*;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseService;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseQueryService;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.boot.test.mock.mockito.MockBean;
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
import java.util.Collections;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;

@SpringJUnitConfig(ProjectMonthlyExpenseControllerTest.Config.class)
class ProjectMonthlyExpenseControllerTest {
    @Resource private PermissionCommonApi permissions;
    @MockBean private ProjectMonthlyExpenseService service;
    @MockBean private ProjectMonthlyExpenseQueryService query;
    @Resource private ProjectMonthlyExpenseController controller;
    private MockMvc mvc;
    private final String body="{\"expenseMonth\":\"2026-10\",\"expenseType\":\"manufacturing\",\"totalAmount\":\"100.25\",\"requestId\":\"r1\"}";
    @BeforeEach void setup() {
        reset(permissions,service,query);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new LoginUser().setId(30L).setTenantId(1L).setVisitTenantId(1L).setUserType(UserTypeEnum.ADMIN.getValue()),null,Collections.emptyList()));
        mvc=MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new Errors())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(JsonUtils.getObjectMapper())).build();
    }
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    @Test void noPermissionsRejectAllRecordEndpointsWithoutCallingServices() throws Exception {
        mvc.perform(post("/project/monthly-expense/create").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(put("/project/monthly-expense/update").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"1\"}")).andExpect(status().isForbidden());
        mvc.perform(get("/project/monthly-expense/get").param("id","1")).andExpect(status().isForbidden());
        mvc.perform(get("/project/monthly-expense/page")).andExpect(status().isForbidden());
        mvc.perform(get("/project/monthly-expense/history-page").param("groupId","1")).andExpect(status().isForbidden());
        verifyNoInteractions(service,query);
    }
    @Test void createUsesAuthenticatedOperatorAndReturnsLargeIdAsString() throws Exception {
        when(permissions.hasAnyPermissions(30L,"project:monthly-expense:create")).thenReturn(true);
        when(service.create(any(),eq(30L),isNull())).thenReturn(9007199254740993L);
        mvc.perform(post("/project/monthly-expense/create").contentType(MediaType.APPLICATION_JSON)
                .content(body.replace("{","{\"operatorUserId\":999,")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isString()).andExpect(jsonPath("$.data").value("9007199254740993"));
        verify(service).create(argThat(r->new BigDecimal("100.25").equals(r.getTotalAmount())),eq(30L),isNull());
    }
    @Test void updateCarriesExpectedAmountWithoutGrantingQueryOrCreate() throws Exception {
        when(permissions.hasAnyPermissions(30L,"project:monthly-expense:update")).thenReturn(true);
        mvc.perform(put("/project/monthly-expense/update").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"9\",\"totalAmount\":\"1200.00\",\"expectedTotalAmount\":\"1000.00\",\"requestId\":\"u1\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(true));
        verify(service).update(argThat(r->r.getId()==9L && new BigDecimal("1000.00").equals(r.getExpectedTotalAmount())),eq(30L),isNull());
        mvc.perform(get("/project/monthly-expense/page")).andExpect(status().isForbidden());
    }
    @Test void queryReturnsExactStringAmountsVersionsAndSeparateMonthlyResult() throws Exception {
        when(permissions.hasAnyPermissions(30L,"project:monthly-expense:query")).thenReturn(true);
        ProjectMonthlyExpenseRespVO record=new ProjectMonthlyExpenseRespVO();record.setId("9007199254740993");record.setGroupId("9007199254740994");
        record.setTotalAmount("9999999999999999.99");record.setMonthlyTotalAmount("0.00");record.setAllocationVersion("0");record.setStatus("pending");
        ProjectMonthlyExpenseDetailRespVO result=new ProjectMonthlyExpenseDetailRespVO();result.setRecord(record);when(query.get(9L)).thenReturn(result);
        mvc.perform(get("/project/monthly-expense/get").param("id","9")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.record.id").isString()).andExpect(jsonPath("$.data.record.totalAmount").value("9999999999999999.99"))
                .andExpect(jsonPath("$.data.record.allocationVersion").isString()).andExpect(content().string(containsString("\"monthly\":null")));
    }
    @Test void historyIsMonthlyQueryAuthorizedAndPreservesGroupParameter() throws Exception {
        when(permissions.hasAnyPermissions(30L,"project:monthly-expense:query")).thenReturn(true);
        when(query.history(eq(17L),any())).thenReturn(new PageResult<>(Collections.emptyList(),0L));
        mvc.perform(get("/project/monthly-expense/history-page").param("groupId","17").param("pageNo","2").param("pageSize","5"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        verify(query).history(eq(17L),argThat(page->page.getPageNo()==2 && page.getPageSize()==5));
    }
    @Test void confirmationRequiresPermissionAndNoDeletionOrVoiding() throws Exception {
        mvc.perform(post("/project/monthly-expense/confirm").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"1\"}")).andExpect(status().isForbidden());
        mvc.perform(delete("/project/monthly-expense/delete").param("id","1")).andExpect(status().isNotFound());
        mvc.perform(post("/project/monthly-expense/void").param("id","1")).andExpect(status().isNotFound());
        verifyNoInteractions(service,query);
    }
    @Test void confirmUsesDedicatedPermissionAndAuthenticatedOperator() throws Exception {
        when(permissions.hasAnyPermissions(30L,"project:monthly-expense:confirm")).thenReturn(true);
        mvc.perform(post("/project/monthly-expense/confirm").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"9\",\"expectedTotalAmount\":\"1000.00\",\"requestId\":\"c1\",\"operatorUserId\":\"99\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(true));
        verify(service).confirm(argThat(r->r.getId()==9L && "c1".equals(r.getRequestId())
                && new BigDecimal("1000.00").equals(r.getExpectedTotalAmount())),eq(30L),isNull());
        mvc.perform(put("/project/monthly-expense/update").contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"9\"}")).andExpect(status().isForbidden());
    }
    @Configuration(proxyBeanMethods=false)
    @EnableMethodSecurity
    @Import(ProjectMonthlyExpenseController.class)
    static class Config {
        @Bean PermissionCommonApi permissions(){return mock(PermissionCommonApi.class);}
        @Bean("ss") SecurityFrameworkService ss(PermissionCommonApi api){return new SecurityFrameworkServiceImpl(api);}
    }
    @RestControllerAdvice
    static class Errors {
        @ExceptionHandler(AccessDeniedException.class) ResponseEntity<Void> denied(){return ResponseEntity.status(HttpStatus.FORBIDDEN).build();}
    }
}
