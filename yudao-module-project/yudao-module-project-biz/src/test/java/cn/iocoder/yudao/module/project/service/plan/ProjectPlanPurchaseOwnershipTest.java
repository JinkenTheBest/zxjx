package cn.iocoder.yudao.module.project.service.plan;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanPurchaseItemVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanPurchaseItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanPurchaseItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectPlanPurchaseOwnershipTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectPlanPurchaseItemService service;
    @Mock private ProjectPlanPurchaseItemMapper itemMapper;
    @Mock private ProjectMaterialMapper materialMapper;
    @Mock private ProjectBaseMapper projectMapper;
    @Mock private ProjectResponseNameAssembler projectNames;

    @Test
    void missingOwnershipDoesNotInferProjectFromProjectId() {
        ProjectPlanPurchaseItemVO item = item(10L);
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.validateForApplication(Collections.singletonList(item)));
        assertTrue(error.getMessage().contains("归属"));
        verifyNoInteractions(itemMapper);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"UNKNOWN", "project", " COMPANY "})
    void rejectsMissingOrUnknownType(String type) {
        ProjectPlanPurchaseItemVO item = owned(type, 10L);
        assertThrows(ServiceException.class, () -> service.validateForApplication(Collections.singletonList(item)));
        verifyNoInteractions(itemMapper, materialMapper);
    }

    @Test void rejectsCompanyWithProjectAndProjectWithoutProject() {
        assertThrows(ServiceException.class, () -> service.validateForApplication(Collections.singletonList(owned("COMPANY", 10L))));
        assertThrows(ServiceException.class, () -> service.validateForApplication(Collections.singletonList(owned("PROJECT", null))));
        assertThrows(ServiceException.class, () -> service.validateForApplication(Collections.singletonList(owned("PROJECT", 999L))));
        verifyNoInteractions(itemMapper, materialMapper);
    }

    @Test void mixedRowsRetainExplicitOwnershipAcrossReplaceReadAndSubmit() {
        material();
        when(projectMapper.selectByIdForApplication(10L)).thenReturn(new ProjectBaseDO());
        when(projectMapper.selectByIdForApplication(20L)).thenReturn(new ProjectBaseDO());
        when(projectNames.fill(org.mockito.ArgumentMatchers.<ProjectPlanPurchaseItemVO>anyList())).thenAnswer(i -> i.getArgument(0));
        List<ProjectPlanPurchaseItemDO> saved = new ArrayList<>();
        when(itemMapper.selectListByPlanApprovalId(100L)).thenAnswer(i -> new ArrayList<>(saved));
        when(itemMapper.deleteByPlanApprovalId(100L)).thenAnswer(i -> { int size = saved.size(); saved.clear(); return size; });
        when(itemMapper.insert(org.mockito.ArgumentMatchers.any(ProjectPlanPurchaseItemDO.class))).thenAnswer(i -> {
            ProjectPlanPurchaseItemDO row = i.getArgument(0); saved.add(row); return 1;
        });
        List<ProjectPlanPurchaseItemVO> items = Arrays.asList(owned("PROJECT", 10L), owned("PROJECT", 20L), owned("COMPANY", null));
        for (ProjectPlanPurchaseItemVO item : items) new BeanWrapperImpl(item).setPropertyValue("specModel", "伪造规格");
        service.replaceItems(100L, "purchase", items);
        assertEquals(3, saved.size());
        assertEquals("COMPANY", new BeanWrapperImpl(saved.get(2)).getPropertyValue("ownerType"));
        assertNull(saved.get(2).getProjectId());
        assertEquals(100L, saved.get(2).getPlanApprovalId());
        List<ProjectPlanPurchaseItemVO> read = service.getItems(100L);
        assertEquals("档案规格", new BeanWrapperImpl(read.get(2)).getPropertyValue("specModel"));
        assertEquals("档案物料", read.get(2).getMaterialName());
        assertEquals("件", read.get(2).getUnit());
        assertDoesNotThrow(() -> service.validateForSubmit(100L, "purchase"));
        assertTrue(saved.stream().allMatch(row -> row.getUnitPrice() == null));
        service.replaceItems(100L, "purchase", Collections.singletonList(owned("COMPANY", null)));
        assertEquals(1, saved.size());
        assertNull(saved.get(0).getProjectId());
        verify(projectMapper, never()).selectByIdForApplication(null);
    }

    @Test void invalidReplacementDoesNotDeleteExistingRows() {
        assertThrows(ServiceException.class, () -> service.replaceItems(100L, "purchase", Collections.singletonList(owned("COMPANY", 10L))));
        verifyNoInteractions(itemMapper);
    }

    @Test void submitRejectsStoredMissingOwnershipRatherThanInferring() {
        when(itemMapper.selectListByPlanApprovalId(100L)).thenReturn(Collections.singletonList(ProjectPlanPurchaseItemDO.builder()
                .materialId(1L).projectId(10L).qty(BigDecimal.ONE).unitPrice(BigDecimal.ONE).build()));
        when(projectNames.fill(org.mockito.ArgumentMatchers.<ProjectPlanPurchaseItemVO>anyList())).thenAnswer(i -> i.getArgument(0));
        assertThrows(ServiceException.class, () -> service.validateForSubmit(100L, "purchase"));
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
        when(materialMapper.selectById(1L)).thenReturn(ProjectMaterialDO.builder().id(1L).status(0).build());
        ProjectPlanPurchaseItemVO item = owned("COMPANY", null);
        item.setUnitPrice(new BigDecimal(price));
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.replaceItems(100L, "purchase", Collections.singletonList(item)));
        assertTrue(error.getMessage().contains("申请阶段不能填写单价"));
        verifyNoInteractions(itemMapper);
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
        when(materialMapper.selectById(1L)).thenReturn(ProjectMaterialDO.builder().id(1L).status(0).build());
        ProjectPlanPurchaseItemVO item = owned("COMPANY", null);
        item.setQty(new BigDecimal(quantity));
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.replaceItems(100L, "purchase", Collections.singletonList(item)));
        assertTrue(error.getMessage().contains("采购数量必须为正整数"));
        verifyNoInteractions(itemMapper);
    }

    @Test void applicationAcceptsStoredIntegerWithFourDecimalPlaces() {
        when(materialMapper.selectById(1L)).thenReturn(ProjectMaterialDO.builder().id(1L).status(0).build());
        ProjectPlanPurchaseItemVO item = owned("COMPANY", null);
        item.setQty(new BigDecimal("2.0000"));
        service.validateForApplication(Collections.singletonList(item));
        assertEquals(new BigDecimal("2.0000"), item.getQty());
        assertNull(item.getUnitPrice());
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
