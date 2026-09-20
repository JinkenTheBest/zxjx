package cn.iocoder.yudao.module.project.controller.admin.ai;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardRunRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardSourcePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiDashboardSourceRespVO;
import cn.iocoder.yudao.module.project.service.ai.dashboard.ProjectAiDashboardService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectAiDashboardControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAiDashboardController controller;

    @Mock
    private ProjectAiDashboardService dashboardService;

    @Test
    void shouldExposeApprovedEndpointsAndPermissions() throws Exception {
        RequestMapping requestMapping = ProjectAiDashboardController.class.getAnnotation(RequestMapping.class);
        assertEquals("/project/ai/dashboard", requestMapping.value()[0]);

        assertEndpoint("getLatest", GetMapping.class, "/latest", "project:ai:query");
        assertEndpoint("refresh", PostMapping.class, "/refresh", "project:ai:analyze");
        assertEndpoint("getRun", GetMapping.class, "/run/get", "project:ai:query", Long.class);
        assertEndpoint("getSourcePage", GetMapping.class, "/source/page", "project:ai:query",
                ProjectAiDashboardSourcePageReqVO.class);
    }

    @Test
    void shouldDelegateDashboardOperationsWithoutControllerBusinessLogic() {
        ProjectAiDashboardRespVO dashboard = new ProjectAiDashboardRespVO().setRunId("101").setStatus("success");
        ProjectAiDashboardRunRespVO run = new ProjectAiDashboardRunRespVO().setRunId("102").setStatus("pending");
        ProjectAiDashboardSourcePageReqVO sourceReq = new ProjectAiDashboardSourcePageReqVO()
                .setRunId(101L).setSectionKey("project-summary").setFindingId("project_progress:0");
        PageResult<ProjectAiDashboardSourceRespVO> sourcePage = new PageResult<>(
                Collections.singletonList(new ProjectAiDashboardSourceRespVO()
                        .setId("101:project_progress:0:0").setFindingId("project_progress:0")), 1L);
        when(dashboardService.getLatest()).thenReturn(dashboard);
        when(dashboardService.refresh()).thenReturn(run);
        when(dashboardService.getRun(102L)).thenReturn(run);
        when(dashboardService.getSourcePage(sourceReq)).thenReturn(sourcePage);

        CommonResult<ProjectAiDashboardRespVO> latestResult = controller.getLatest();
        CommonResult<ProjectAiDashboardRunRespVO> refreshResult = controller.refresh();
        CommonResult<ProjectAiDashboardRunRespVO> runResult = controller.getRun(102L);
        CommonResult<PageResult<ProjectAiDashboardSourceRespVO>> sourceResult = controller.getSourcePage(sourceReq);

        assertTrue(latestResult.isSuccess());
        assertSame(dashboard, latestResult.getData());
        assertSame(run, refreshResult.getData());
        assertSame(run, runResult.getData());
        assertSame(sourcePage, sourceResult.getData());
        verify(dashboardService).getLatest();
        verify(dashboardService).refresh();
        verify(dashboardService).getRun(102L);
        verify(dashboardService).getSourcePage(sourceReq);
    }

    private static void assertEndpoint(String methodName, Class<?> mappingType, String path,
                                       String permission, Class<?>... parameterTypes) throws Exception {
        Method method = ProjectAiDashboardController.class.getMethod(methodName, parameterTypes);
        String actualPath;
        if (mappingType == GetMapping.class) {
            actualPath = method.getAnnotation(GetMapping.class).value()[0];
        } else {
            actualPath = method.getAnnotation(PostMapping.class).value()[0];
        }
        assertEquals(path, actualPath);
        assertEquals("@ss.hasPermission('" + permission + "')",
                method.getAnnotation(PreAuthorize.class).value());
    }

}
