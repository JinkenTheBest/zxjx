package cn.iocoder.yudao.module.project.controller.admin.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.project.controller.admin.purchase.ProjectPurchaseInboundController;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundCompanySourceService;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundService;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundDetailQueryService;
import cn.iocoder.yudao.module.project.service.material.*;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableGlobalMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** 实际HTTP绑定、校验和Spring方法权限；业务服务替身仅用于证明边界，业务集成另测。 */
class ProjectInboundReversalControllerTest {
    AnnotationConfigApplicationContext context;
    MockMvc mvc;
    ProjectInboundReversalService reversal;
    @BeforeEach void setup(){
        context=new AnnotationConfigApplicationContext();
        reversal=mock(ProjectInboundReversalService.class);
        context.getBeanFactory().registerSingleton("reversalService",reversal);
        context.getBeanFactory().registerSingleton("service",mock(ProjectPurchaseInboundService.class));
        context.getBeanFactory().registerSingleton("companySourceService",mock(ProjectPurchaseInboundCompanySourceService.class));
        context.getBeanFactory().registerSingleton("purchaseDetailQueryService",mock(ProjectPurchaseInboundDetailQueryService.class));
        context.getBeanFactory().registerSingleton("projectProductInboundService",mock(ProjectProductInboundService.class));
        context.getBeanFactory().registerSingleton("productDetailQueryService",mock(ProjectProductInboundDetailQueryService.class));
        context.getBeanFactory().registerSingleton("warehouseResponseAssembler",mock(ProjectWarehouseResponseAssembler.class));
        context.register(Config.class);context.refresh();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(30L),null,Collections.emptyList()));
        mvc=MockMvcBuilders.standaloneSetup(context.getBean(ProjectPurchaseInboundController.class),context.getBean(ProjectProductInboundController.class)).setControllerAdvice(new Errors()).build();
    }
    @AfterEach void close(){if(context!=null)context.close();SecurityContextHolder.clearContext();}
    @Test void bothOldHttpReverseRoutesFailClearlyWithoutCallingStockService() throws Exception {
        context.getBean(Permissions.class).allowed.add("project:product-inbound:update");
        for(String route:Arrays.asList("purchase-inbound","product-inbound")){
            MvcResult result=mvc.perform(post("/project/"+route+"/reverse").param("id","100").param("reason","数量错误")).andReturn();
            assertEquals(400,result.getResponse().getStatus(),result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
            assertTrue(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8).contains("请通过入库数量冲销申请提交审批"));
        }
        verifyNoInteractions(context.getBean(ProjectPurchaseInboundService.class),context.getBean(ProjectProductInboundService.class));
    }
    @Test void originalUpdatePermissionStillGatesOldRoutes() throws Exception {
        assertEquals(403,mvc.perform(post("/project/purchase-inbound/reverse").param("id","100").param("reason","原因")).andReturn().getResponse().getStatus());
        assertEquals(403,mvc.perform(post("/project/product-inbound/reverse").param("id","100").param("reason","原因")).andReturn().getResponse().getStatus());
    }
    @Test void newControllerMustExistWithExplicitReadAndWritePermissions(){
        Class<?> controller=required("controller.admin.material.ProjectInboundReversalController");
        assertNotNull(controller.getAnnotation(RestController.class));
        Set<String> permissions=new HashSet<>();
        for(java.lang.reflect.Method method:controller.getMethods()){
            org.springframework.security.access.prepost.PreAuthorize annotation=method.getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class);
            if(annotation!=null)permissions.add(annotation.value());
        }
        assertTrue(permissions.contains("@ss.hasPermission('project:product-inbound:update')"));
        assertTrue(permissions.contains("@ss.hasPermission('project:product-inbound:query')"));
    }
    static Class<?> required(String name){try{return Class.forName("cn.iocoder.yudao.module.project."+name);}catch(ClassNotFoundException ex){throw new AssertionError("PH2-036 C2尚未实现："+name,ex);}}
    public static class Permissions {final Set<String> allowed=new HashSet<>();public boolean hasPermission(String value){return allowed.contains(value);}}
    @Configuration @EnableGlobalMethodSecurity(prePostEnabled=true,proxyTargetClass=true)
    static class Config{
        @Bean("ss") Permissions ss(){return new Permissions();}
        @Bean ProjectPurchaseInboundController purchase(){return new ProjectPurchaseInboundController();}
        @Bean ProjectProductInboundController product(){return new ProjectProductInboundController();}
    }
    @RestControllerAdvice static class Errors {
        @ExceptionHandler(AccessDeniedException.class) @ResponseStatus(org.springframework.http.HttpStatus.FORBIDDEN) Map<String,String> denied(){return Collections.singletonMap("msg","无权限");}
        @ExceptionHandler(ServiceException.class) @ResponseStatus(org.springframework.http.HttpStatus.BAD_REQUEST) Map<String,String> failure(ServiceException ex){return Collections.singletonMap("msg",ex.getMessage());}
    }
}
