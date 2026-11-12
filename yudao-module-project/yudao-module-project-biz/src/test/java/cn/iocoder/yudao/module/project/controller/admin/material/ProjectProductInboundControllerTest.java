package cn.iocoder.yudao.module.project.controller.admin.material;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectProductInboundService;
import cn.iocoder.yudao.module.project.service.material.ProjectProductInboundDetailQueryService;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundDetailQueryMapper;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.service.material.ProjectWarehouseResponseAssembler;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectProductInboundControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectProductInboundController projectProductInboundController;

    @Mock
    private ProjectProductInboundService projectProductInboundService;

    @Mock
    private ProjectProductInboundDetailQueryMapper detailMapper;

    private ProjectProductInboundDetailQueryService detailQuery;

    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private ProjectMaterialMapper materialMapper;
    @Mock
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;

    @BeforeEach
    void setUpResponseAssembler() {
        TenantContextHolder.setTenantId(1L);
        ProjectResponseNameAssembler projectNames = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectNames, "projectBaseMapper", projectBaseMapper);
        ProjectWarehouseResponseAssembler warehouse = new ProjectWarehouseResponseAssembler();
        ReflectionTestUtils.setField(warehouse, "projectResponseNameAssembler", projectNames);
        ReflectionTestUtils.setField(warehouse, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(warehouse, "materialMapper", materialMapper);
        ReflectionTestUtils.setField(warehouse, "acceptanceRecordMapper", acceptanceRecordMapper);
        ReflectionTestUtils.setField(projectProductInboundController, "warehouseResponseAssembler", warehouse);
        detailQuery = new ProjectProductInboundDetailQueryService();
        ReflectionTestUtils.setField(detailQuery, "inboundService", projectProductInboundService);
        ReflectionTestUtils.setField(detailQuery, "mapper", detailMapper);
        ReflectionTestUtils.setField(detailQuery, "warehouseResponseAssembler", warehouse);
        ReflectionTestUtils.setField(projectProductInboundController, "detailQueryService", detailQuery);
    }

    @org.junit.jupiter.api.AfterEach
    void clearTenant() { TenantContextHolder.clear(); }

    @Test
    void testCreateProductInbound() {
        ProjectProductInboundSaveReqVO createReqVO = saveReqVO();
        when(projectProductInboundService.createProductInbound(eq(createReqVO))).thenReturn(100L);

        CommonResult<Long> result = projectProductInboundController.createProductInbound(createReqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
    }

    @Test
    void testDeleteProductInbound_usesLoginUser() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectProductInboundController.deleteProductInbound(100L);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProductInboundService).deleteProductInbound(eq(100L), eq(30L));
        }
    }

    @Test
    void testConfirmProductInbound() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectProductInboundController.confirmProductInbound(100L);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectProductInboundService).confirmProductInbound(eq(100L), eq(30L));
        }
    }

    @Test
    void testReverseProductInboundRequiresApproval() {
        cn.iocoder.yudao.framework.common.exception.ServiceException error = org.junit.jupiter.api.Assertions.assertThrows(
                cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> projectProductInboundController.reverseProductInbound(100L, "录入错误"));
        assertTrue(error.getMessage().contains("请通过入库数量冲销申请提交审批"));
        org.mockito.Mockito.verifyNoInteractions(projectProductInboundService);
    }

    @Test
    void testGetProductInbound_includesItemsAndUsesValidatePath() {
        ProjectProductInboundDO inbound = inboundDO(100L);
        ProjectProductInboundItemDO item = ProjectProductInboundItemDO.builder()
                .id(200L)
                .inboundId(100L)
                .acceptanceRecordId(400L)
                .materialId(300L)
                .productName("Repair product")
                .qty(new BigDecimal("2.0000"))
                .unitPrice(new BigDecimal("5.00"))
                .amount(new BigDecimal("10.00"))
                .build();
        item.setTenantId(1L);
        when(projectProductInboundService.validateProductInbound(eq(100L))).thenReturn(inbound);
        when(projectProductInboundService.getProductInboundItemList(eq(100L)))
                .thenReturn(Collections.singletonList(item));
        stubDocumentNames();
        when(materialMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(
                ProjectMaterialDO.builder().id(300L).materialName("物料名称").build()));
        when(acceptanceRecordMapper.selectBatchIds(anyCollection())).thenReturn(Collections.singletonList(
                ProjectAcceptanceRecordDO.builder().id(400L).acceptanceNo("YS-001").build()));

        CommonResult<ProjectProductInboundRespVO> result =
                projectProductInboundController.getProductInbound(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("RK-001", result.getData().getInboundNo());
        assertEquals(1, result.getData().getItems().size());
        assertEquals(200L, result.getData().getItems().get(0).getId());
        assertEquals(300L, result.getData().getItems().get(0).getMaterialId());
        assertEquals("物料名称", result.getData().getItems().get(0).getMaterialName());
        assertEquals("YS-001", result.getData().getItems().get(0).getAcceptanceNo());
        assertEquals("Repair product", result.getData().getItems().get(0).getProductName());
        assertEquals("维修项目", result.getData().getProjectName());
        assertEquals(30L, result.getData().getConfirmUserId());
        assertEquals("仓库确认人", result.getData().getConfirmUserName());
        assertEquals(inbound.getConfirmTime(), result.getData().getConfirmTime());
    }

    @Test
    void testGetProductInboundPage() {
        ProjectProductInboundPageReqVO pageReqVO = new ProjectProductInboundPageReqVO();
        PageResult<ProjectProductInboundDO> pageResult =
                new PageResult<>(Collections.singletonList(inboundDO(100L)), 1L);
        when(projectProductInboundService.getProductInboundPage(eq(pageReqVO))).thenReturn(pageResult);
        stubDocumentNames();

        CommonResult<PageResult<ProjectProductInboundRespVO>> result =
                projectProductInboundController.getProductInboundPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals(100L, result.getData().getList().get(0).getId());
        assertEquals("维修项目", result.getData().getList().get(0).getProjectName());
        assertEquals("仓库确认人", result.getData().getList().get(0).getConfirmUserName());
        assertEquals(pageResult.getList().get(0).getConfirmTime(), result.getData().getList().get(0).getConfirmTime());
    }

    private void stubDocumentNames() {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("仓库确认人");
        when(adminUserApi.getUserList(anyCollection())).thenReturn(Collections.singletonList(user));
        when(projectBaseMapper.selectNamesByAuthorizedIds(anyCollection())).thenReturn(Collections.singletonList(
                ProjectBaseDO.builder().id(10L).projectName("维修项目").build()));
    }

    private ProjectProductInboundSaveReqVO saveReqVO() {
        ProjectProductInboundSaveReqVO reqVO = new ProjectProductInboundSaveReqVO();
        reqVO.setInboundNo("RK-001");
        reqVO.setProjectId(10L);
        reqVO.setDeliveryUnit("Workshop");
        reqVO.setInboundDate(LocalDate.of(2026, 7, 7));
        ProjectProductInboundSaveReqVO.Item item = new ProjectProductInboundSaveReqVO.Item();
        item.setMaterialId(300L);
        item.setProductName("Repair product");
        item.setQty(new BigDecimal("2.0000"));
        reqVO.setItems(Collections.singletonList(item));
        return reqVO;
    }

    private ProjectProductInboundDO inboundDO(Long id) {
        return ProjectProductInboundDO.builder()
                .id(id)
                .inboundNo("RK-001")
                .projectId(10L)
                .totalQty(new BigDecimal("2.0000"))
                .deliveryUnit("Workshop")
                .inboundDate(LocalDate.of(2026, 7, 7))
                .status("confirmed")
                .confirmUserId(30L)
                .confirmTime(LocalDateTime.of(2026, 7, 7, 10, 11, 12))
                .build();
    }

    @Test
    void detailKeepsEightDigitOriginalPriceAtQueryBoundary() {
        // 明确单元边界：现原表仅两位，本例不代表来源8位写入链已完成。
        ProjectProductInboundItemDO item = preciseItem();
        when(projectProductInboundService.validateProductInbound(100L)).thenReturn(inboundDO(100L));
        when(projectProductInboundService.getProductInboundItemList(100L)).thenReturn(Collections.singletonList(item));
        cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO batch =
                cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO.builder()
                        .id(9007199254740993L).sourceType("product_inbound").sourceId(200L).sourceDocumentId(100L)
                        .stockLedgerId(500L).warehouseId(11L).warehouseCode("A").materialId(300L)
                        .inboundTime(LocalDate.of(2026,7,7).atStartOfDay()).inboundQty(item.getQty())
                        .originalUnitPrice(item.getUnitPrice()).effectiveUnitPrice(new BigDecimal("2.34567890")).priceVersion(1).build();
        batch.setTenantId(1L);
        cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO ledger =
                cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO.builder()
                        .id(500L).bizType("product_inbound").bizId(100L).bizItemId(200L).bizNo("RK-001").projectId(10L)
                        .materialId(300L).warehouseCode("A").direction("in").changeQty(item.getQty()).unitPrice(item.getUnitPrice()).amount(item.getAmount()).build();
        ledger.setTenantId(1L);
        when(detailMapper.selectBatches(1L,100L)).thenReturn(Collections.singletonList(batch));
        when(detailMapper.selectLedgers(1L,100L)).thenReturn(Collections.singletonList(ledger));
        ProjectProductInboundRespVO result = projectProductInboundController.getProductInbound(100L).getCheckedData();
        assertEquals("RECORDED",result.getBatchStatus());
        assertEquals("9007199254740993",result.getItems().get(0).getBatchId());
        assertEquals("1.23456789",result.getItems().get(0).getOriginalUnitPrice());
        assertEquals("2.34567890",result.getItems().get(0).getEffectiveUnitPrice());
        org.junit.jupiter.api.Assertions.assertNull(result.getItems().get(0).getBatchSpecModel());
        assertEquals(item.getAmount(),result.getItems().get(0).getAmount());
    }

    @Test
    void originalDenialPrecedesAnyBatchRead() {
        ServiceException denial = new ServiceException(403,"原单不可见");
        when(projectProductInboundService.validateProductInbound(100L)).thenThrow(denial);
        org.junit.jupiter.api.Assertions.assertSame(denial,org.junit.jupiter.api.Assertions.assertThrows(ServiceException.class,
                () -> projectProductInboundController.getProductInbound(100L)));
        org.mockito.Mockito.verifyNoInteractions(detailMapper);
    }

    @Test
    void databaseFailureHasChineseBusinessNode() {
        when(projectProductInboundService.validateProductInbound(100L)).thenReturn(inboundDO(100L));
        when(projectProductInboundService.getProductInboundItemList(100L)).thenReturn(Collections.singletonList(preciseItem()));
        when(detailMapper.selectBatches(1L,100L)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("internal sql"));
        assertEquals("验收入库详情查询失败：数据库读取失败，请联系管理员",org.junit.jupiter.api.Assertions.assertThrows(ServiceException.class,
                () -> projectProductInboundController.getProductInbound(100L)).getMessage());
    }

    @Test
    void queryHasReadOnlySnapshotAndOriginalGetPermissionContract() throws Exception {
        org.springframework.transaction.annotation.Transactional tx = ProjectProductInboundDetailQueryService.class
                .getMethod("get",Long.class).getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertTrue(tx.readOnly());assertEquals(org.springframework.transaction.annotation.Isolation.REPEATABLE_READ,tx.isolation());
        org.junit.jupiter.api.Assertions.assertNull(ProjectProductInboundController.class.getMethod("getProductInbound",Long.class)
                .getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class));
    }

    private ProjectProductInboundItemDO preciseItem() {
        ProjectProductInboundItemDO item = ProjectProductInboundItemDO.builder().id(200L).inboundId(100L).materialId(300L)
                .warehouseId(11L).warehouseCode("A").qty(new BigDecimal("2")).unitPrice(new BigDecimal("1.23456789"))
                .amount(new BigDecimal("2.46913578")).build();
        item.setTenantId(1L);return item;
    }

}
