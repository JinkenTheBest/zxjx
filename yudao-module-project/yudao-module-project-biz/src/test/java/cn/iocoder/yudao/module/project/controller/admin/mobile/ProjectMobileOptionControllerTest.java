package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.service.process.ProjectMyProcessProjectQuery;
import cn.iocoder.yudao.module.project.service.project.ProjectOptionQuery;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectMobileOptionControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectMobileOptionController controller;
    @Mock
    private PermissionCommonApi permissionApi;
    @Mock
    private ProjectOptionQuery projectOptionQuery;
    @Mock
    private ProjectMyProcessProjectQuery myProcessProjectQuery;

    @Test
    void adminWithReportPermissionCanSelectAllTenantProjects() {
        ProjectBasePageReqVO query = new ProjectBasePageReqVO();
        query.setProjectName("项目");
        when(permissionApi.hasAnyRoles(30L, "tenant_admin", "super_admin")).thenReturn(true);
        when(permissionApi.hasAnyPermissions(30L, "project:work-report:query")).thenReturn(true);
        when(projectOptionQuery.getProjectPage(30L, query))
                .thenReturn(new PageResult<>(Collections.singletonList(ProjectBaseDO.builder().id(101L).build()), 1L));
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            assertEquals(101L, controller.getMyProcessProjectOptionPage(query).getData().getList().get(0).getId());
            verify(myProcessProjectQuery, never()).getProjectPage(30L, query);
        }
    }

    @Test
    void adminWithoutReportPermissionKeepsOwnProjects() {
        ProjectBasePageReqVO query = new ProjectBasePageReqVO();
        when(permissionApi.hasAnyRoles(30L, "tenant_admin", "super_admin")).thenReturn(true);
        when(myProcessProjectQuery.getProjectPage(30L, query)).thenReturn(new PageResult<>(Collections.emptyList(), 0L));
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            assertEquals(0L, controller.getMyProcessProjectOptionPage(query).getData().getTotal());
            verify(projectOptionQuery, never()).getProjectPage(30L, query);
        }
    }

    @Test
    void employeeKeepsOwnProjects() {
        ProjectBasePageReqVO query = new ProjectBasePageReqVO();
        when(myProcessProjectQuery.getProjectPage(30L, query)).thenReturn(new PageResult<>(Collections.emptyList(), 0L));
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            assertEquals(0L, controller.getMyProcessProjectOptionPage(query).getData().getTotal());
            verify(myProcessProjectQuery).getProjectPage(30L, query);
            verify(projectOptionQuery, never()).getProjectPage(30L, query);
        }
    }
}
