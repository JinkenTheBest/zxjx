package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.enums.ProjectInboundStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import static org.mockito.Mockito.lenient;
import static org.mockito.ArgumentMatchers.anyString;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_ACCEPTANCE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_ITEM_EMPTY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_QUANTITY_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectProductInboundServiceImplTest extends BaseMockitoUnitTest {

    private static final String CANONICAL_PRODUCT_INBOUND_OBJECT_CODE = "project_product_inbound";

    @InjectMocks
    private ProjectProductInboundServiceImpl projectProductInboundService;

    @Mock
    private ProjectProductInboundMapper projectProductInboundMapper;
    @Mock
    private ProjectProductInboundItemMapper projectProductInboundItemMapper;
    @Mock
    private ProjectMaterialMapper projectMaterialMapper;
    @Mock
    private ProjectStockLedgerMapper projectStockLedgerMapper;
    @Mock
    private ProjectStockBalanceService projectStockBalanceService;
    @Mock
    private ProjectFulfillmentProgressService projectFulfillmentProgressService;
    @Mock
    private ProjectCustomIndexService projectCustomIndexService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @Mock
    private ProjectWarehouseService warehouseService;

    @BeforeEach
    void selectedWarehouseFixture() {
        lenient().when(warehouseService.requireAvailable(eq(11L), anyString())).thenReturn(
                ProjectWarehouseDO.builder().id(11L).code("A01").name("成品仓").status(0).build());
    }

    @Test
    void testCreateProductInbound_successCreatesDraftAndCustomIndex() {
        ProjectProductInboundSaveReqVO createReqVO = saveReqVO("RK-001");
        doAnswer(invocation -> {
            ProjectProductInboundDO inbound = invocation.getArgument(0);
            inbound.setId(100L);
            return 1;
        }).when(projectProductInboundMapper).insert(any(ProjectProductInboundDO.class));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductInboundItemMapper.insert(any(ProjectProductInboundItemDO.class))).thenReturn(1);

        Long inboundId = projectProductInboundService.createProductInbound(createReqVO);

        assertEquals(100L, inboundId);
        ArgumentCaptor<ProjectProductInboundDO> inboundCaptor =
                ArgumentCaptor.forClass(ProjectProductInboundDO.class);
        verify(projectProductInboundMapper).insert(inboundCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), inboundCaptor.getValue().getStatus());
        verify(projectFulfillmentProgressService).lockProjectForUpdate(eq(createReqVO.getProjectId()));
        verify(projectCustomIndexService).refreshIndex(eq(ProjectBizTypeConstants.PRODUCT_INBOUND), eq(100L),
                eq(createReqVO.getCustomData()));
        ArgumentCaptor<ProjectProductInboundItemDO> itemCaptor =
                ArgumentCaptor.forClass(ProjectProductInboundItemDO.class);
        verify(projectProductInboundItemMapper).insert(itemCaptor.capture());
        assertEquals(100L, itemCaptor.getValue().getInboundId());
        assertEquals(500L, itemCaptor.getValue().getAcceptanceRecordId());
        assertBigDecimal("10.00", itemCaptor.getValue().getAmount());
    }

    @Test
    void testCreateProductInbound_referencePriceCarriesTaxSnapshot() {
        ProjectProductInboundSaveReqVO request = saveReqVO("RK-TAX");
        request.getItems().get(0).setReferencePriceSelected(true);
        request.getItems().get(0).setUnitPrice(new BigDecimal("113.00"));
        ProjectMaterialDO material = material(10L, "10.00");
        material.setReferencePrice(new BigDecimal("113.00000000"));
        material.setTaxRate(new BigDecimal("13"));
        when(projectMaterialMapper.selectById(10L)).thenReturn(material);
        doAnswer(invocation -> {
            ((ProjectProductInboundDO) invocation.getArgument(0)).setId(100L);
            return 1;
        }).when(projectProductInboundMapper).insert(any(ProjectProductInboundDO.class));
        when(projectProductInboundItemMapper.insert(any(ProjectProductInboundItemDO.class))).thenReturn(1);

        projectProductInboundService.createProductInbound(request);

        ArgumentCaptor<ProjectProductInboundItemDO> capture = ArgumentCaptor.forClass(ProjectProductInboundItemDO.class);
        verify(projectProductInboundItemMapper).insert(capture.capture());
        ProjectProductInboundItemDO saved = capture.getValue();
        assertBigDecimal("113", saved.getUnitPrice());
        assertBigDecimal("226", saved.getAmount());
        assertBigDecimal("13", saved.getTaxRate());
        assertEquals(new BigDecimal("100.00000000"), saved.getNetUnitPrice());
        assertEquals(new BigDecimal("200.00000000"), saved.getNetAmount());
    }

    @Test
    void testCreateProductInbound_projectNotExistsStopsBeforeWrites() {
        ProjectProductInboundSaveReqVO createReqVO = saveReqVO("RK-PROJECT-MISSING");
        createReqVO.setProjectId(901L);
        doThrow(exception(PROJECT_NOT_EXISTS)).when(projectFulfillmentProgressService)
                .lockProjectForUpdate(eq(901L));

        assertServiceException(() -> projectProductInboundService.createProductInbound(createReqVO),
                PROJECT_NOT_EXISTS);

        verify(projectProductInboundMapper, never()).insert(any(ProjectProductInboundDO.class));
        verify(projectProductInboundItemMapper, never()).insert(any(ProjectProductInboundItemDO.class));
        verifyNoInteractions(projectCustomIndexService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateProductInbound_mainInsertNonSingleRowStopsBeforeItemsAndIndex(int actualRows) {
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        ProjectProductInboundSaveReqVO createReqVO = saveReqVO("RK-INSERT-FAIL");
        when(projectProductInboundMapper.insert(any(ProjectProductInboundDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectProductInboundService.createProductInbound(createReqVO),
                "createProductInbound.insertInbound", actualRows, 1);

        verify(projectProductInboundItemMapper, never()).insert(any(ProjectProductInboundItemDO.class));
        verifyNoInteractions(projectCustomIndexService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateProductInbound_itemInsertNonSingleRowStopsBeforeIndex(int actualRows) {
        ProjectProductInboundSaveReqVO createReqVO = saveReqVO("RK-ITEM-INSERT-FAIL");
        doAnswer(invocation -> {
            ProjectProductInboundDO inbound = invocation.getArgument(0);
            inbound.setId(100L);
            return 1;
        }).when(projectProductInboundMapper).insert(any(ProjectProductInboundDO.class));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductInboundItemMapper.insert(any(ProjectProductInboundItemDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectProductInboundService.createProductInbound(createReqVO),
                "createProductInbound.insertItems", actualRows, 1);

        verify(projectProductInboundItemMapper).insert(any(ProjectProductInboundItemDO.class));
        verifyNoInteractions(projectCustomIndexService);
    }

    @Test
    void testCreateProductInbound_noDuplicate() {
        ProjectProductInboundSaveReqVO createReqVO = saveReqVO("RK-DUP");
        when(projectProductInboundMapper.selectByInboundNo(eq("RK-DUP"))).thenReturn(new ProjectProductInboundDO());

        assertServiceException(() -> projectProductInboundService.createProductInbound(createReqVO),
                PRODUCT_INBOUND_NO_DUPLICATE);
    }

    @Test
    void testCreateProductInbound_itemEmpty() {
        ProjectProductInboundSaveReqVO createReqVO = saveReqVO("RK-EMPTY");
        createReqVO.setItems(Collections.emptyList());

        assertServiceException(() -> projectProductInboundService.createProductInbound(createReqVO),
                PRODUCT_INBOUND_ITEM_EMPTY);
    }

    @Test
    void testCreateProductInbound_quantityMustBePositive() {
        ProjectProductInboundSaveReqVO createReqVO = saveReqVO("RK-QTY");
        createReqVO.getItems().get(0).setQty(BigDecimal.ZERO);

        assertServiceException(() -> projectProductInboundService.createProductInbound(createReqVO),
                PRODUCT_INBOUND_QUANTITY_INVALID);
        verify(projectProductInboundMapper, never()).insert(any(ProjectProductInboundDO.class));
        verify(projectProductInboundItemMapper, never()).insert(any(ProjectProductInboundItemDO.class));
    }

    @Test
    void testCreateProductInbound_acceptanceRecordRequired() {
        ProjectProductInboundSaveReqVO createReqVO = saveReqVO("RK-ACCEPTANCE");
        createReqVO.getItems().get(0).setAcceptanceRecordId(null);

        assertServiceException(() -> projectProductInboundService.createProductInbound(createReqVO),
                PRODUCT_INBOUND_ACCEPTANCE_INVALID);
        verify(projectProductInboundMapper, never()).insert(any(ProjectProductInboundDO.class));
        verify(projectProductInboundItemMapper, never()).insert(any(ProjectProductInboundItemDO.class));
    }

    @Test
    void testCreateProductInbound_materialNotExists() {
        ProjectProductInboundSaveReqVO createReqVO = saveReqVO("RK-MATERIAL");

        assertServiceException(() -> projectProductInboundService.createProductInbound(createReqVO),
                MATERIAL_NOT_EXISTS);
        verify(projectProductInboundMapper, never()).insert(any(ProjectProductInboundDO.class));
    }

    @Test
    void testUpdateProductInbound_successChecksEveryWrite() {
        Long id = 100L;
        ProjectProductInboundDO dbInbound = ProjectProductInboundDO.builder()
                .id(id)
                .inboundNo("RK-OLD")
                .status(ProjectInboundStatusEnum.DRAFT.getStatus())
                .build();
        ProjectProductInboundSaveReqVO updateReqVO = saveReqVO("RK-NEW");
        updateReqVO.setId(id);
        ProjectProductInboundItemDO oldItem = ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓").id(300L).inboundId(id).build();
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(dbInbound);
        when(projectProductInboundMapper.update(any(ProjectProductInboundDO.class), any())).thenReturn(1);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id)))
                .thenReturn(Collections.singletonList(oldItem));
        when(projectProductInboundItemMapper.deleteByInboundId(eq(id))).thenReturn(1);
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductInboundItemMapper.insert(any(ProjectProductInboundItemDO.class))).thenReturn(1);

        projectProductInboundService.updateProductInbound(updateReqVO);

        InOrder order = inOrder(projectProductInboundMapper, projectProductInboundItemMapper,
                projectMaterialMapper, projectCustomIndexService, projectFulfillmentProgressService);
        order.verify(projectProductInboundMapper).selectByIdForUpdate(eq(id));
        order.verify(projectFulfillmentProgressService).lockProjectForUpdate(eq(updateReqVO.getProjectId()));
        order.verify(projectProductInboundItemMapper).selectListByInboundId(eq(id));
        order.verify(projectMaterialMapper).selectById(eq(10L));
        order.verify(projectProductInboundMapper).update(any(ProjectProductInboundDO.class), any());
        order.verify(projectProductInboundItemMapper).deleteByInboundId(eq(id));
        order.verify(projectProductInboundItemMapper).insert(any(ProjectProductInboundItemDO.class));
        order.verify(projectCustomIndexService).refreshIndex(eq(ProjectBizTypeConstants.PRODUCT_INBOUND), eq(id),
                eq(updateReqVO.getCustomData()));
    }

    @Test
    void testUpdateProductInbound_projectNotExistsStopsBeforeWrites() {
        Long id = 100L;
        ProjectProductInboundSaveReqVO updateReqVO = saveReqVO("RK-PROJECT-MISSING");
        updateReqVO.setId(id).setProjectId(901L);
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectProductInboundDO.builder()
                .id(id).projectId(200L).status(ProjectInboundStatusEnum.DRAFT.getStatus()).build());
        doThrow(exception(PROJECT_NOT_EXISTS)).when(projectFulfillmentProgressService)
                .lockProjectForUpdate(eq(901L));

        assertServiceException(() -> projectProductInboundService.updateProductInbound(updateReqVO),
                PROJECT_NOT_EXISTS);

        verify(projectProductInboundMapper, never()).update(any(ProjectProductInboundDO.class), any());
        verify(projectProductInboundItemMapper, never()).deleteByInboundId(eq(id));
        verify(projectProductInboundItemMapper, never()).insert(any(ProjectProductInboundItemDO.class));
        verifyNoInteractions(projectCustomIndexService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateProductInbound_mainUpdateNonSingleRowStopsBeforeItemsAndIndex(int actualRows) {
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        Long id = 100L;
        ProjectProductInboundSaveReqVO updateReqVO = saveReqVO("RK-UPDATE-FAIL");
        updateReqVO.setId(id);
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectProductInboundDO.builder()
                .id(id).status(ProjectInboundStatusEnum.DRAFT.getStatus()).build());
        when(projectProductInboundMapper.update(any(ProjectProductInboundDO.class), any())).thenReturn(actualRows);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id)))
                .thenReturn(Collections.singletonList(ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓").id(300L).build()));

        assertPersistenceFailure(() -> projectProductInboundService.updateProductInbound(updateReqVO),
                "updateProductInbound.updateInbound", actualRows, 1);

        verify(projectProductInboundItemMapper, never()).deleteByInboundId(any());
        verify(projectProductInboundItemMapper, never()).insert(any(ProjectProductInboundItemDO.class));
        verifyNoInteractions(projectCustomIndexService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateProductInbound_itemDeleteMismatchStopsBeforeInsertAndIndex(int actualRows) {
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        Long id = 100L;
        ProjectProductInboundSaveReqVO updateReqVO = saveReqVO("RK-DELETE-ITEM-FAIL");
        updateReqVO.setId(id);
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectProductInboundDO.builder()
                .id(id).status(ProjectInboundStatusEnum.DRAFT.getStatus()).build());
        when(projectProductInboundMapper.update(any(ProjectProductInboundDO.class), any())).thenReturn(1);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id)))
                .thenReturn(Collections.singletonList(ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓").id(300L).build()));
        when(projectProductInboundItemMapper.deleteByInboundId(eq(id))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectProductInboundService.updateProductInbound(updateReqVO),
                "updateProductInbound.deleteItems", actualRows, 1);

        verify(projectProductInboundItemMapper, never()).insert(any(ProjectProductInboundItemDO.class));
        verifyNoInteractions(projectCustomIndexService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateProductInbound_itemInsertNonSingleRowStopsBeforeIndex(int actualRows) {
        Long id = 100L;
        ProjectProductInboundSaveReqVO updateReqVO = saveReqVO("RK-INSERT-ITEM-FAIL");
        updateReqVO.setId(id);
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectProductInboundDO.builder()
                .id(id).status(ProjectInboundStatusEnum.DRAFT.getStatus()).build());
        when(projectProductInboundMapper.update(any(ProjectProductInboundDO.class), any())).thenReturn(1);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id)))
                .thenReturn(Collections.singletonList(ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓").id(300L).build()));
        when(projectProductInboundItemMapper.deleteByInboundId(eq(id))).thenReturn(1);
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductInboundItemMapper.insert(any(ProjectProductInboundItemDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectProductInboundService.updateProductInbound(updateReqVO),
                "updateProductInbound.insertItems", actualRows, 1);

        verifyNoInteractions(projectCustomIndexService);
    }

    @Test
    void testDeleteProductInbound_successWhenDraft() {
        Long id = 100L;
        Long operatorUserId = 30L;
        ProjectProductInboundDO dbInbound = ProjectProductInboundDO.builder()
                .id(id)
                .inboundNo("RK-DELETE")
                .projectId(200L)
                .deliveryUnit("Workshop")
                .inboundDate(LocalDate.of(2026, 7, 16))
                .warehouseCode("A01")
                .warehouseName("成品仓")
                .totalQty(new BigDecimal("3.0000"))
                .status(ProjectInboundStatusEnum.DRAFT.getStatus())
                .customData(Collections.singletonMap("batch", "A"))
                .remark("待删除草稿")
                .build();
        ProjectProductInboundItemDO dbItem = ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓")
                .id(300L)
                .inboundId(id)
                .acceptanceRecordId(500L)
                .materialId(10L)
                .productName("Repair product")
                .specModel("315")
                .unit("set")
                .qty(new BigDecimal("3.0000"))
                .unitPrice(new BigDecimal("2.00"))
                .amount(new BigDecimal("6.00"))
                .remark("合格品")
                .build();
        List<ProjectProductInboundItemDO> dbItems = Collections.singletonList(dbItem);
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(dbInbound);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id))).thenReturn(dbItems);
        when(projectProductInboundItemMapper.deleteByInboundId(eq(id))).thenReturn(1);
        when(projectProductInboundMapper.deleteById(eq(id))).thenReturn(1);

        projectProductInboundService.deleteProductInbound(id, operatorUserId);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectProductInboundMapper, projectProductInboundItemMapper,
                projectCustomIndexService, projectOperationLogService);
        order.verify(projectProductInboundMapper).selectByIdForUpdate(eq(id));
        order.verify(projectProductInboundItemMapper).selectListByInboundId(eq(id));
        order.verify(projectProductInboundItemMapper).deleteByInboundId(eq(id));
        order.verify(projectProductInboundMapper).deleteById(eq(id));
        order.verify(projectCustomIndexService).deleteIndex(eq(ProjectBizTypeConstants.PRODUCT_INBOUND), eq(id));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals(CANONICAL_PRODUCT_INBOUND_OBJECT_CODE, log.getObjectCode());
        assertEquals(id, log.getBizId());
        assertEquals(200L, log.getProjectId());
        assertEquals("product_inbound_delete", log.getActionType());
        assertEquals(operatorUserId, log.getOperatorUserId());
        assertSnapshotContains(productInboundSnapshot(dbInbound, dbItems), log.getBeforeSnapshot());
        assertEquals(Collections.singletonMap("deleted", true), log.getAfterSnapshot());
    }

    @Test
    void testDeleteProductInbound_nonDraftRejectedWithoutWriteSideEffects() {
        Long id = 100L;
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectProductInboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectInboundStatusEnum.CONFIRMED.getStatus())
                .build());

        assertServiceException(() -> projectProductInboundService.deleteProductInbound(id, 30L),
                PRODUCT_INBOUND_STATUS_INVALID);

        verify(projectProductInboundMapper).selectByIdForUpdate(eq(id));
        verify(projectProductInboundItemMapper, never()).selectListByInboundId(any());
        verify(projectProductInboundItemMapper, never()).deleteByInboundId(any());
        verify(projectProductInboundMapper, never()).deleteById(any(Long.class));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteProductInbound_itemDeleteMismatchStopsBeforeMainDeleteAndSuccessEffects(int actualRows) {
        Long id = 100L;
        ProjectProductInboundDO dbInbound = ProjectProductInboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectInboundStatusEnum.DRAFT.getStatus())
                .build();
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(dbInbound);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id)))
                .thenReturn(Collections.singletonList(ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓").id(300L).build()));
        when(projectProductInboundItemMapper.deleteByInboundId(eq(id))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectProductInboundService.deleteProductInbound(id, 30L),
                "deleteProductInbound.deleteItems", actualRows, 1);

        verify(projectProductInboundMapper, never()).deleteById(any(Long.class));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteProductInbound_mainDeleteNonSingleRowFailsWithoutSuccessEffects(int actualRows) {
        Long id = 100L;
        ProjectProductInboundDO dbInbound = ProjectProductInboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectInboundStatusEnum.DRAFT.getStatus())
                .build();
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(dbInbound);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id)))
                .thenReturn(Collections.singletonList(ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓").id(300L).build()));
        when(projectProductInboundItemMapper.deleteByInboundId(eq(id))).thenReturn(1);
        when(projectProductInboundMapper.deleteById(eq(id))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectProductInboundService.deleteProductInbound(id, 30L),
                "deleteProductInbound.deleteInbound", actualRows, 1);

        verify(projectProductInboundMapper).deleteById(eq(id));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDeleteProductInbound_notExistsFailsWithoutSuccessLog() {
        Long id = 100L;

        assertServiceException(() -> projectProductInboundService.deleteProductInbound(id, 30L),
                PRODUCT_INBOUND_NOT_EXISTS);

        verify(projectProductInboundMapper).selectByIdForUpdate(eq(id));
        verify(projectProductInboundItemMapper, never()).deleteByInboundId(any());
        verify(projectProductInboundMapper, never()).deleteById(any(Long.class));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testConfirmProductInbound_successAddsStockAndWritesLedger() {
        Long id = 100L;
        Long operatorUserId = 30L;
        ProjectProductInboundDO inbound = ProjectProductInboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectProductInboundItemDO item = ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓")
                .id(300L)
                .inboundId(id)
                .acceptanceRecordId(500L)
                .materialId(10L)
                .qty(new BigDecimal("3.0000"))
                .unitPrice(new BigDecimal("2.00"))
                .amount(new BigDecimal("6.00"))
                .build();
        when(projectProductInboundMapper.selectById(eq(id))).thenReturn(inbound);
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(inbound);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id))).thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductInboundMapper.updateById(any(ProjectProductInboundDO.class))).thenReturn(1);

        projectProductInboundService.confirmProductInbound(id, operatorUserId);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectProductInboundMapper, projectFulfillmentProgressService,
                projectStockBalanceService, projectOperationLogService);
        order.verify(projectProductInboundMapper).selectById(eq(id));
        order.verify(projectFulfillmentProgressService).lockProjectForUpdate(eq(200L));
        order.verify(projectProductInboundMapper).selectByIdForUpdate(eq(id));
        order.verify(projectFulfillmentProgressService).validateInboundReady(eq(200L),
                eq(Collections.singletonList(item)));
        order.verify(projectStockBalanceService).increaseStock(any(ProjectStockAdjustReqDTO.class));
        order.verify(projectProductInboundMapper).updateById(any(ProjectProductInboundDO.class));
        order.verify(projectFulfillmentProgressService).reconcileAfterInbound(eq(200L), eq(30L));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        verify(projectFulfillmentProgressService).validateInboundReady(eq(200L),
                eq(Collections.singletonList(item)));
        ArgumentCaptor<ProjectStockAdjustReqDTO> stockCaptor = ArgumentCaptor.forClass(ProjectStockAdjustReqDTO.class);
        verify(projectStockBalanceService).increaseStock(stockCaptor.capture());
        assertEquals(ProjectBizTypeConstants.PRODUCT_INBOUND, stockCaptor.getValue().getBizType());
        assertEquals("product_inbound:100:300", stockCaptor.getValue().getIdempotencyKey());
        assertEquals(id, stockCaptor.getValue().getBizId());
        assertEquals(300L, stockCaptor.getValue().getBizItemId());
        assertBigDecimal("3.0000", stockCaptor.getValue().getQty());
        verify(projectMaterialMapper, never()).updateById(any(ProjectMaterialDO.class));
        ArgumentCaptor<ProjectProductInboundDO> inboundCaptor =
                ArgumentCaptor.forClass(ProjectProductInboundDO.class);
        verify(projectProductInboundMapper).updateById(inboundCaptor.capture());
        assertEquals(ProjectInboundStatusEnum.CONFIRMED.getStatus(), inboundCaptor.getValue().getStatus());
        verify(projectFulfillmentProgressService).reconcileAfterInbound(eq(200L), eq(30L));
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals(CANONICAL_PRODUCT_INBOUND_OBJECT_CODE, log.getObjectCode());
        assertEquals(id, log.getBizId());
        assertEquals(200L, log.getProjectId());
        assertEquals("product_inbound_confirm", log.getActionType());
        assertEquals(operatorUserId, log.getOperatorUserId());
        assertEquals(ProjectInboundStatusEnum.DRAFT.getStatus(), log.getBeforeSnapshot().get("status"));
        assertEquals(ProjectInboundStatusEnum.CONFIRMED.getStatus(), log.getAfterSnapshot().get("status"));
    }

    @Test
    void testConfirmProductInbound_zeroAffectedRowsFailsBeforeReconcileAndSuccessLog() {
        Long id = 100L;
        ProjectProductInboundDO inbound = ProjectProductInboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectInboundStatusEnum.DRAFT.getStatus())
                .build();
        ProjectProductInboundItemDO item = ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓")
                .id(300L)
                .inboundId(id)
                .acceptanceRecordId(500L)
                .materialId(10L)
                .qty(new BigDecimal("3.0000"))
                .build();
        when(projectProductInboundMapper.selectById(eq(id))).thenReturn(inbound);
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(inbound);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductInboundMapper.updateById(any(ProjectProductInboundDO.class))).thenReturn(0);

        assertServiceException(() -> projectProductInboundService.confirmProductInbound(id, 30L),
                PRODUCT_INBOUND_STATUS_INVALID);

        verify(projectStockBalanceService).increaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductInboundMapper).updateById(any(ProjectProductInboundDO.class));
        verify(projectFulfillmentProgressService, never()).reconcileAfterInbound(any(), any());
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testConfirmProductInbound_multipleAffectedRowsFailsBeforeReconcileAndSuccessLog() {
        Long id = 100L;
        ProjectProductInboundDO inbound = ProjectProductInboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectInboundStatusEnum.DRAFT.getStatus())
                .build();
        ProjectProductInboundItemDO item = ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓")
                .id(300L)
                .inboundId(id)
                .acceptanceRecordId(500L)
                .materialId(10L)
                .qty(new BigDecimal("3.0000"))
                .build();
        when(projectProductInboundMapper.selectById(eq(id))).thenReturn(inbound);
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(inbound);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductInboundMapper.updateById(any(ProjectProductInboundDO.class))).thenReturn(2);

        assertServiceException(() -> projectProductInboundService.confirmProductInbound(id, 30L),
                PRODUCT_INBOUND_STATUS_INVALID);

        verify(projectStockBalanceService).increaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductInboundMapper).updateById(any(ProjectProductInboundDO.class));
        verify(projectFulfillmentProgressService, never()).reconcileAfterInbound(any(), any());
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testConfirmProductInbound_stockFailureStopsDocumentUpdateReconcileAndSuccessLog() {
        Long id = 100L;
        ProjectProductInboundDO inbound = ProjectProductInboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectInboundStatusEnum.DRAFT.getStatus())
                .build();
        ProjectProductInboundItemDO item = ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓")
                .id(300L)
                .inboundId(id)
                .acceptanceRecordId(500L)
                .materialId(10L)
                .qty(new BigDecimal("3.0000"))
                .build();
        IllegalStateException stockFailure = new IllegalStateException("库存余额写入失败");
        when(projectProductInboundMapper.selectById(eq(id))).thenReturn(inbound);
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(inbound);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        doThrow(stockFailure).when(projectStockBalanceService)
                .increaseStock(any(ProjectStockAdjustReqDTO.class));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> projectProductInboundService.confirmProductInbound(id, 30L));

        assertEquals("库存余额写入失败", exception.getMessage());
        verify(projectStockBalanceService).increaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductInboundMapper, never()).updateById(any(ProjectProductInboundDO.class));
        verify(projectFulfillmentProgressService, never()).reconcileAfterInbound(any(), any());
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testConfirmProductInbound_capacityFailureHasNoStockOrDocumentSideEffect() {
        Long id = 100L;
        ProjectProductInboundDO inbound = ProjectProductInboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectInboundStatusEnum.DRAFT.getStatus())
                .build();
        ProjectProductInboundItemDO item = ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓")
                .id(300L)
                .inboundId(id)
                .acceptanceRecordId(500L)
                .materialId(10L)
                .qty(new BigDecimal("41.0000"))
                .build();
        when(projectProductInboundMapper.selectById(eq(id))).thenReturn(inbound);
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(inbound);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        doThrow(exception(PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH))
                .when(projectFulfillmentProgressService)
                .validateInboundReady(eq(200L), eq(Collections.singletonList(item)));

        assertServiceException(() -> projectProductInboundService.confirmProductInbound(id, 30L),
                PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH);
        verify(projectStockBalanceService, never()).increaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductInboundMapper, never()).updateById(any(ProjectProductInboundDO.class));
        verify(projectFulfillmentProgressService, never()).reconcileAfterInbound(any(), any());
    }

    @Test
    void testConfirmProductInbound_statusInvalid() {
        Long id = 100L;
        when(projectProductInboundMapper.selectById(eq(id))).thenReturn(ProjectProductInboundDO.builder()
                .id(id)
                .status(ProjectInboundStatusEnum.REVERSED.getStatus())
                .build());

        assertServiceException(() -> projectProductInboundService.confirmProductInbound(id, 30L),
                PRODUCT_INBOUND_STATUS_INVALID);
    }

    @Test
    void testConfirmProductInbound_idempotentWithExistingLedger() {
        Long id = 100L;
        when(projectProductInboundMapper.selectById(eq(id))).thenReturn(ProjectProductInboundDO.builder()
                .id(id)
                .status(ProjectInboundStatusEnum.CONFIRMED.getStatus())
                .build());

        projectProductInboundService.confirmProductInbound(id, 30L);

        verify(projectMaterialMapper, never()).updateById(any(ProjectMaterialDO.class));
        verify(projectStockBalanceService, never()).increaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductInboundMapper, never()).updateById(any(ProjectProductInboundDO.class));
        verify(projectFulfillmentProgressService, never()).validateInboundReady(any(), any());
        verify(projectFulfillmentProgressService, never()).reconcileAfterInbound(any(), any());
    }

    @Test
    void testConfirmProductInbound_projectChangedWhileWaitingForLock() {
        Long id = 100L;
        when(projectProductInboundMapper.selectById(eq(id))).thenReturn(ProjectProductInboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectInboundStatusEnum.DRAFT.getStatus())
                .build());
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectProductInboundDO.builder()
                .id(id)
                .projectId(201L)
                .status(ProjectInboundStatusEnum.DRAFT.getStatus())
                .build());

        assertServiceException(() -> projectProductInboundService.confirmProductInbound(id, 30L),
                PRODUCT_INBOUND_STATUS_INVALID);

        verify(projectFulfillmentProgressService).lockProjectForUpdate(eq(200L));
        verify(projectProductInboundItemMapper, never()).selectListByInboundId(any());
        verify(projectStockBalanceService, never()).increaseStock(any(ProjectStockAdjustReqDTO.class));
    }

    @Test
    void testReverseProductInbound_successDeductsBalanceAndMarksReversed() {
        Long id = 100L;
        ProjectProductInboundDO inbound = ProjectProductInboundDO.builder()
                .id(id)
                .inboundNo("RK-001")
                .projectId(200L)
                .warehouseCode("A01")
                .warehouseName("成品仓")
                .status(ProjectInboundStatusEnum.CONFIRMED.getStatus())
                .build();
        ProjectProductInboundItemDO item = ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓")
                .id(300L)
                .inboundId(id)
                .acceptanceRecordId(500L)
                .materialId(10L)
                .qty(new BigDecimal("3.0000"))
                .unit("台")
                .unitPrice(new BigDecimal("2.00"))
                .amount(new BigDecimal("6.00"))
                .build();
        when(projectProductInboundMapper.selectById(eq(id))).thenReturn(inbound);
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(inbound);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id))).thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductInboundMapper.updateById(any(ProjectProductInboundDO.class))).thenReturn(1);

        Long operatorUserId = 30L;
        projectProductInboundService.reverseProductInbound(id, operatorUserId, "录入错误");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectProductInboundMapper, projectFulfillmentProgressService,
                projectStockBalanceService, projectOperationLogService);
        order.verify(projectProductInboundMapper).selectById(eq(id));
        order.verify(projectFulfillmentProgressService).lockProjectForUpdate(eq(200L));
        order.verify(projectProductInboundMapper).selectByIdForUpdate(eq(id));
        order.verify(projectStockBalanceService).decreaseStock(any(ProjectStockAdjustReqDTO.class));
        order.verify(projectProductInboundMapper).updateById(any(ProjectProductInboundDO.class));
        order.verify(projectFulfillmentProgressService).reconcileAfterInbound(eq(200L), eq(30L));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ArgumentCaptor<ProjectStockAdjustReqDTO> stockCaptor = ArgumentCaptor.forClass(ProjectStockAdjustReqDTO.class);
        verify(projectStockBalanceService).decreaseStock(stockCaptor.capture());
        assertEquals(ProjectBizTypeConstants.PRODUCT_INBOUND, stockCaptor.getValue().getBizType());
        assertEquals("reverse:product_inbound:100:300", stockCaptor.getValue().getIdempotencyKey());
        assertEquals(Boolean.TRUE, stockCaptor.getValue().getReverseFlag());
        assertEquals(null, stockCaptor.getValue().getReverseSourceId());
        assertEquals("product_inbound:100:300", stockCaptor.getValue().getReverseSourceIdempotencyKey());
        assertBigDecimal("3.0000", stockCaptor.getValue().getQty());

        ArgumentCaptor<ProjectProductInboundDO> inboundCaptor =
                ArgumentCaptor.forClass(ProjectProductInboundDO.class);
        verify(projectProductInboundMapper).updateById(inboundCaptor.capture());
        assertEquals(ProjectInboundStatusEnum.REVERSED.getStatus(), inboundCaptor.getValue().getStatus());
        assertEquals(Boolean.TRUE, inboundCaptor.getValue().getReversed());
        assertEquals("录入错误", inboundCaptor.getValue().getReverseReason());
        verify(projectFulfillmentProgressService).reconcileAfterInbound(eq(200L), eq(30L));
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals(CANONICAL_PRODUCT_INBOUND_OBJECT_CODE, log.getObjectCode());
        assertEquals(id, log.getBizId());
        assertEquals(200L, log.getProjectId());
        assertEquals("product_inbound_reverse", log.getActionType());
        assertEquals(operatorUserId, log.getOperatorUserId());
        assertEquals("录入错误", log.getReason());
        assertEquals(ProjectInboundStatusEnum.CONFIRMED.getStatus(), log.getBeforeSnapshot().get("status"));
        assertEquals(ProjectInboundStatusEnum.REVERSED.getStatus(), log.getAfterSnapshot().get("status"));
    }

    @Test
    void testReverseProductInbound_zeroAffectedRowsFailsBeforeReconcileAndSuccessLog() {
        Long id = 100L;
        ProjectProductInboundDO inbound = ProjectProductInboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectInboundStatusEnum.CONFIRMED.getStatus())
                .build();
        ProjectProductInboundItemDO item = ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓")
                .id(300L)
                .inboundId(id)
                .acceptanceRecordId(500L)
                .materialId(10L)
                .qty(new BigDecimal("3.0000"))
                .build();
        when(projectProductInboundMapper.selectById(eq(id))).thenReturn(inbound);
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(inbound);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductInboundMapper.updateById(any(ProjectProductInboundDO.class))).thenReturn(0);

        assertServiceException(() -> projectProductInboundService.reverseProductInbound(id, 30L, "录入错误"),
                PRODUCT_INBOUND_STATUS_INVALID);

        verify(projectStockBalanceService).decreaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductInboundMapper).updateById(any(ProjectProductInboundDO.class));
        verify(projectFulfillmentProgressService, never()).reconcileAfterInbound(any(), any());
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testReverseProductInbound_multipleAffectedRowsFailsBeforeReconcileAndSuccessLog() {
        Long id = 100L;
        ProjectProductInboundDO inbound = ProjectProductInboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectInboundStatusEnum.CONFIRMED.getStatus())
                .build();
        ProjectProductInboundItemDO item = ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓")
                .id(300L)
                .inboundId(id)
                .acceptanceRecordId(500L)
                .materialId(10L)
                .qty(new BigDecimal("3.0000"))
                .build();
        when(projectProductInboundMapper.selectById(eq(id))).thenReturn(inbound);
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(inbound);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductInboundMapper.updateById(any(ProjectProductInboundDO.class))).thenReturn(2);

        assertServiceException(() -> projectProductInboundService.reverseProductInbound(id, 30L, "录入错误"),
                PRODUCT_INBOUND_STATUS_INVALID);

        verify(projectStockBalanceService).decreaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductInboundMapper).updateById(any(ProjectProductInboundDO.class));
        verify(projectFulfillmentProgressService, never()).reconcileAfterInbound(any(), any());
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testReverseProductInbound_stockFailureStopsDocumentUpdateReconcileAndSuccessLog() {
        Long id = 100L;
        ProjectProductInboundDO inbound = ProjectProductInboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectInboundStatusEnum.CONFIRMED.getStatus())
                .build();
        ProjectProductInboundItemDO item = ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓")
                .id(300L)
                .inboundId(id)
                .acceptanceRecordId(500L)
                .materialId(10L)
                .qty(new BigDecimal("3.0000"))
                .build();
        IllegalStateException stockFailure = new IllegalStateException("库存扣减写入失败");
        when(projectProductInboundMapper.selectById(eq(id))).thenReturn(inbound);
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(inbound);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        doThrow(stockFailure).when(projectStockBalanceService)
                .decreaseStock(any(ProjectStockAdjustReqDTO.class));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> projectProductInboundService.reverseProductInbound(id, 30L, "录入错误"));

        assertEquals("库存扣减写入失败", exception.getMessage());
        verify(projectStockBalanceService).decreaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductInboundMapper, never()).updateById(any(ProjectProductInboundDO.class));
        verify(projectFulfillmentProgressService, never()).reconcileAfterInbound(any(), any());
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testReverseProductInbound_reason500SupplementaryCodePointsCompletesSuccessfully() {
        Long id = 100L;
        String reason = supplementaryPlaneText(500);
        ProjectProductInboundDO inbound = ProjectProductInboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectInboundStatusEnum.CONFIRMED.getStatus())
                .build();
        ProjectProductInboundItemDO item = ProjectProductInboundItemDO.builder().warehouseId(11L).warehouseCode("A01").warehouseName("成品仓")
                .id(300L)
                .inboundId(id)
                .acceptanceRecordId(500L)
                .materialId(10L)
                .qty(new BigDecimal("3.0000"))
                .build();
        when(projectProductInboundMapper.selectById(eq(id))).thenReturn(inbound);
        when(projectProductInboundMapper.selectByIdForUpdate(eq(id))).thenReturn(inbound);
        when(projectProductInboundItemMapper.selectListByInboundId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductInboundMapper.updateById(any(ProjectProductInboundDO.class))).thenReturn(1);

        projectProductInboundService.reverseProductInbound(id, 30L, reason);

        ArgumentCaptor<ProjectProductInboundDO> inboundCaptor =
                ArgumentCaptor.forClass(ProjectProductInboundDO.class);
        verify(projectProductInboundMapper).updateById(inboundCaptor.capture());
        assertEquals(reason, inboundCaptor.getValue().getReverseReason());
        verify(projectStockBalanceService).decreaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectFulfillmentProgressService).reconcileAfterInbound(eq(200L), eq(30L));
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        assertEquals(reason, logCaptor.getValue().getReason());
    }

    @Test
    void testReverseProductInbound_reasonRequired() {
        assertServiceException(() -> projectProductInboundService.reverseProductInbound(100L, 30L, " "),
                PRODUCT_INBOUND_STATUS_INVALID);
        verify(projectStockBalanceService, never()).decreaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductInboundMapper, never()).updateById(any(ProjectProductInboundDO.class));
        verifyNoInteractions(projectProductInboundMapper, projectProductInboundItemMapper,
                projectMaterialMapper, projectStockLedgerMapper);
    }

    @Test
    void testReverseProductInbound_reason501SupplementaryCodePointsFailsBeforeInteractions() {
        String reason = supplementaryPlaneText(501);

        assertServiceException(() -> projectProductInboundService.reverseProductInbound(100L, 30L, reason),
                PRODUCT_INBOUND_STATUS_INVALID);

        verifyNoInteractions(projectProductInboundMapper, projectProductInboundItemMapper,
                projectMaterialMapper, projectStockLedgerMapper, projectStockBalanceService,
                projectFulfillmentProgressService, projectCustomIndexService, projectOperationLogService);
    }

    @Test
    void testReverseProductInbound_repeatedReversalFailsBeforeStock() {
        Long id = 100L;
        when(projectProductInboundMapper.selectById(eq(id))).thenReturn(ProjectProductInboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectInboundStatusEnum.REVERSED.getStatus())
                .build());

        assertServiceException(() -> projectProductInboundService.reverseProductInbound(id, 30L, "再次冲销"),
                PRODUCT_INBOUND_STATUS_INVALID);
        verify(projectFulfillmentProgressService, never()).lockProjectForUpdate(any());
        verify(projectStockBalanceService, never()).decreaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductInboundMapper, never()).updateById(any(ProjectProductInboundDO.class));
        verify(projectFulfillmentProgressService, never()).reconcileAfterInbound(any(), any());
    }

    @Test
    void testGetProductInboundPage() {
        ProjectProductInboundPageReqVO pageReqVO = new ProjectProductInboundPageReqVO();
        ProjectProductInboundDO inbound = ProjectProductInboundDO.builder().id(100L).build();
        PageResult<ProjectProductInboundDO> pageResult = new PageResult<>(Collections.singletonList(inbound), 1L);
        when(projectProductInboundMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectProductInboundDO> result = projectProductInboundService.getProductInboundPage(pageReqVO);

        assertPojoEquals(pageResult, result);
    }

    @Test
    void testValidateProductInbound_notExists() {
        assertServiceException(() -> projectProductInboundService.validateProductInbound(100L),
                PRODUCT_INBOUND_NOT_EXISTS);
    }

    private static Map<String, Object> productInboundSnapshot(ProjectProductInboundDO inbound,
            List<ProjectProductInboundItemDO> items) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", inbound.getId());
        snapshot.put("inboundNo", inbound.getInboundNo());
        snapshot.put("projectId", inbound.getProjectId());
        snapshot.put("deliveryUnit", inbound.getDeliveryUnit());
        snapshot.put("inboundDate", inbound.getInboundDate());
        snapshot.put("warehouseCode", inbound.getWarehouseCode());
        snapshot.put("warehouseName", inbound.getWarehouseName());
        snapshot.put("totalQty", inbound.getTotalQty());
        snapshot.put("status", inbound.getStatus());
        snapshot.put("confirmUserId", inbound.getConfirmUserId());
        snapshot.put("confirmTime", inbound.getConfirmTime());
        snapshot.put("reversed", inbound.getReversed());
        snapshot.put("reverseSourceId", inbound.getReverseSourceId());
        snapshot.put("reverseReason", inbound.getReverseReason());
        snapshot.put("idempotencyKey", inbound.getIdempotencyKey());
        snapshot.put("customData", inbound.getCustomData());
        snapshot.put("remark", inbound.getRemark());
        snapshot.put("items", items.stream().map(ProjectProductInboundServiceImplTest::productInboundItemSnapshot)
                .collect(Collectors.toList()));
        return snapshot;
    }

    private static Map<String, Object> productInboundItemSnapshot(ProjectProductInboundItemDO item) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", item.getId());
        snapshot.put("inboundId", item.getInboundId());
        snapshot.put("acceptanceRecordId", item.getAcceptanceRecordId());
        snapshot.put("materialId", item.getMaterialId());
        snapshot.put("warehouseId", item.getWarehouseId());
        snapshot.put("warehouseCode", item.getWarehouseCode());
        snapshot.put("warehouseName", item.getWarehouseName());
        snapshot.put("productName", item.getProductName());
        snapshot.put("specModel", item.getSpecModel());
        snapshot.put("unit", item.getUnit());
        snapshot.put("qty", item.getQty());
        snapshot.put("unitPrice", item.getUnitPrice());
        snapshot.put("amount", item.getAmount());
        snapshot.put("taxRate", item.getTaxRate());
        snapshot.put("netUnitPrice", item.getNetUnitPrice());
        snapshot.put("netAmount", item.getNetAmount());
        snapshot.put("remark", item.getRemark());
        return snapshot;
    }

    private static void assertSnapshotContains(Map<String, Object> expected, Map<String, Object> actual) {
        assertTrue(actual.keySet().containsAll(expected.keySet()));
        expected.forEach((key, value) -> assertEquals(value, actual.get(key), key));
    }

    private ProjectProductInboundSaveReqVO saveReqVO(String inboundNo) {
        ProjectProductInboundSaveReqVO reqVO = new ProjectProductInboundSaveReqVO();
        reqVO.setInboundNo(inboundNo);
        reqVO.setWarehouseId("11");
        reqVO.setProjectId(200L);
        reqVO.setDeliveryUnit("Workshop");
        reqVO.setInboundDate(LocalDate.of(2026, 7, 7));
        ProjectProductInboundSaveReqVO.Item item = new ProjectProductInboundSaveReqVO.Item();
        item.setWarehouseId(11L);
        item.setAcceptanceRecordId(500L);
        item.setMaterialId(10L);
        item.setProductName("Repair product");
        item.setSpecModel("315");
        item.setUnit("set");
        item.setQty(new BigDecimal("2.0000"));
        item.setUnitPrice(new BigDecimal("5.00"));
        reqVO.setItems(Collections.singletonList(item));
        return reqVO;
    }

    private ProjectMaterialDO material(Long id, String stock) {
        return ProjectMaterialDO.builder()
                .id(id)
                .currentStock(new BigDecimal(stock))
                .availableStock(new BigDecimal(stock))
                .referencePrice(new BigDecimal("5.00"))
                .build();
    }

    private static String supplementaryPlaneText(int codePointCount) {
        return String.join("", Collections.nCopies(codePointCount, "\uD83D\uDEE0"));
    }

    private void assertPersistenceFailure(Runnable action, String operation, int actualRows, int expectedRows) {
        IllegalStateException failure = assertThrows(IllegalStateException.class, action::run);
        assertEquals("Persistence write failed: operation=" + operation
                + ", actualRows=" + actualRows + ", expectedRows=" + expectedRows, failure.getMessage());
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
