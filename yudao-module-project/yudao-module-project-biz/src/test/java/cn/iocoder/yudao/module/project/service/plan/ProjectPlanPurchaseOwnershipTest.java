package cn.iocoder.yudao.module.project.service.plan;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanPurchaseItemVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanPurchaseItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanPurchaseItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionPolicy;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.Arrays;
import java.util.List;
import java.util.ArrayList;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectPlanPurchaseOwnershipTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectPlanPurchaseItemService service;
    @Mock private ProjectPlanPurchaseItemMapper itemMapper;
    @Mock private ProjectMaterialMapper materialMapper;
    @Mock private ProjectBaseMapper projectMapper;
    @Mock private ProjectResponseNameAssembler projectNames;

    @Test void newPurchasePersistsManualSnapshotWithoutLookingUpAnArchive() {
        ProjectPlanPurchaseItemVO item = manualItem();
        item.setMaterialName("  轴承  ");
        item.setSpecModel("  6205  ");
        item.setUnit("  套  ");
        item.setManualMaterial(false);
        ProjectPlanApprovalMapper planMapper = mock(ProjectPlanApprovalMapper.class);
        when(planMapper.insert(any(ProjectPlanApprovalDO.class))).thenAnswer(call -> {
            ProjectPlanApprovalDO header = call.getArgument(0);
            header.setId(100L);
            return 1;
        });
        when(itemMapper.insert(any(ProjectPlanPurchaseItemDO.class))).thenReturn(1);

        Long id = approvalService(planMapper).createPlanApproval(30L, 40L, purchaseRequest(item));

        assertEquals(100L, id);
        verify(planMapper).insert(argThat((ProjectPlanApprovalDO header) -> Boolean.TRUE.equals(header.getManualMaterialPurchase())));
        verify(itemMapper).insert(argThat((ProjectPlanPurchaseItemDO row) -> Boolean.TRUE.equals(row.getManualMaterial())
                && row.getMaterialId() == null
                && "轴承".equals(row.getMaterialName()) && "套".equals(row.getUnit())
                && "6205".equals(row.getSpecModel())));
        verifyNoInteractions(materialMapper);
    }

    @Test void editingManualDraftCannotAttachAnArchiveOrSwitchInputMode() {
        ProjectPlanPurchaseItemVO item = owned("COMPANY", null);
        item.setManualMaterial(false);

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.validateForApplication(Collections.singletonList(item), true));

        assertTrue(error.getMessage().contains("不能指定物料档案"));
        verifyNoInteractions(materialMapper);
    }

    @Test void newOrdinaryDraftRecordsThatItWasCreatedAfterManualPurchaseRollout() {
        ProjectPlanApprovalMapper planMapper = mock(ProjectPlanApprovalMapper.class);
        when(planMapper.insert(any(ProjectPlanApprovalDO.class))).thenAnswer(call -> {
            ProjectPlanApprovalDO header = call.getArgument(0);
            header.setId(100L);
            return 1;
        });
        when(projectMapper.selectByIdForApplicationForUpdate(10L)).thenReturn(ProjectBaseDO.builder().id(10L).build());
        ProjectPlanApprovalSaveReqVO request = new ProjectPlanApprovalSaveReqVO();
        request.setPlanNo("PH2-097");
        request.setPlanType("other");
        request.setProjectId(10L);

        assertEquals(100L, approvalService(planMapper).createPlanApproval(30L, 40L, request));

        verify(planMapper).insert(argThat((ProjectPlanApprovalDO header) -> Boolean.FALSE.equals(header.getManualMaterialPurchase())
                && Long.valueOf(10L).equals(header.getProjectId())));
        verifyNoInteractions(materialMapper);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(booleans = {false, true})
    void rowlessDraftSwitchingBackToPurchaseUsesPersistedHeaderMode(Boolean manualMarker) {
        boolean manual = manualMarker != null;
        ProjectPlanApprovalMapper planMapper = mock(ProjectPlanApprovalMapper.class);
        when(planMapper.selectByIdForUpdate(100L)).thenReturn(ProjectPlanApprovalDO.builder()
                .id(100L).planNo("PH2-097").planType("other").status("draft").manualMaterialPurchase(manualMarker).build());
        when(planMapper.updateDraft(any(ProjectPlanApprovalDO.class))).thenReturn(1);
        when(itemMapper.insert(any(ProjectPlanPurchaseItemDO.class))).thenReturn(1);
        if (!manual) {
            when(materialMapper.selectById(1L)).thenReturn(ProjectMaterialDO.builder()
                    .id(1L).status(0).materialName("存量档案").unit("件").build());
        }
        ProjectPlanPurchaseItemVO item = manual ? manualItem() : owned("COMPANY", null);
        item.setManualMaterial(!manual);
        ProjectPlanApprovalSaveReqVO request = purchaseRequest(item);
        request.setId(100L);

        approvalService(planMapper).updatePlanApproval(30L, 40L, request);

        verify(planMapper).updateDraft(argThat(header -> java.util.Objects.equals(manual ? Boolean.TRUE : null,
                header.getManualMaterialPurchase())));
        verify(itemMapper).insert(argThat((ProjectPlanPurchaseItemDO row) -> manual == row.getManualMaterial()
                && java.util.Objects.equals(manual ? null : 1L, row.getMaterialId())));
    }

    @Test void manualDetailsKeepApprovedSpecificationAfterMaterialBinding() {
        ProjectPlanPurchaseItemDO row = ProjectPlanPurchaseItemDO.builder().manualMaterial(true)
                .materialId(12L).materialName("轴承").specModel("6205").unit("套").build();
        when(itemMapper.selectListByPlanApprovalId(100L)).thenReturn(Collections.singletonList(row));
        when(projectNames.fill(org.mockito.ArgumentMatchers.<ProjectPlanPurchaseItemVO>anyList())).thenAnswer(i -> i.getArgument(0));

        ProjectPlanPurchaseItemVO response = service.getItems(100L).get(0);

        assertTrue(response.getManualMaterial());
        assertEquals("6205", response.getSpecModel());
        assertEquals("轴承", response.getMaterialName());
        assertEquals("套", response.getUnit());
        verifyNoInteractions(materialMapper);
    }

    @Test void newPurchaseRequiresSpecificationAndChecksUnitLength() {
        ProjectPlanPurchaseItemVO item = manualItem();
        item.setSpecModel("　");
        assertTrue(assertThrows(ServiceException.class, () -> service.validateForApplication(Collections.singletonList(item), true))
                .getMessage().contains("规格型号不能为空"));
        item.setSpecModel("6205");
        item.setUnit("一二三四五六七八九十一二三四五六七八九十一二三四五六七八九十一二三");
        assertTrue(assertThrows(ServiceException.class, () -> service.validateForApplication(Collections.singletonList(item), true))
                .getMessage().contains("单位不能超过32个字符"));
        verifyNoInteractions(itemMapper, materialMapper);
    }

    @Test
    void missingOwnershipDoesNotInferProjectFromProjectId() {
        ProjectPlanPurchaseItemVO item = item(10L);
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.validateForApplication(Collections.singletonList(item), true));
        assertTrue(error.getMessage().contains("归属"));
        verifyNoInteractions(itemMapper);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"UNKNOWN", "project", " COMPANY "})
    void rejectsMissingOrUnknownType(String type) {
        ProjectPlanPurchaseItemVO item = owned(type, 10L);
        assertThrows(ServiceException.class, () -> service.validateForApplication(Collections.singletonList(item), true));
        verifyNoInteractions(itemMapper, materialMapper);
    }

    @Test void rejectsCompanyWithProjectAndProjectWithoutProject() {
        assertThrows(ServiceException.class, () -> service.validateForApplication(Collections.singletonList(owned("COMPANY", 10L)), true));
        assertThrows(ServiceException.class, () -> service.validateForApplication(Collections.singletonList(owned("PROJECT", null)), true));
        assertThrows(ServiceException.class, () -> service.validateForApplication(Collections.singletonList(owned("PROJECT", 999L)), true));
        verifyNoInteractions(itemMapper, materialMapper);
    }

    @Test void mixedRowsRetainExplicitOwnershipAcrossReplaceReadAndSubmit() {
        material();
        when(projectMapper.selectByIdForApplication(10L)).thenReturn(new ProjectBaseDO());
        when(projectMapper.selectByIdForApplication(20L)).thenReturn(new ProjectBaseDO());
        when(projectNames.fill(org.mockito.ArgumentMatchers.<ProjectPlanPurchaseItemVO>anyList())).thenAnswer(i -> i.getArgument(0));
        List<ProjectPlanPurchaseItemDO> saved = new ArrayList<>();
        saved.add(ProjectPlanPurchaseItemDO.builder().materialId(1L).build());
        when(itemMapper.selectListByPlanApprovalId(100L)).thenAnswer(i -> new ArrayList<>(saved));
        when(itemMapper.deleteByPlanApprovalId(100L)).thenAnswer(i -> { int size = saved.size(); saved.clear(); return size; });
        when(itemMapper.insert(org.mockito.ArgumentMatchers.any(ProjectPlanPurchaseItemDO.class))).thenAnswer(i -> {
            ProjectPlanPurchaseItemDO row = i.getArgument(0); saved.add(row); return 1;
        });
        List<ProjectPlanPurchaseItemVO> items = Arrays.asList(owned("PROJECT", 10L), owned("PROJECT", 20L), owned("COMPANY", null));
        for (ProjectPlanPurchaseItemVO item : items) {
            item.setSpecModel("伪造规格");
            item.setManualMaterial(true);
        }
        service.replaceItems(100L, "purchase", items, false);
        assertEquals(3, saved.size());
        assertEquals("COMPANY", new BeanWrapperImpl(saved.get(2)).getPropertyValue("ownerType"));
        assertNull(saved.get(2).getProjectId());
        assertEquals(100L, saved.get(2).getPlanApprovalId());
        assertFalse(saved.get(2).getManualMaterial());
        assertNull(saved.get(2).getSpecModel());
        List<ProjectPlanPurchaseItemVO> read = service.getItems(100L);
        assertEquals("档案规格", new BeanWrapperImpl(read.get(2)).getPropertyValue("specModel"));
        assertEquals("档案物料", read.get(2).getMaterialName());
        assertEquals("件", read.get(2).getUnit());
        assertDoesNotThrow(() -> service.validateForSubmit(100L, "purchase", false));
        assertTrue(saved.stream().allMatch(row -> row.getUnitPrice() == null));
        service.replaceItems(100L, "purchase", Collections.singletonList(owned("COMPANY", null)), false);
        assertEquals(1, saved.size());
        assertNull(saved.get(0).getProjectId());
        verify(projectMapper, never()).selectByIdForApplication(null);
    }

    @Test void invalidReplacementDoesNotDeleteExistingRows() {
        assertThrows(ServiceException.class, () -> service.replaceItems(100L, "purchase", Collections.singletonList(owned("COMPANY", 10L)), false));
        verify(itemMapper, never()).deleteByPlanApprovalId(anyLong());
    }

    @Test void submitRejectsStoredMissingOwnershipRatherThanInferring() {
        when(itemMapper.selectListByPlanApprovalId(100L)).thenReturn(Collections.singletonList(ProjectPlanPurchaseItemDO.builder()
                .materialId(1L).projectId(10L).qty(BigDecimal.ONE).unitPrice(BigDecimal.ONE).build()));
        assertThrows(ServiceException.class, () -> service.validateForSubmit(100L, "purchase", false));
    }

    @Test void materialOptionEndpointsIncludeSpecificationAndUnit() {
        cn.iocoder.yudao.module.project.controller.admin.material.ProjectMaterialController controller =
                new cn.iocoder.yudao.module.project.controller.admin.material.ProjectMaterialController();
        cn.iocoder.yudao.module.project.service.material.ProjectMaterialService archives =
                mock(cn.iocoder.yudao.module.project.service.material.ProjectMaterialService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "projectMaterialService", archives);
        ProjectMaterialDO material = ProjectMaterialDO.builder().id(1L).specModel("档案规格").unit("件").build();
        when(archives.validateMaterial(1L)).thenReturn(material);
        when(archives.getMaterialPage(org.mockito.ArgumentMatchers.any())).thenReturn(
                new cn.iocoder.yudao.framework.common.pojo.PageResult<>(Collections.singletonList(material), 1L));
        assertEquals("档案规格", controller.getMaterialOption(1L).getData().getSpecModel());
        assertEquals("件", controller.getMaterialOptionPage(new cn.iocoder.yudao.framework.common.pojo.PageParam(), null, null)
                .getData().getList().get(0).getUnit());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "3.50", "-1"})
    void applicationRejectsEverySuppliedPriceBeforeReplacingRows(String price) {
        ProjectPlanPurchaseItemVO item = manualItem();
        item.setUnitPrice(new BigDecimal(price));
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.replaceItems(100L, "purchase", Collections.singletonList(item), true));
        assertTrue(error.getMessage().contains("申请阶段不能填写单价"));
        verify(itemMapper, never()).deleteByPlanApprovalId(anyLong());
    }

    private void material() {
        ProjectMaterialDO material = new ProjectMaterialDO();
        material.setStatus(0); material.setMaterialName("档案物料"); material.setUnit("件"); material.setSpecModel("档案规格");
        when(materialMapper.selectById(1L)).thenReturn(material);
        when(materialMapper.selectBatchIds(org.mockito.ArgumentMatchers.anyCollection())).thenReturn(Collections.singletonList(material));
        material.setId(1L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.125", "100000000000000"})
    void applicationRejectsInvalidIntegerQuantityBeforeReplacingRows(String quantity) {
        ProjectPlanPurchaseItemVO item = manualItem();
        item.setQty(new BigDecimal(quantity));
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.replaceItems(100L, "purchase", Collections.singletonList(item), true));
        assertTrue(error.getMessage().contains("采购数量必须为正整数"));
        verify(itemMapper, never()).deleteByPlanApprovalId(anyLong());
    }

    @Test void applicationAcceptsStoredIntegerWithFourDecimalPlaces() {
        ProjectPlanPurchaseItemVO item = manualItem();
        item.setQty(new BigDecimal("2.0000"));
        service.validateForApplication(Collections.singletonList(item), true);
        assertEquals(new BigDecimal("2.0000"), item.getQty());
        assertNull(item.getUnitPrice());
    }

    private ProjectPlanPurchaseItemVO manualItem() {
        ProjectPlanPurchaseItemVO item = owned("COMPANY", null);
        item.setMaterialId(null);
        item.setMaterialName("轴承");
        item.setSpecModel("6205");
        item.setUnit("套");
        return item;
    }

    private ProjectPlanApprovalSaveReqVO purchaseRequest(ProjectPlanPurchaseItemVO item) {
        ProjectPlanApprovalSaveReqVO request = new ProjectPlanApprovalSaveReqVO();
        request.setPlanNo("PH2-097");
        request.setPlanType("purchase");
        request.setPurchaseItems(Collections.singletonList(item));
        return request;
    }

    private ProjectPlanApprovalServiceImpl approvalService(ProjectPlanApprovalMapper planMapper) {
        ProjectPlanApprovalServiceImpl approvals = new ProjectPlanApprovalServiceImpl();
        ReflectionTestUtils.setField(approvals, "projectPlanApprovalMapper", planMapper);
        ReflectionTestUtils.setField(approvals, "projectBaseMapper", projectMapper);
        ReflectionTestUtils.setField(approvals, "purchaseItemService", service);
        ReflectionTestUtils.setField(approvals, "applicationActionPolicy", mock(ProjectApplicationActionPolicy.class));
        ReflectionTestUtils.setField(approvals, "projectCustomIndexService", mock(ProjectCustomIndexService.class));
        ReflectionTestUtils.setField(approvals, "projectOperationLogService", mock(ProjectOperationLogService.class));
        return approvals;
    }

    private ProjectPlanPurchaseItemVO owned(String type, Long projectId) {
        ProjectPlanPurchaseItemVO item = item(projectId);
        new BeanWrapperImpl(item).setPropertyValue("ownerType", type);
        return item;
    }

    private ProjectPlanPurchaseItemVO item(Long projectId) {
        ProjectPlanPurchaseItemVO item = new ProjectPlanPurchaseItemVO();
        item.setProjectId(projectId);
        item.setMaterialId(1L);
        item.setQty(new BigDecimal("2"));
        item.setUnitPrice(null);
        return item;
    }
}
