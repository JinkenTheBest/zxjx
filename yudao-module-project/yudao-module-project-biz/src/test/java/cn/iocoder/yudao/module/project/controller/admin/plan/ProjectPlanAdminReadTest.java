package cn.iocoder.yudao.module.project.controller.admin.plan;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionAssembler;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationResponseAssembler;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectPlanAdminReadTest {
    private final ProjectPlanApprovalController controller = new ProjectPlanApprovalController();
    private final PermissionCommonApi permissions = mock(PermissionCommonApi.class);
    private final ProjectPlanApprovalService plans = mock(ProjectPlanApprovalService.class);
    private final ProjectApplicationResponseAssembler responses = mock(ProjectApplicationResponseAssembler.class);
    private final ProjectApplicationActionAssembler actions = mock(ProjectApplicationActionAssembler.class);
    private final ProjectPlanPurchaseItemService items = mock(ProjectPlanPurchaseItemService.class);

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(controller, "permissionApi", permissions);
        ReflectionTestUtils.setField(controller, "projectPlanApprovalService", plans);
        ReflectionTestUtils.setField(controller, "applicationResponseAssembler", responses);
        ReflectionTestUtils.setField(controller, "applicationActionAssembler", actions);
        ReflectionTestUtils.setField(controller, "purchaseItemService", items);
        when(responses.fillPlans(any(PageResult.class))).thenAnswer(call -> call.getArgument(0));
        when(responses.fillPlans(any(ProjectPlanApprovalRespVO.class))).thenAnswer(call -> call.getArgument(0));
        when(actions.fillPlan(anyLong(), any(ProjectPlanApprovalRespVO.class))).thenAnswer(call -> call.getArgument(1));
    }

    @Test
    void adminReadsAllPlansAndPurchasesWithTenantIsolationStillActive() {
        when(permissions.hasAnyRoles(1L, "tenant_admin", "super_admin")).thenReturn(true);
        when(plans.getPlanApprovalPage(any())).thenAnswer(call -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            return new PageResult<>(Collections.singletonList(ProjectPlanApprovalDO.builder().id(9L).build()), 1L);
        });
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(1L);
            ProjectPlanApprovalPageReqVO request = new ProjectPlanApprovalPageReqVO();
            request.setPurchaseOnly(true);
            assertEquals(1L, controller.getMyPlanApprovalPage(request).getData().getTotal());
            verify(plans).getPlanApprovalPage(request);
            verify(plans, never()).getMyPlanApprovalPage(any());
            assertNull(DataPermissionContextHolder.get());
        }
    }

    @Test
    void workerStillUsesPersonalPageAndDataScope() {
        when(plans.getMyPlanApprovalPage(any())).thenAnswer(call -> {
            assertNull(DataPermissionContextHolder.get());
            return new PageResult<>(Collections.emptyList(), 0L);
        });
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(2L);
            controller.getMyPlanApprovalPage(new ProjectPlanApprovalPageReqVO());
            verify(plans).getMyPlanApprovalPage(any());
            verify(plans, never()).getPlanApprovalPage(any());
        }
    }

    @Test
    void adminCanReadOtherPlanDetailWithinCurrentTenant() {
        when(permissions.hasAnyRoles(1L, "tenant_admin", "super_admin")).thenReturn(true);
        when(plans.validatePlanApproval(9L)).thenAnswer(call -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            return ProjectPlanApprovalDO.builder().id(9L).build();
        });
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(1L);
            assertEquals(9L, controller.getMyPlanApproval(9L).getData().getId());
            assertNull(DataPermissionContextHolder.get());
        }
    }

    @Test
    void workerDetailKeepsDataScope() {
        when(plans.validateMyPlanApproval(2L, 9L)).thenAnswer(call -> {
            assertNull(DataPermissionContextHolder.get());
            return ProjectPlanApprovalDO.builder().id(9L).build();
        });
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(2L);
            assertEquals(9L, controller.getMyPlanApproval(9L).getData().getId());
            verify(plans).validateMyPlanApproval(2L, 9L);
        }
    }
}
