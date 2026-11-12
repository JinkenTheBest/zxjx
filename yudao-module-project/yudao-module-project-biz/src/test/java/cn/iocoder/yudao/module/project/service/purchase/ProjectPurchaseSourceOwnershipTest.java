package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.*;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.*;
import cn.iocoder.yudao.module.project.dal.mysql.plan.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.*;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ProjectPurchaseSourceOwnershipTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectPurchaseInboundService service;
    @Mock private ProjectPlanApprovalMapper planMapper;
    @Mock private ProjectPlanPurchaseItemMapper planItemMapper;
    @Mock private ProjectBaseMapper projectMapper;
    @Mock private ProjectPurchaseInboundMapper inboundMapper;
    @Mock private ProjectPurchaseInboundItemMapper itemMapper;
    @Mock private ProjectMaterialMapper materialMapper;

    @Test void groupsMixedOwnershipAndNeverUsesHeaderProjectForCompany() {
        plan();
        when(planItemMapper.selectListByPlanApprovalId(100L)).thenReturn(Arrays.asList(row(1L, "PROJECT", 10L), row(2L, "PROJECT", 20L), row(3L, "COMPANY", null)));
        when(projectMapper.selectBatchIds(anyCollection())).thenReturn(Arrays.asList(
                ProjectBaseDO.builder().id(10L).projectName("A项目").build(), ProjectBaseDO.builder().id(20L).projectName("B项目").build()));
        List<ProjectPurchasePlanProjectRespVO> result = service.planProjects(100L);
        assertEquals(3, result.size());
        ProjectPurchasePlanProjectRespVO company = result.stream().filter(r -> "COMPANY".equals(new BeanWrapperImpl(r).getPropertyValue("ownerType"))).findFirst().get();
        assertNull(company.getId()); assertEquals("公司采购", company.getProjectName());
    }

    @Test void invisibleProjectsDoNotLeakOrBlockVisibleGroupsAndCompany() {
        plan();
        when(planItemMapper.selectListByPlanApprovalId(100L)).thenReturn(Arrays.asList(row(1L, "PROJECT", 10L), row(2L, "PROJECT", 20L), row(3L, "COMPANY", null)));
        when(projectMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L).projectName("可见项目").build()));
        List<ProjectPurchasePlanProjectRespVO> result = service.planProjects(100L);
        assertEquals(2, result.size()); assertEquals(10L, result.get(0).getId()); assertNull(result.get(1).getId());
        assertEquals("可见项目", result.get(0).getProjectName()); assertEquals("公司采购", result.get(1).getProjectName());
        verify(projectMapper, never()).selectById(20L);
    }

    @Test void companySourceIsReadOnlyAndDoesNotInventInventoryQuantities() {
        plan();
        material();
        when(planItemMapper.selectListByPlanApprovalId(100L)).thenReturn(Collections.singletonList(row(3L, "COMPANY", null)));
        List<ProjectPurchasePlanItemRespVO> result = source(null, "COMPANY");
        assertEquals(1, result.size()); assertEquals(3L, result.get(0).getPlanItemId());
        assertNull(result.get(0).getProjectId()); assertNull(result.get(0).getReceivedQty()); assertNull(result.get(0).getRemainingQty());
        assertEquals(new BigDecimal("5"), result.get(0).getQty());
        assertEquals("档案规格", new BeanWrapperImpl(result.get(0)).getPropertyValue("specModel"));
        verifyNoInteractions(inboundMapper, itemMapper, projectMapper);
    }

    @Test void projectSourceRetainsReceivedQuantityAndExcludesCompanyRows() {
        ProjectPlanApprovalDO approvedPlan = plan(); projects();
        material();
        when(planItemMapper.selectListByPlanApprovalId(100L)).thenReturn(Arrays.asList(row(1L, "PROJECT", 10L), row(3L, "COMPANY", null)));
        when(inboundMapper.selectConfirmedByPlanProject(100L, 10L)).thenReturn(Collections.singletonList(ProjectPurchaseInboundDO.builder().id(8L).build()));
        when(itemMapper.selectByInboundIds(Collections.singletonList(8L))).thenReturn(Collections.singletonList(ProjectPurchaseInboundItemDO.builder().planItemId(1L).qty(new BigDecimal("2")).build()));
        List<ProjectPurchasePlanItemRespVO> result = source(10L, "PROJECT");
        assertEquals(1, result.size()); assertEquals(1L, result.get(0).getPlanItemId());
        assertEquals(new BigDecimal("2"), result.get(0).getReceivedQty());
        assertEquals(new BigDecimal("3"), result.get(0).getRemainingQty());
        assertEquals("档案规格", new BeanWrapperImpl(result.get(0)).getPropertyValue("specModel"));
        Map<Long, ProjectPlanPurchaseItemDO> approved = ReflectionTestUtils.invokeMethod(service, "approvedItems", approvedPlan, 10L);
        assertEquals(Collections.singleton(1L), approved.keySet());
    }

    @Test void sourceRejectsInvalidQueryCombinationsAndUnknownStoredOwnership() {
        assertThrows(ServiceException.class, () -> source(10L, null));
        assertThrows(ServiceException.class, () -> source(10L, "COMPANY"));
        assertThrows(ServiceException.class, () -> source(null, "PROJECT"));
        assertThrows(ServiceException.class, () -> source(null, "UNKNOWN"));
        plan();
        when(planItemMapper.selectListByPlanApprovalId(100L)).thenReturn(Collections.singletonList(row(1L, null, 10L)));
        assertThrows(ServiceException.class, () -> service.planProjects(100L));
    }

    @Test void unpricedSourceCannotBeUsedForInbound() {
        ProjectPlanApprovalDO approvedPlan = ProjectPlanApprovalDO.builder().id(100L).build(); projects();
        ProjectPlanPurchaseItemDO item = row(1L, "PROJECT", 10L); item.setUnitPrice(null);
        when(planItemMapper.selectListByPlanApprovalId(100L)).thenReturn(Collections.singletonList(item));
        ServiceException error = assertThrows(ServiceException.class,
                () -> ReflectionTestUtils.invokeMethod(service, "approvedItems", approvedPlan, 10L));
        assertTrue(error.getMessage().contains("采购入库") && error.getMessage().contains("定价"));
        verifyNoInteractions(inboundMapper, itemMapper);
    }

    private List<ProjectPurchasePlanItemRespVO> source(Long projectId, String ownerType) {
        return ReflectionTestUtils.invokeMethod(service, "planItems", 100L, projectId, ownerType);
    }
    private ProjectPlanApprovalDO plan() {
        ProjectPlanApprovalDO plan = ProjectPlanApprovalDO.builder().id(100L).projectId(10L).planType("purchase").status("approved").build();
        when(planMapper.selectByIdForUpdate(100L)).thenReturn(plan); return plan;
    }
    private void projects() {
        ProjectBaseDO a = ProjectBaseDO.builder().id(10L).projectName("A项目").build();
        ProjectBaseDO b = ProjectBaseDO.builder().id(20L).projectName("B项目").build();
        when(projectMapper.selectById(anyLong())).thenAnswer(i -> Long.valueOf(10L).equals(i.getArgument(0)) ? a : b);
    }
    private ProjectPlanPurchaseItemDO row(Long id, String type, Long projectId) {
        ProjectPlanPurchaseItemDO row = ProjectPlanPurchaseItemDO.builder().id(id).planApprovalId(100L).projectId(projectId)
                .materialId(7L).qty(new BigDecimal("5")).unitPrice(BigDecimal.ONE).build();
        new BeanWrapperImpl(row).setPropertyValue("ownerType", type); return row;
    }
    private void material() {
        when(materialMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(ProjectMaterialDO.builder()
                .id(7L).specModel("档案规格").build()));
    }
}
