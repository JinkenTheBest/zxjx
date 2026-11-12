package cn.iocoder.yudao.module.project.controller.admin.warehouse;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.*;
import cn.iocoder.yudao.module.project.service.material.ProjectStockInitializationService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.bind.annotation.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import java.util.Collections;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProjectStockInitializationControllerTest {
    private AnnotationConfigApplicationContext context;
    private ProjectStockInitializationService service;
    private PermissionCommonApi permission;
    private MockMvc mvc;
    private static final String BODY = "{\"warehouseId\":\"9007199254740993\",\"materialId\":\"20\",\"quantity\":\"3\",\"unitPrice\":\"1.23456789\"}";
    @BeforeEach void setup() {
        service = mock(ProjectStockInitializationService.class); permission = mock(PermissionCommonApi.class);
        context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("initializationService", service);
        context.getBeanFactory().registerSingleton("permission", permission);
        context.register(Config.class, ProjectStockInitializationController.class); context.refresh();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new LoginUser().setId(30L).setTenantId(1L), null, Collections.emptyList()));
        when(permission.hasAnyPermissions(30L, "project:stock-initialization:create")).thenReturn(true);
        mvc = MockMvcBuilders.standaloneSetup(context.getBean(ProjectStockInitializationController.class))
                .setControllerAdvice(new Errors()).setMessageConverters(new MappingJackson2HttpMessageConverter(JsonUtils.getObjectMapper())).build();
    }
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); context.close(); }
    @Test void confirmedInitialStockHasItsOwnEndpointAndExactResponse() throws Exception {
        ProjectStockInitializationRespVO response = new ProjectStockInitializationRespVO();
        response.setInitializationId("9007199254740994"); response.setWarehouseId("9007199254740993"); response.setMaterialId("20");
        response.setBatchId("9007199254740995"); response.setStockLedgerId("9007199254740996");
        response.setQuantity("3"); response.setUnitPrice("1.23456789"); response.setAmount("3.70370367"); response.setOperatorUserId("30");
        when(service.confirm(any())).thenAnswer(call -> {
            ProjectStockInitializationReqVO req=call.getArgument(0);
            assertEquals("9007199254740993",req.getWarehouseId()); assertEquals("1.23456789",req.getUnitPrice().toPlainString()); return response;
        });
        mvc.perform(post("/project/stock-initialization/confirm").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.initializationId").isString())
                .andExpect(jsonPath("$.data.batchId").isString()).andExpect(jsonPath("$.data.stockLedgerId").isString())
                .andExpect(jsonPath("$.data.warehouseId").value("9007199254740993"))
                .andExpect(jsonPath("$.data.materialId").isString()).andExpect(jsonPath("$.data.operatorUserId").isString())
                .andExpect(jsonPath("$.data.amount").value("3.70370367"));
    }
    @Test void noInitializationPermissionRejectsBeforeService() throws Exception {
        when(permission.hasAnyPermissions(30L,"project:stock-initialization:create")).thenReturn(false);
        mvc.perform(post("/project/stock-initialization/confirm").contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
    @Test void missingLoginCannotCallTheEndpoint() throws Exception {
        SecurityContextHolder.clearContext();
        mvc.perform(post("/project/stock-initialization/confirm").contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
    @ParameterizedTest @ValueSource(strings={"0","-1","3.9","9223372036854775808","null","\"\"","\"abc\""})
    void actualJacksonRejectsInvalidWarehouseAndMaterialIds(String value) throws Exception {
        for(String field:new String[]{"warehouseId","materialId"}) {
            String body=BODY.replace(field.equals("warehouseId")?"\"warehouseId\":\"9007199254740993\"":"\"materialId\":\"20\"", "\""+field+"\":"+value);
            mvc.perform(post("/project/stock-initialization/confirm").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }
    @ParameterizedTest @ValueSource(strings={"0","-1","null","\"10000000000000000\"","\"1.000000001\"","\"1E+2147483647\""})
    void actualJacksonRejectsInvalidDecimals(String value) throws Exception {
        for(String field:new String[]{"quantity","unitPrice"}) {
            if ("unitPrice".equals(field) && "null".equals(value) || "quantity".equals(field) && "0".equals(value)) continue;
            String body=BODY.replace(field.equals("quantity")?"\"quantity\":\"3\"":"\"unitPrice\":\"1.23456789\"", "\""+field+"\":"+value);
            mvc.perform(post("/project/stock-initialization/confirm").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }
    @Test void namedRequestAcceptsAbsentOptionalPriceAndPreservesLongId() throws Exception {
        when(service.confirm(any())).thenAnswer(call -> {
            ProjectStockInitializationReqVO req=call.getArgument(0);
            assertEquals("成品甲",req.getMaterialName());assertNull(req.getMaterialId());assertNull(req.getUnitPrice());
            assertEquals("9007199254740993",req.getWarehouseId());return new ProjectStockInitializationRespVO();
        });
        mvc.perform(post("/project/stock-initialization/confirm").contentType(MediaType.APPLICATION_JSON)
                .content("{\"warehouseId\":\"9007199254740993\",\"materialName\":\"成品甲\",\"quantity\":\"3\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unitPrice").hasJsonPath()).andExpect(jsonPath("$.data.unitPrice").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.amount").hasJsonPath()).andExpect(jsonPath("$.data.amount").value(org.hamcrest.Matchers.nullValue()));
        verify(service).confirm(any());
    }
    @Test void zeroQuantityAcceptedAtHttpBoundaryAndPassedExactlyToService() throws Exception {
        when(service.confirm(any())).thenAnswer(call->{ProjectStockInitializationReqVO request=call.getArgument(0);
            assertEquals(0,BigDecimal.ZERO.compareTo(request.getQuantity()));
            ProjectStockInitializationRespVO response=new ProjectStockInitializationRespVO();response.setQuantity("0");response.setAmount("0");return response;});
        mvc.perform(post("/project/stock-initialization/confirm").contentType(MediaType.APPLICATION_JSON).content(BODY.replace("\"quantity\":\"3\"","\"quantity\":\"0\"")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.quantity").value("0")).andExpect(jsonPath("$.data.amount").value("0"));
        verify(service).confirm(any());
    }
    @Test void missingFieldsFailBeforeService() throws Exception {
        mvc.perform(post("/project/stock-initialization/confirm").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
    @Configuration @EnableMethodSecurity static class Config {
        @Bean("ss") SecurityFrameworkServiceImpl security(PermissionCommonApi permission) { return new SecurityFrameworkServiceImpl(permission); }
    }
    @RestControllerAdvice static class Errors {
        @ExceptionHandler(AccessDeniedException.class) @ResponseStatus(HttpStatus.FORBIDDEN) void denied() { }
    }
}
