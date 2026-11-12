package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationResponseAssembler;
import org.junit.jupiter.api.*;
import org.mockito.*;
import org.springframework.beans.BeanWrapperImpl;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectApprovalItemDetailTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectMaterialRequisitionResponseAssembler materials;
    @InjectMocks private ProjectInboundReversalQueryService reversals;
    @Mock private ProjectMaterialMapper materialMapper;
    @Mock private ProjectMaterialRequisitionItemMapper itemMapper;
    @Mock private ProjectApplicationResponseAssembler applicationResponseAssembler;
    @Mock private ProjectInboundReversalMapper reversalMapper;
    @Mock private ProjectPurchaseInboundItemMapper purchaseItemMapper;
    @Mock private ProjectProductInboundItemMapper productItemMapper;
    @Mock private ProjectWarehouseMapper warehouseMapper;

    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test void requisitionReturnsMaterialUnitAndSpecificationWithoutChangingQuantity() {
        ProjectMaterialRequisitionRespVO.Item item = new ProjectMaterialRequisitionRespVO.Item()
                .setMaterialId(10L).setQty(new BigDecimal("2"));
        ProjectMaterialRequisitionRespVO response = new ProjectMaterialRequisitionRespVO()
                .setId(1L).setItems(Collections.singletonList(item));
        when(itemMapper.selectListByRequisitionIds(anyList())).thenReturn(Collections.emptyList());
        when(materialMapper.selectList(any(com.baomidou.mybatisplus.core.toolkit.support.SFunction.class), anyCollection())).thenReturn(Collections.singletonList(
                ProjectMaterialDO.builder().id(10L).materialName("钢管").unit("根").specModel("DN20").build()));
        materials.fill(response);
        assertEquals("根", new BeanWrapperImpl(item).getPropertyValue("unit"));
        assertEquals("DN20", new BeanWrapperImpl(item).getPropertyValue("specModel"));
        assertEquals(new BigDecimal("2"), item.getQty());
    }

    @Test void purchaseReversalReturnsOriginalQuantityAndUnit() {
        ProjectInboundReversalDO application = application(PURCHASE_INBOUND);
        when(purchaseItemMapper.selectByInboundId(20L)).thenReturn(Collections.singletonList(
                ProjectPurchaseInboundItemDO.builder().id(3L).materialName("钢管").unit("根")
                        .warehouseId(2L).qty(new BigDecimal("5")).build()));
        Object item = firstItem(reversals.assembleAuthorizedDetail(application));
        assertEquals("钢管", new BeanWrapperImpl(item).getPropertyValue("materialName"));
        assertEquals("根", new BeanWrapperImpl(item).getPropertyValue("unit"));
        assertEquals(new BigDecimal("5"), new BeanWrapperImpl(item).getPropertyValue("quantity"));
    }

    @Test void productReversalReturnsProductSnapshotAndRejectsForeignTenant() {
        ProjectInboundReversalDO application = application(PRODUCT_INBOUND);
        when(productItemMapper.selectListByInboundId(20L)).thenReturn(Collections.singletonList(
                ProjectProductInboundItemDO.builder().id(3L).productName("泵").specModel("A1").unit("台")
                        .warehouseId(2L).qty(BigDecimal.ONE).build()));
        Object item = firstItem(reversals.assembleAuthorizedDetail(application));
        assertEquals("泵", new BeanWrapperImpl(item).getPropertyValue("materialName"));
        assertEquals("A1", new BeanWrapperImpl(item).getPropertyValue("specModel"));
        assertEquals(BigDecimal.ONE, new BeanWrapperImpl(item).getPropertyValue("quantity"));
        TenantContextHolder.setTenantId(99L);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> reversals.assembleAuthorizedDetail(application));
    }

    private ProjectInboundReversalDO application(String type) {
        TenantContextHolder.setTenantId(1L);
        ProjectInboundReversalDO application = new ProjectInboundReversalDO().setId(1L)
                .setSourceType(type).setSourceDocumentId(20L).setWarehouseId(2L);
        application.setTenantId(1L);
        ProjectWarehouseDO warehouse = new ProjectWarehouseDO().setId(2L).setName("仓库");
        warehouse.setTenantId(1L);
        when(warehouseMapper.selectById(2L)).thenReturn(warehouse);
        when(reversalMapper.history(1L, type, 20L)).thenReturn(Collections.singletonList(application));
        return application;
    }

    private Object firstItem(ProjectInboundReversalDetailRespVO response) {
        List<?> items = (List<?>) new BeanWrapperImpl(response.getApplication()).getPropertyValue("items");
        assertEquals(1, items.size());
        return items.get(0);
    }
}
