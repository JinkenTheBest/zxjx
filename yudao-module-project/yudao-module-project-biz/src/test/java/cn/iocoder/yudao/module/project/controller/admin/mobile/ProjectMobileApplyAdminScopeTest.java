package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionAssembler;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationResponseAssembler;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyService;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionOutboundQueryService;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionResponseAssembler;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectMobileApplyAdminScopeTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectMobileApplyController controller;
    @Mock private PermissionCommonApi permissionApi;
    @Mock private ProjectCostApplyService costs;
    @Mock private ProjectMaterialRequisitionService materials;
    @Mock private ProjectMaterialRequisitionOutboundQueryService outbound;
    @Mock private ProjectApplicationResponseAssembler responseAssembler;
    @Mock private ProjectApplicationActionAssembler actionAssembler;
    @Mock private ProjectMaterialRequisitionResponseAssembler materialAssembler;

    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test void adminPagesReadAllWithinTenantAndWorkersReadOwn() {
        TenantContextHolder.setTenantId(166L);
        ProjectCostApplyPageReqVO costRequest = new ProjectCostApplyPageReqVO();
        ProjectMaterialRequisitionPageReqVO materialRequest = new ProjectMaterialRequisitionPageReqVO();
        when(permissionApi.hasAnyRoles(30L, "tenant_admin", "super_admin")).thenReturn(true, false);
        when(permissionApi.hasAnyRoles(31L, "tenant_admin", "super_admin")).thenReturn(true, false);
        when(costs.getCostApplyPage(costRequest)).thenAnswer(inv -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            assertEquals(166L, TenantContextHolder.getTenantId());
            return new PageResult<>(Collections.emptyList(), 0L);
        });
        when(materials.getMaterialRequisitionPage(materialRequest)).thenAnswer(inv -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            assertEquals(166L, TenantContextHolder.getTenantId());
            return new PageResult<>(Collections.emptyList(), 0L);
        });
        when(costs.getMyCostApplyPage(30L, costRequest)).thenAnswer(inv -> {
            assertNull(DataPermissionContextHolder.get());
            return new PageResult<>(Collections.emptyList(), 0L);
        });
        when(materials.getMyMaterialRequisitionPage(31L, materialRequest)).thenAnswer(inv -> {
            assertNull(DataPermissionContextHolder.get());
            return new PageResult<>(Collections.emptyList(), 0L);
        });
        when(responseAssembler.fillCosts(any(PageResult.class))).thenAnswer(inv -> inv.getArgument(0));
        when(materialAssembler.fill(any(PageResult.class))).thenAnswer(inv -> inv.getArgument(0));
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            controller.getMyCostApplyPage(costRequest);
            controller.getMyCostApplyPage(costRequest);
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(31L);
            controller.getMyMaterialRequisitionPage(materialRequest);
            controller.getMyMaterialRequisitionPage(materialRequest);
        }
        verify(costs).getCostApplyPage(costRequest);
        verify(costs).getMyCostApplyPage(30L, costRequest);
        verify(materials).getMaterialRequisitionPage(materialRequest);
        verify(materials).getMyMaterialRequisitionPage(31L, materialRequest);
        assertNull(DataPermissionContextHolder.get());
    }

    @Test void adminReadsOtherApplicantsDetailsWhileWorkersRemainScoped() {
        TenantContextHolder.setTenantId(166L);
        when(permissionApi.hasAnyRoles(30L, "tenant_admin", "super_admin")).thenReturn(true, false);
        when(permissionApi.hasAnyRoles(31L, "tenant_admin", "super_admin")).thenReturn(true, false);
        ProjectCostApplyDO cost = ProjectCostApplyDO.builder().id(100L).applicantUserId(99L).build();
        ProjectMaterialRequisitionDO material = ProjectMaterialRequisitionDO.builder().id(200L).applicantUserId(99L).build();
        when(costs.validateCostApply(100L)).thenAnswer(inv -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            assertEquals(166L, TenantContextHolder.getTenantId());
            return cost;
        });
        when(costs.getMyCostApply(30L, 100L)).thenReturn(cost);
        when(materials.validateMaterialRequisition(200L)).thenAnswer(inv -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            assertEquals(166L, TenantContextHolder.getTenantId());
            return material;
        });
        when(materials.getMyMaterialRequisition(31L, 200L)).thenReturn(material);
        when(responseAssembler.fillCosts(any(ProjectCostApplyRespVO.class))).thenAnswer(inv -> inv.getArgument(0));
        when(actionAssembler.fillCost(anyLong(), any(ProjectCostApplyRespVO.class))).thenAnswer(inv -> inv.getArgument(1));
        when(materialAssembler.fill(any(ProjectMaterialRequisitionRespVO.class))).thenAnswer(inv -> inv.getArgument(0));
        when(actionAssembler.fillMaterial(anyLong(), any(ProjectMaterialRequisitionRespVO.class))).thenAnswer(inv -> inv.getArgument(1));
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            assertEquals(100L, controller.getMyCostApply(100L).getData().getId());
            controller.getMyCostApply(100L);
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(31L);
            assertEquals(200L, controller.getMyMaterialRequisition(200L).getData().getId());
            controller.getMyMaterialRequisition(200L);
        }
        verify(costs).validateCostApply(100L);
        verify(costs).getMyCostApply(30L, 100L);
        verify(materials).validateMaterialRequisition(200L);
        verify(materials).getMyMaterialRequisition(31L, 200L);
        assertNull(DataPermissionContextHolder.get());
    }

    @Test void versionChainsAndOutboundUseTheSameAdminBoundary() {
        TenantContextHolder.setTenantId(166L);
        when(permissionApi.hasAnyRoles(30L, "tenant_admin", "super_admin"))
                .thenReturn(true, true, true, false, false, false);
        when(costs.getCostApplyVersionChain(100L)).thenAnswer(inv -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            assertEquals(166L, TenantContextHolder.getTenantId());
            return Collections.emptyList();
        });
        when(materials.getMaterialRequisitionVersionChain(200L)).thenAnswer(inv -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            return Collections.emptyList();
        });
        when(outbound.getOutbound(200L, null)).thenAnswer(inv -> {
            assertFalse(DataPermissionContextHolder.get().enable());
            assertEquals(166L, TenantContextHolder.getTenantId());
            return null;
        });
        when(costs.getMyCostApplyVersionChain(30L, 100L)).thenReturn(Collections.emptyList());
        when(materials.getMyMaterialRequisitionVersionChain(30L, 200L)).thenReturn(Collections.emptyList());
        when(responseAssembler.fillCosts(anyList())).thenAnswer(inv -> inv.getArgument(0));
        when(materialAssembler.fill(anyList())).thenAnswer(inv -> inv.getArgument(0));
        when(actionAssembler.fillCosts(anyLong(), anyList())).thenAnswer(inv -> inv.getArgument(1));
        when(actionAssembler.fillMaterials(anyLong(), anyList())).thenAnswer(inv -> inv.getArgument(1));
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            controller.getMyCostApplyVersionChain(100L);
            controller.getMyMaterialRequisitionVersionChain(200L);
            controller.getMyMaterialRequisitionOutbound(200L);
            controller.getMyCostApplyVersionChain(100L);
            controller.getMyMaterialRequisitionVersionChain(200L);
            controller.getMyMaterialRequisitionOutbound(200L);
        }
        verify(costs).getMyCostApplyVersionChain(30L, 100L);
        verify(materials).getMyMaterialRequisitionVersionChain(30L, 200L);
        verify(outbound).getMyOutbound(30L, 200L);
        assertNull(DataPermissionContextHolder.get());
    }

    @Test void adminFailureRestoresDataPermissionContext() {
        when(permissionApi.hasAnyRoles(30L, "tenant_admin", "super_admin")).thenReturn(true);
        when(costs.validateCostApply(100L)).thenThrow(new IllegalStateException("读取失败"));
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            assertThrows(IllegalStateException.class, () -> controller.getMyCostApply(100L));
        }
        assertNull(DataPermissionContextHolder.get());
    }

    @Test void workerCannotBypassOwnerChecksForDetailsAndHistory() {
        when(permissionApi.hasAnyRoles(30L, "tenant_admin", "super_admin")).thenReturn(false);
        IllegalStateException forbidden = new IllegalStateException("申请不存在或无权查看");
        when(costs.getMyCostApply(30L, 100L)).thenThrow(forbidden);
        when(costs.getMyCostApplyVersionChain(30L, 100L)).thenThrow(forbidden);
        when(materials.getMyMaterialRequisition(30L, 200L)).thenThrow(forbidden);
        when(materials.getMyMaterialRequisitionVersionChain(30L, 200L)).thenThrow(forbidden);
        when(outbound.getMyOutbound(30L, 200L)).thenThrow(forbidden);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            assertThrows(IllegalStateException.class, () -> controller.getMyCostApply(100L));
            assertThrows(IllegalStateException.class, () -> controller.getMyCostApplyVersionChain(100L));
            assertThrows(IllegalStateException.class, () -> controller.getMyMaterialRequisition(200L));
            assertThrows(IllegalStateException.class, () -> controller.getMyMaterialRequisitionVersionChain(200L));
            assertThrows(IllegalStateException.class, () -> controller.getMyMaterialRequisitionOutbound(200L));
        }
        verify(costs, never()).validateCostApply(anyLong());
        verify(materials, never()).validateMaterialRequisition(anyLong());
        verify(outbound, never()).getOutbound(anyLong(), any());
        assertNull(DataPermissionContextHolder.get());
    }
}
