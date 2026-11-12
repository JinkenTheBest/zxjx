package cn.iocoder.yudao.module.project.controller.admin.quality;

import cn.iocoder.yudao.module.project.controller.admin.mobile.ProjectMobileReworkController;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkCostRevisionReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkLaborCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkLaborPageReqVO;
import cn.iocoder.yudao.module.project.service.labor.ProjectReworkLaborService;
import cn.iocoder.yudao.module.project.service.quality.*;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableGlobalMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** 真实Spring方法安全代理；外部权限判断响应与业务服务mock，不声称HTTP/登录端到端。 */
class ProjectReworkCostPermissionTest {
    private AnnotationConfigApplicationContext context;
    @BeforeEach void setup() {
        context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("costRevisionService", mock(ProjectReworkCostRevisionService.class));
        context.getBeanFactory().registerSingleton("laborService", mock(ProjectReworkLaborService.class));
        context.getBeanFactory().registerSingleton("reworkService", mock(ProjectReworkService.class));
        context.getBeanFactory().registerSingleton("qualityResponseAssembler", mock(ProjectQualityResponseAssembler.class));
        context.getBeanFactory().registerSingleton("projectNameAssembler", mock(ProjectResponseNameAssembler.class));
        context.register(Config.class);
        context.refresh();
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("operator", "unused", "ROLE_USER"));
    }
    @AfterEach void clear() { context.close(); SecurityContextHolder.clearContext(); }

    @Test void pcAndMobileRejectMissingUpdatePermissionBeforeBusinessService() {
        ProjectReworkCostRevisionService service = context.getBean(ProjectReworkCostRevisionService.class);
        assertThrows(AccessDeniedException.class, () -> context.getBean(ProjectReworkController.class)
                .reviseCost(1L, new ProjectReworkCostRevisionReqVO()));
        assertThrows(AccessDeniedException.class, () -> context.getBean(ProjectMobileReworkController.class)
                .reviseCost(1L, new ProjectReworkCostRevisionReqVO()));
        verifyNoInteractions(service);
        assertEquals("project:rework-record:update", context.getBean(PermissionProbe.class).requested);
    }
    @Test void pcAndMobileAllowExistingUpdatePermission() {
        context.getBean(PermissionProbe.class).allowed = true;
        assertTrue(context.getBean(ProjectReworkController.class).reviseCost(1L, new ProjectReworkCostRevisionReqVO()).getData());
        assertTrue(context.getBean(ProjectMobileReworkController.class).reviseCost(1L, new ProjectReworkCostRevisionReqVO()).getData());
        verify(context.getBean(ProjectReworkCostRevisionService.class), times(2)).reviseCost(eq(1L), isNull(), any());
        assertEquals("project:rework-record:update", context.getBean(PermissionProbe.class).requested);
    }
    @Test void pcAndMobileRejectMonthlyCreateAndReviseWithoutUpdatePermission() {
        ProjectReworkController pc=context.getBean(ProjectReworkController.class);
        ProjectMobileReworkController mobile=context.getBean(ProjectMobileReworkController.class);
        assertThrows(AccessDeniedException.class,()->pc.createLabor(1L,new ProjectReworkLaborCreateReqVO()));
        assertThrows(AccessDeniedException.class,()->pc.reviseLabor(2L,new ProjectReworkCostRevisionReqVO()));
        assertThrows(AccessDeniedException.class,()->mobile.createLabor(1L,new ProjectReworkLaborCreateReqVO()));
        assertThrows(AccessDeniedException.class,()->mobile.reviseLabor(2L,new ProjectReworkCostRevisionReqVO()));
        verifyNoInteractions(context.getBean(ProjectReworkLaborService.class));
        assertEquals("project:rework-record:update",context.getBean(PermissionProbe.class).requested);
    }
    @Test void pcAndMobileAllowMonthlyWritesWithOriginalUpdatePermission() {
        context.getBean(PermissionProbe.class).allowed=true;
        ProjectReworkLaborService service=context.getBean(ProjectReworkLaborService.class);
        when(service.createLabor(eq(1L),isNull(),any())).thenReturn(9L);
        assertEquals(9L,context.getBean(ProjectReworkController.class).createLabor(1L,new ProjectReworkLaborCreateReqVO()).getData());
        assertEquals(9L,context.getBean(ProjectMobileReworkController.class).createLabor(1L,new ProjectReworkLaborCreateReqVO()).getData());
        assertTrue(context.getBean(ProjectReworkController.class).reviseLabor(9L,new ProjectReworkCostRevisionReqVO()).getData());
        assertTrue(context.getBean(ProjectMobileReworkController.class).reviseLabor(9L,new ProjectReworkCostRevisionReqVO()).getData());
        verify(service,times(2)).reviseLabor(eq(9L),isNull(),any());
        assertEquals("project:rework-record:update",context.getBean(PermissionProbe.class).requested);
    }
    @Test void monthlyReadKeepsExistingReadPathWithoutRequiringUpdatePermission() {
        ProjectReworkLaborPageReqVO request=new ProjectReworkLaborPageReqVO();request.setId(1L);
        cn.iocoder.yudao.framework.common.pojo.PageResult<cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkLaborRespVO> page=
                new cn.iocoder.yudao.framework.common.pojo.PageResult<>(java.util.Collections.emptyList(),0L);
        when(context.getBean(ProjectReworkLaborService.class).getPage(request)).thenReturn(page);
        assertSame(page,context.getBean(ProjectReworkController.class).getLaborPage(request).getData());
        assertSame(page,context.getBean(ProjectMobileReworkController.class).getLaborPage(request).getData());
        assertNull(context.getBean(PermissionProbe.class).requested);
    }
    public static class PermissionProbe {
        boolean allowed; String requested;
        public boolean hasPermission(String permission) { requested = permission; return allowed; }
    }
    @Configuration
    @EnableGlobalMethodSecurity(prePostEnabled = true, proxyTargetClass = true)
    static class Config {
        @Bean(name = "ss") PermissionProbe permissionProbe() { return new PermissionProbe(); }
        @Bean ProjectReworkController projectReworkController() { return new ProjectReworkController(); }
        @Bean ProjectMobileReworkController projectMobileReworkController() { return new ProjectMobileReworkController(); }
    }
}
