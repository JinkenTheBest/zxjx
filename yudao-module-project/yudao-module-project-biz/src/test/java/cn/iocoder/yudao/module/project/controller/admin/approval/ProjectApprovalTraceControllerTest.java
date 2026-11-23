package cn.iocoder.yudao.module.project.controller.admin.approval;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTraceRespVO;
import cn.iocoder.yudao.module.project.service.approval.ProjectApprovalTraceService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectApprovalTraceControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectApprovalTraceController controller;
    @Mock
    private ProjectApprovalTraceService traceService;
    @Mock
    private PermissionCommonApi permissionApi;

    @Test
    void administratorUsesVisibleBusinessTraceForBothTypes() {
        ProjectApprovalTraceRespVO cost = new ProjectApprovalTraceRespVO();
        ProjectApprovalTraceRespVO material = new ProjectApprovalTraceRespVO();
        when(permissionApi.hasAnyRoles(11L, "tenant_admin", "super_admin")).thenReturn(true);
        when(traceService.getCostApplyTrace(11L, 31L)).thenAnswer(call -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            return cost;
        });
        when(traceService.getMaterialRequisitionTrace(11L, 32L)).thenAnswer(call -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            return material;
        });
        when(traceService.getPlanApprovalTrace(11L, 33L)).thenAnswer(call -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            return cost;
        });
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(11L);
            assertSame(cost, controller.getMyCostApplyTrace(31L).getData());
            assertSame(material, controller.getMyMaterialRequisitionTrace(32L).getData());
            assertSame(cost, controller.getPlanApprovalTrace(33L).getData());
        }
        assertNull(DataPermissionContextHolder.get());
        verify(traceService, never()).getMyCostApplyTrace(11L, 31L);
        verify(traceService, never()).getMyMaterialRequisitionTrace(11L, 32L);
    }

    @Test
    void administratorReadsMyPlanTraceWithoutDepartmentScope() {
        ProjectApprovalTraceRespVO trace = new ProjectApprovalTraceRespVO();
        when(permissionApi.hasAnyRoles(11L, "tenant_admin", "super_admin")).thenReturn(true);
        when(traceService.getPlanApprovalTrace(11L, 33L)).thenAnswer(call -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            return trace;
        });
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(11L);
            assertSame(trace, controller.getMyPlanApprovalTrace(33L).getData());
        }
        assertNull(DataPermissionContextHolder.get());
    }

    @Test
    void ordinaryUserReadsOnlyOwnPlanTrace() {
        ProjectApprovalTraceRespVO trace = new ProjectApprovalTraceRespVO();
        when(traceService.getMyPlanApprovalTrace(12L, 33L)).thenReturn(trace);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(12L);
            assertSame(trace, controller.getMyPlanApprovalTrace(33L).getData());
        }
        verify(traceService, never()).getPlanApprovalTrace(12L, 33L);
    }

    @Test
    void ordinaryUserStillUsesOwnBusinessTraceForBothTypes() {
        ProjectApprovalTraceRespVO cost = new ProjectApprovalTraceRespVO();
        ProjectApprovalTraceRespVO material = new ProjectApprovalTraceRespVO();
        when(traceService.getMyCostApplyTrace(12L, 31L)).thenReturn(cost);
        when(traceService.getMyMaterialRequisitionTrace(12L, 32L)).thenReturn(material);
        when(traceService.getPlanApprovalTrace(12L, 33L)).thenAnswer(call -> {
            assertNull(DataPermissionContextHolder.get());
            return material;
        });
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(12L);
            assertSame(cost, controller.getMyCostApplyTrace(31L).getData());
            assertSame(material, controller.getMyMaterialRequisitionTrace(32L).getData());
            assertSame(material, controller.getPlanApprovalTrace(33L).getData());
        }
        verify(traceService, never()).getCostApplyTrace(12L, 31L);
        verify(traceService, never()).getMaterialRequisitionTrace(12L, 32L);
    }
}
