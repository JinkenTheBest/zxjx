package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.enums.ProjectOutboundStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_STOCK_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_OUTBOUND_ITEM_EMPTY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_OUTBOUND_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_OUTBOUND_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_OUTBOUND_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ProjectProductOutboundServiceImplTest extends BaseMockitoUnitTest {

    private static final String PRODUCT_OUTBOUND_OBJECT_CODE = "project_product_outbound";
    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @InjectMocks
    private ProjectProductOutboundServiceImpl projectProductOutboundService;

    @Mock
    private ProjectProductOutboundMapper projectProductOutboundMapper;
    @Mock
    private ProjectProductOutboundItemMapper projectProductOutboundItemMapper;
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
        lenient().when(warehouseService.requireAvailable(eq(11L), any(String.class)))
                .thenReturn(ProjectWarehouseDO.builder().id(11L).code("A").name("成品仓").status(0).build());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "\t"})
    void testSaveReqVO_currentWarehouseRequired(String warehouseId) {
        ProjectProductOutboundSaveReqVO reqVO = saveReqVO("CK-WAREHOUSE-REQUIRED");
        reqVO.setWarehouseId(warehouseId);

        Set<ConstraintViolation<ProjectProductOutboundSaveReqVO>> violations = VALIDATOR.validate(reqVO);

        assertEquals(1, violations.size());
        ConstraintViolation<ProjectProductOutboundSaveReqVO> violation = violations.iterator().next();
        assertEquals("warehouseId", violation.getPropertyPath().toString());
        assertTrue(violation.getMessage().contains("仓库"));
    }

    @Test
    void testSaveReqVO_currentWarehouseUsesStringAndRetainsItemLong() throws Exception {
        ProjectProductOutboundSaveReqVO reqVO = saveReqVO("CK-WAREHOUSE-TYPE");

        assertEquals(String.class, ProjectProductOutboundSaveReqVO.class.getDeclaredField("warehouseId").getType());
        assertEquals(Long.class, ProjectProductOutboundSaveReqVO.Item.class.getDeclaredField("warehouseId").getType());
        assertTrue(VALIDATOR.validate(reqVO).isEmpty());
    }

    @Test
    void testCreateProductOutbound_successCreatesDraftAndCustomIndex() {
        ProjectProductOutboundSaveReqVO createReqVO = saveReqVO("CK-001");
        doAnswer(invocation -> {
            ProjectProductOutboundDO outbound = invocation.getArgument(0);
            outbound.setId(100L);
            return 1;
        }).when(projectProductOutboundMapper).insert(any(ProjectProductOutboundDO.class));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductOutboundItemMapper.insert(any(ProjectProductOutboundItemDO.class))).thenReturn(1);

        Long outboundId = projectProductOutboundService.createProductOutbound(createReqVO);

        assertEquals(100L, outboundId);
        ArgumentCaptor<ProjectProductOutboundDO> outboundCaptor =
                ArgumentCaptor.forClass(ProjectProductOutboundDO.class);
        verify(projectProductOutboundMapper).insert(outboundCaptor.capture());
        assertEquals(ProjectApprovalStatusEnum.DRAFT.getStatus(), outboundCaptor.getValue().getStatus());
        verify(projectFulfillmentProgressService).lockProjectForUpdate(eq(createReqVO.getProjectId()));
        verify(projectCustomIndexService).refreshIndex(eq(ProjectBizTypeConstants.PRODUCT_OUTBOUND), eq(100L),
                eq(createReqVO.getCustomData()));
        ArgumentCaptor<ProjectProductOutboundItemDO> itemCaptor =
                ArgumentCaptor.forClass(ProjectProductOutboundItemDO.class);
        verify(projectProductOutboundItemMapper).insert(itemCaptor.capture());
        assertEquals(100L, itemCaptor.getValue().getOutboundId());
        assertEquals(11L, itemCaptor.getValue().getWarehouseId());
        assertEquals("A", itemCaptor.getValue().getWarehouseCode());
        assertEquals("成品仓", itemCaptor.getValue().getWarehouseName());
        assertBigDecimal("10.00", itemCaptor.getValue().getAmount());
    }

    @Test
    void testCreateProductOutbound_projectNotExistsStopsBeforeWrites() {
        ProjectProductOutboundSaveReqVO createReqVO = saveReqVO("CK-PROJECT-MISSING");
        createReqVO.setProjectId(901L);
        doThrow(exception(PROJECT_NOT_EXISTS)).when(projectFulfillmentProgressService)
                .lockProjectForUpdate(eq(901L));

        assertServiceException(() -> projectProductOutboundService.createProductOutbound(createReqVO),
                PROJECT_NOT_EXISTS);

        verify(projectProductOutboundMapper, never()).insert(any(ProjectProductOutboundDO.class));
        verify(projectProductOutboundItemMapper, never()).insert(any(ProjectProductOutboundItemDO.class));
        verifyNoInteractions(projectCustomIndexService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateProductOutbound_mainInsertNonSingleRowStopsBeforeItemsAndIndex(int actualRows) {
        ProjectProductOutboundSaveReqVO createReqVO = saveReqVO("CK-INSERT-FAIL");
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductOutboundMapper.insert(any(ProjectProductOutboundDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectProductOutboundService.createProductOutbound(createReqVO),
                "createProductOutbound.insertOutbound", actualRows, 1);

        verify(projectProductOutboundItemMapper, never()).insert(any(ProjectProductOutboundItemDO.class));
        verify(projectMaterialMapper).selectById(eq(10L));
        verifyNoInteractions(projectCustomIndexService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateProductOutbound_itemInsertNonSingleRowStopsBeforeIndex(int actualRows) {
        ProjectProductOutboundSaveReqVO createReqVO = saveReqVO("CK-ITEM-INSERT-FAIL");
        doAnswer(invocation -> {
            ProjectProductOutboundDO outbound = invocation.getArgument(0);
            outbound.setId(100L);
            return 1;
        }).when(projectProductOutboundMapper).insert(any(ProjectProductOutboundDO.class));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductOutboundItemMapper.insert(any(ProjectProductOutboundItemDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectProductOutboundService.createProductOutbound(createReqVO),
                "createProductOutbound.insertItems", actualRows, 1);

        verify(projectProductOutboundItemMapper).insert(any(ProjectProductOutboundItemDO.class));
        verifyNoInteractions(projectCustomIndexService);
    }

    @Test
    void testCreateProductOutbound_noDuplicate() {
        ProjectProductOutboundSaveReqVO createReqVO = saveReqVO("CK-DUP");
        when(projectProductOutboundMapper.selectByOutboundNo(eq("CK-DUP"))).thenReturn(new ProjectProductOutboundDO());

        assertServiceException(() -> projectProductOutboundService.createProductOutbound(createReqVO),
                PRODUCT_OUTBOUND_NO_DUPLICATE);
    }

    @Test
    void testCreateProductOutbound_itemEmpty() {
        ProjectProductOutboundSaveReqVO createReqVO = saveReqVO("CK-EMPTY");
        createReqVO.setItems(Collections.emptyList());

        assertServiceException(() -> projectProductOutboundService.createProductOutbound(createReqVO),
                PRODUCT_OUTBOUND_ITEM_EMPTY);
    }

    @Test
    void testCreateProductOutbound_materialNotExists() {
        ProjectProductOutboundSaveReqVO createReqVO = saveReqVO("CK-MATERIAL");

        assertServiceException(() -> projectProductOutboundService.createProductOutbound(createReqVO),
                MATERIAL_NOT_EXISTS);
        verify(projectProductOutboundMapper, never()).insert(any(ProjectProductOutboundDO.class));
    }

    @Test
    void testUpdateProductOutbound_successChecksEveryWrite() {
        Long id = 100L;
        ProjectProductOutboundDO dbOutbound = ProjectProductOutboundDO.builder()
                .id(id)
                .outboundNo("CK-OLD")
                .status(ProjectOutboundStatusEnum.DRAFT.getStatus())
                .build();
        ProjectProductOutboundSaveReqVO updateReqVO = saveReqVO("CK-NEW");
        updateReqVO.setId(id);
        ProjectProductOutboundItemDO oldItem = ProjectProductOutboundItemDO.builder()
                .id(300L).outboundId(id).warehouseId(11L).build();
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(dbOutbound);
        when(projectProductOutboundMapper.update(any(ProjectProductOutboundDO.class), any())).thenReturn(1);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id)))
                .thenReturn(Collections.singletonList(oldItem));
        when(projectProductOutboundItemMapper.deleteByOutboundId(eq(id))).thenReturn(1);
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductOutboundItemMapper.insert(any(ProjectProductOutboundItemDO.class))).thenReturn(1);

        projectProductOutboundService.updateProductOutbound(updateReqVO);

        InOrder order = inOrder(projectProductOutboundMapper, projectProductOutboundItemMapper,
                projectCustomIndexService, projectFulfillmentProgressService);
        order.verify(projectProductOutboundMapper).selectByIdForUpdate(eq(id));
        order.verify(projectFulfillmentProgressService).lockProjectForUpdate(eq(updateReqVO.getProjectId()));
        order.verify(projectProductOutboundItemMapper).selectListByOutboundId(eq(id));
        order.verify(projectProductOutboundMapper).update(any(ProjectProductOutboundDO.class), any());
        order.verify(projectProductOutboundItemMapper).deleteByOutboundId(eq(id));
        order.verify(projectProductOutboundItemMapper).insert(any(ProjectProductOutboundItemDO.class));
        order.verify(projectCustomIndexService).refreshIndex(eq(ProjectBizTypeConstants.PRODUCT_OUTBOUND), eq(id),
                eq(updateReqVO.getCustomData()));
        InOrder materialValidationOrder = inOrder(projectMaterialMapper, projectProductOutboundMapper);
        materialValidationOrder.verify(projectMaterialMapper).selectById(eq(10L));
        materialValidationOrder.verify(projectProductOutboundMapper).update(any(ProjectProductOutboundDO.class), any());
    }

    @Test
    void testUpdateProductOutbound_omittedTaxRetainsStoredRateOnSameLine() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), ""),
                ProjectProductOutboundDO.class);
        ProjectProductOutboundSaveReqVO request = outboundTaxEdit();
        when(projectProductOutboundMapper.update(any(ProjectProductOutboundDO.class), any())).thenReturn(1);
        when(projectProductOutboundItemMapper.updateById(any(ProjectProductOutboundItemDO.class))).thenReturn(1);

        projectProductOutboundService.updateProductOutbound(request);

        ArgumentCaptor<ProjectProductOutboundItemDO> capture = ArgumentCaptor.forClass(ProjectProductOutboundItemDO.class);
        verify(projectProductOutboundItemMapper).updateById(capture.capture());
        ProjectProductOutboundItemDO saved = capture.getValue();
        assertEquals(300L, saved.getId());
        assertEquals(0, new BigDecimal("13").compareTo(saved.getTaxRate()));
        assertEquals(new BigDecimal("100.00000000"), saved.getNetUnitPrice());
        assertEquals(new BigDecimal("200.00000000"), saved.getNetAmount());
        verify(projectProductOutboundItemMapper, never()).deleteByOutboundId(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "5"})
    void testUpdateProductOutbound_rejectsDifferentTaxOnSameLine(String rate) {
        ProjectProductOutboundSaveReqVO request = outboundTaxEdit();
        request.getItems().get(0).setTaxRate(new BigDecimal(rate));

        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> projectProductOutboundService.updateProductOutbound(request));

        verify(projectProductOutboundItemMapper, never()).updateById(any(ProjectProductOutboundItemDO.class));
        verify(projectProductOutboundItemMapper, never()).deleteByOutboundId(any());
    }

    private ProjectProductOutboundSaveReqVO outboundTaxEdit() {
        long documentId = 100L;
        ProjectProductOutboundSaveReqVO request = saveReqVO("CK-TAX");
        request.setId(documentId);
        ProjectProductOutboundSaveReqVO.Item item = request.getItems().get(0);
        item.setId(300L);
        item.setUnitPrice(new BigDecimal("113.00"));
        when(projectProductOutboundMapper.selectByIdForUpdate(documentId)).thenReturn(ProjectProductOutboundDO.builder()
                .id(documentId).outboundNo("CK-TAX").status(ProjectOutboundStatusEnum.DRAFT.getStatus()).build());
        when(projectProductOutboundItemMapper.selectListByOutboundId(documentId)).thenReturn(Collections.singletonList(
                ProjectProductOutboundItemDO.builder().id(300L).outboundId(documentId).warehouseId(11L)
                        .taxRate(new BigDecimal("13")).build()));
        when(projectMaterialMapper.selectById(10L)).thenReturn(material(10L, "10.00"));
        return request;
    }

    @Test
    void testUpdateProductOutbound_projectNotExistsStopsBeforeWrites() {
        Long id = 100L;
        ProjectProductOutboundSaveReqVO updateReqVO = saveReqVO("CK-PROJECT-MISSING");
        updateReqVO.setId(id).setProjectId(901L);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectProductOutboundDO.builder()
                .id(id).projectId(200L).status(ProjectOutboundStatusEnum.DRAFT.getStatus()).build());
        doThrow(exception(PROJECT_NOT_EXISTS)).when(projectFulfillmentProgressService)
                .lockProjectForUpdate(eq(901L));

        assertServiceException(() -> projectProductOutboundService.updateProductOutbound(updateReqVO),
                PROJECT_NOT_EXISTS);

        verify(projectProductOutboundMapper, never()).update(any(ProjectProductOutboundDO.class), any());
        verify(projectProductOutboundItemMapper, never()).deleteByOutboundId(eq(id));
        verify(projectProductOutboundItemMapper, never()).insert(any(ProjectProductOutboundItemDO.class));
        verifyNoInteractions(projectCustomIndexService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateProductOutbound_mainUpdateNonSingleRowStopsBeforeItemsAndIndex(int actualRows) {
        Long id = 100L;
        ProjectProductOutboundSaveReqVO updateReqVO = saveReqVO("CK-UPDATE-FAIL");
        updateReqVO.setId(id);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectProductOutboundDO.builder()
                .id(id).status(ProjectOutboundStatusEnum.DRAFT.getStatus()).build());
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductOutboundMapper.update(any(ProjectProductOutboundDO.class), any())).thenReturn(actualRows);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id)))
                .thenReturn(Collections.singletonList(ProjectProductOutboundItemDO.builder()
                        .id(300L).outboundId(id).warehouseId(11L).build()));

        assertPersistenceFailure(() -> projectProductOutboundService.updateProductOutbound(updateReqVO),
                "updateProductOutbound.updateOutbound", actualRows, 1);

        verify(projectMaterialMapper).selectById(eq(10L));
        verify(projectProductOutboundItemMapper).selectListByOutboundId(eq(id));
        verify(projectProductOutboundItemMapper, never()).deleteByOutboundId(any());
        verify(projectProductOutboundItemMapper, never()).insert(any(ProjectProductOutboundItemDO.class));
        verifyNoInteractions(projectCustomIndexService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateProductOutbound_itemDeleteMismatchStopsBeforeInsertAndIndex(int actualRows) {
        Long id = 100L;
        ProjectProductOutboundSaveReqVO updateReqVO = saveReqVO("CK-DELETE-ITEM-FAIL");
        updateReqVO.setId(id);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectProductOutboundDO.builder()
                .id(id).status(ProjectOutboundStatusEnum.DRAFT.getStatus()).build());
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductOutboundMapper.update(any(ProjectProductOutboundDO.class), any())).thenReturn(1);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id)))
                .thenReturn(Collections.singletonList(ProjectProductOutboundItemDO.builder()
                        .id(300L).outboundId(id).warehouseId(11L).build()));
        when(projectProductOutboundItemMapper.deleteByOutboundId(eq(id))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectProductOutboundService.updateProductOutbound(updateReqVO),
                "updateProductOutbound.deleteItems", actualRows, 1);

        verify(projectProductOutboundItemMapper, never()).insert(any(ProjectProductOutboundItemDO.class));
        verify(projectMaterialMapper).selectById(eq(10L));
        verifyNoInteractions(projectCustomIndexService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateProductOutbound_itemInsertNonSingleRowStopsBeforeIndex(int actualRows) {
        Long id = 100L;
        ProjectProductOutboundSaveReqVO updateReqVO = saveReqVO("CK-INSERT-ITEM-FAIL");
        updateReqVO.setId(id);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectProductOutboundDO.builder()
                .id(id).status(ProjectOutboundStatusEnum.DRAFT.getStatus()).build());
        when(projectProductOutboundMapper.update(any(ProjectProductOutboundDO.class), any())).thenReturn(1);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id)))
                .thenReturn(Collections.singletonList(ProjectProductOutboundItemDO.builder()
                        .id(300L).outboundId(id).warehouseId(11L).build()));
        when(projectProductOutboundItemMapper.deleteByOutboundId(eq(id))).thenReturn(1);
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductOutboundItemMapper.insert(any(ProjectProductOutboundItemDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectProductOutboundService.updateProductOutbound(updateReqVO),
                "updateProductOutbound.insertItems", actualRows, 1);

        verifyNoInteractions(projectCustomIndexService);
    }

    @Test
    void testDeleteProductOutbound_successWhenDraft() {
        Long id = 100L;
        Long operatorUserId = 30L;
        ProjectProductOutboundDO dbOutbound = ProjectProductOutboundDO.builder()
                .id(id)
                .outboundNo("CK-DELETE")
                .projectId(200L)
                .customerName("Customer")
                .outboundDate(LocalDate.of(2026, 7, 16))
                .vehicleNo("JAD4312")
                .warehouseCode("A01")
                .warehouseName("成品仓")
                .totalQty(new BigDecimal("3.0000"))
                .status(ProjectOutboundStatusEnum.DRAFT.getStatus())
                .confirmUserId(31L)
                .confirmTime(LocalDateTime.of(2026, 7, 15, 10, 30))
                .reversed(false)
                .reverseSourceId(90L)
                .reverseReason("历史反冲信息")
                .idempotencyKey("outbound-delete-100")
                .signoffStatus("pending")
                .signoffTime(LocalDateTime.of(2026, 7, 15, 11, 0))
                .warrantyStartDate(LocalDate.of(2026, 7, 16))
                .warrantyEndDate(LocalDate.of(2027, 7, 15))
                .customData(Collections.singletonMap("route", "north"))
                .remark("待删除草稿")
                .build();
        ProjectProductOutboundItemDO item = ProjectProductOutboundItemDO.builder()
                .id(300L)
                .outboundId(id)
                .materialId(10L)
                .warehouseId(11L)
                .warehouseCode("A")
                .warehouseName("成品仓")
                .productName("Repair product")
                .specModel("315")
                .unit("set")
                .qty(new BigDecimal("3.0000"))
                .unitPrice(new BigDecimal("5.00"))
                .amount(new BigDecimal("15.00"))
                .remark("整单删除明细")
                .build();
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(dbOutbound);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectProductOutboundItemMapper.deleteByOutboundId(eq(id))).thenReturn(1);
        when(projectProductOutboundMapper.deleteById(eq(id))).thenReturn(1);

        projectProductOutboundService.deleteProductOutbound(id, operatorUserId);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectProductOutboundMapper, projectProductOutboundItemMapper,
                projectCustomIndexService, projectOperationLogService);
        order.verify(projectProductOutboundMapper).selectByIdForUpdate(eq(id));
        order.verify(projectProductOutboundItemMapper).selectListByOutboundId(eq(id));
        order.verify(projectProductOutboundItemMapper).deleteByOutboundId(eq(id));
        order.verify(projectProductOutboundMapper).deleteById(eq(id));
        order.verify(projectCustomIndexService).deleteIndex(eq(ProjectBizTypeConstants.PRODUCT_OUTBOUND), eq(id));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals(PRODUCT_OUTBOUND_OBJECT_CODE, log.getObjectCode());
        assertEquals(id, log.getBizId());
        assertEquals(200L, log.getProjectId());
        assertEquals("product_outbound_delete", log.getActionType());
        assertEquals(operatorUserId, log.getOperatorUserId());
        assertSnapshotContains(productOutboundSnapshot(dbOutbound, Collections.singletonList(item)),
                log.getBeforeSnapshot());
        assertEquals(Collections.singletonMap("deleted", true), log.getAfterSnapshot());
    }

    @Test
    void testDeleteProductOutbound_nonDraftFailsWithoutWriteSideEffects() {
        Long id = 100L;
        ProjectProductOutboundDO confirmedOutbound = ProjectProductOutboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectOutboundStatusEnum.CONFIRMED.getStatus())
                .build();
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(confirmedOutbound);

        assertServiceException(() -> projectProductOutboundService.deleteProductOutbound(id, 30L),
                PRODUCT_OUTBOUND_STATUS_INVALID);

        verify(projectProductOutboundMapper).selectByIdForUpdate(eq(id));
        verifyNoMoreInteractions(projectProductOutboundMapper);
        verifyNoInteractions(projectProductOutboundItemMapper, projectMaterialMapper, projectStockLedgerMapper,
                projectStockBalanceService, projectFulfillmentProgressService, projectCustomIndexService,
                projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteProductOutbound_itemDeleteMismatchStopsBeforeMainDeleteAndSuccessEffects(int actualRows) {
        Long id = 100L;
        ProjectProductOutboundDO dbOutbound = ProjectProductOutboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectOutboundStatusEnum.DRAFT.getStatus())
                .build();
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(dbOutbound);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id)))
                .thenReturn(Collections.singletonList(ProjectProductOutboundItemDO.builder().id(300L).build()));
        when(projectProductOutboundItemMapper.deleteByOutboundId(eq(id))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectProductOutboundService.deleteProductOutbound(id, 30L),
                "deleteProductOutbound.deleteItems", actualRows, 1);

        verify(projectProductOutboundMapper, never()).deleteById(any(Long.class));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteProductOutbound_mainDeleteNonSingleRowFailsWithoutSuccessEffects(int actualRows) {
        Long id = 100L;
        ProjectProductOutboundDO dbOutbound = ProjectProductOutboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectOutboundStatusEnum.DRAFT.getStatus())
                .build();
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(dbOutbound);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id)))
                .thenReturn(Collections.singletonList(ProjectProductOutboundItemDO.builder().id(300L).build()));
        when(projectProductOutboundItemMapper.deleteByOutboundId(eq(id))).thenReturn(1);
        when(projectProductOutboundMapper.deleteById(eq(id))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectProductOutboundService.deleteProductOutbound(id, 30L),
                "deleteProductOutbound.deleteOutbound", actualRows, 1);

        verify(projectProductOutboundMapper).deleteById(eq(id));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDeleteProductOutbound_notExistsFailsWithoutSuccessLog() {
        Long id = 100L;

        assertServiceException(() -> projectProductOutboundService.deleteProductOutbound(id, 30L),
                PRODUCT_OUTBOUND_NOT_EXISTS);

        verify(projectProductOutboundMapper).selectByIdForUpdate(eq(id));
        verify(projectProductOutboundItemMapper, never()).deleteByOutboundId(any());
        verify(projectProductOutboundMapper, never()).deleteById(any(Long.class));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testConfirmProductOutbound_successDeductsStockAndWritesLedger() {
        Long id = 100L;
        Long operatorUserId = 30L;
        ProjectProductOutboundDO outbound = ProjectProductOutboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectProductOutboundItemDO item = ProjectProductOutboundItemDO.builder()
                .id(300L)
                .outboundId(id)
                .materialId(10L)
                .warehouseId(11L)
                .warehouseCode("A")
                .warehouseName("成品仓")
                .qty(new BigDecimal("3.0000"))
                .unitPrice(new BigDecimal("2.00"))
                .amount(new BigDecimal("6.00"))
                .build();
        when(projectProductOutboundMapper.selectById(eq(id))).thenReturn(outbound);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(outbound);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id))).thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(1);

        projectProductOutboundService.confirmProductOutbound(id, operatorUserId);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectProductOutboundMapper, projectFulfillmentProgressService,
                projectStockBalanceService, projectOperationLogService);
        order.verify(projectProductOutboundMapper).selectById(eq(id));
        order.verify(projectFulfillmentProgressService).lockProjectForUpdate(eq(200L));
        order.verify(projectProductOutboundMapper).selectByIdForUpdate(eq(id));
        order.verify(projectFulfillmentProgressService).validateOutboundReady(eq(200L));
        order.verify(projectStockBalanceService).decreaseStock(any(ProjectStockAdjustReqDTO.class));
        order.verify(projectProductOutboundMapper).updateById(any(ProjectProductOutboundDO.class));
        order.verify(projectFulfillmentProgressService).reconcileAfterOutbound(eq(200L), eq(operatorUserId));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        verify(projectFulfillmentProgressService).validateOutboundReady(eq(200L));
        ArgumentCaptor<ProjectStockAdjustReqDTO> stockCaptor = ArgumentCaptor.forClass(ProjectStockAdjustReqDTO.class);
        verify(projectStockBalanceService).decreaseStock(stockCaptor.capture());
        assertEquals(ProjectBizTypeConstants.PRODUCT_OUTBOUND, stockCaptor.getValue().getBizType());
        assertEquals("A", stockCaptor.getValue().getWarehouseCode());
        assertEquals("成品仓", stockCaptor.getValue().getWarehouseName());
        assertEquals("product_outbound:100:300", stockCaptor.getValue().getIdempotencyKey());
        assertEquals(id, stockCaptor.getValue().getBizId());
        assertEquals(300L, stockCaptor.getValue().getBizItemId());
        assertBigDecimal("3.0000", stockCaptor.getValue().getQty());
        verify(projectMaterialMapper, never()).updateById(any(ProjectMaterialDO.class));
        ArgumentCaptor<ProjectProductOutboundDO> outboundCaptor =
                ArgumentCaptor.forClass(ProjectProductOutboundDO.class);
        verify(projectProductOutboundMapper).updateById(outboundCaptor.capture());
        assertEquals(ProjectOutboundStatusEnum.CONFIRMED.getStatus(), outboundCaptor.getValue().getStatus());
        verify(projectFulfillmentProgressService).reconcileAfterOutbound(eq(200L), eq(operatorUserId));
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals(PRODUCT_OUTBOUND_OBJECT_CODE, log.getObjectCode());
        assertEquals(id, log.getBizId());
        assertEquals(200L, log.getProjectId());
        assertEquals("product_outbound_confirm", log.getActionType());
        assertEquals(operatorUserId, log.getOperatorUserId());
        assertEquals(ProjectOutboundStatusEnum.DRAFT.getStatus(), log.getBeforeSnapshot().get("status"));
        assertEquals(ProjectOutboundStatusEnum.CONFIRMED.getStatus(), log.getAfterSnapshot().get("status"));
    }

    @Test
    void testConfirmProductOutbound_zeroAffectedRowsFailsBeforeReconcileAndSuccessLog() {
        Long id = 100L;
        ProjectProductOutboundDO outbound = ProjectProductOutboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectOutboundStatusEnum.DRAFT.getStatus())
                .build();
        ProjectProductOutboundItemDO item = ProjectProductOutboundItemDO.builder()
                .id(300L)
                .outboundId(id)
                .materialId(10L)
                .warehouseId(11L)
                .warehouseCode("A")
                .warehouseName("成品仓")
                .qty(new BigDecimal("3.0000"))
                .build();
        when(projectProductOutboundMapper.selectById(eq(id))).thenReturn(outbound);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(outbound);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(0);

        assertServiceException(() -> projectProductOutboundService.confirmProductOutbound(id, 30L),
                PRODUCT_OUTBOUND_STATUS_INVALID);

        verify(projectStockBalanceService).decreaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductOutboundMapper).updateById(any(ProjectProductOutboundDO.class));
        verify(projectFulfillmentProgressService, never()).reconcileAfterOutbound(any(Long.class), any(Long.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testConfirmProductOutbound_twoAffectedRowsFailsBeforeReconcileAndSuccessLog() {
        Long id = 100L;
        ProjectProductOutboundDO outbound = ProjectProductOutboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectOutboundStatusEnum.DRAFT.getStatus())
                .build();
        ProjectProductOutboundItemDO item = ProjectProductOutboundItemDO.builder()
                .id(300L)
                .outboundId(id)
                .materialId(10L)
                .warehouseId(11L)
                .warehouseCode("A")
                .warehouseName("成品仓")
                .qty(new BigDecimal("3.0000"))
                .build();
        when(projectProductOutboundMapper.selectById(eq(id))).thenReturn(outbound);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(outbound);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(2);

        assertServiceException(() -> projectProductOutboundService.confirmProductOutbound(id, 30L),
                PRODUCT_OUTBOUND_STATUS_INVALID);

        verify(projectStockBalanceService).decreaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductOutboundMapper).updateById(any(ProjectProductOutboundDO.class));
        verify(projectFulfillmentProgressService, never()).reconcileAfterOutbound(any(Long.class), any(Long.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testConfirmProductOutbound_stockNotEnough() {
        Long id = 100L;
        ProjectProductOutboundDO outbound = ProjectProductOutboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectApprovalStatusEnum.DRAFT.getStatus())
                .build();
        ProjectProductOutboundItemDO item = ProjectProductOutboundItemDO.builder()
                .id(300L)
                .outboundId(id)
                .materialId(10L)
                .warehouseId(11L)
                .warehouseCode("A")
                .warehouseName("成品仓")
                .qty(new BigDecimal("3.0000"))
                .build();
        when(projectProductOutboundMapper.selectById(eq(id))).thenReturn(outbound);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(outbound);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id))).thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "2.0000"));
        doThrow(exception(MATERIAL_STOCK_NOT_ENOUGH))
                .when(projectStockBalanceService).decreaseStock(any(ProjectStockAdjustReqDTO.class));

        assertServiceException(() -> projectProductOutboundService.confirmProductOutbound(id, 30L),
                MATERIAL_STOCK_NOT_ENOUGH);
        verify(projectMaterialMapper, never()).updateById(any(ProjectMaterialDO.class));
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verify(projectFulfillmentProgressService).validateOutboundReady(eq(200L));
        verify(projectFulfillmentProgressService, never()).reconcileAfterOutbound(any(Long.class), any(Long.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testConfirmProductOutbound_projectChangedWhileWaitingForLock() {
        Long id = 100L;
        when(projectProductOutboundMapper.selectById(eq(id))).thenReturn(ProjectProductOutboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectOutboundStatusEnum.DRAFT.getStatus())
                .build());
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectProductOutboundDO.builder()
                .id(id)
                .projectId(201L)
                .status(ProjectOutboundStatusEnum.DRAFT.getStatus())
                .build());

        assertServiceException(() -> projectProductOutboundService.confirmProductOutbound(id, 30L),
                PRODUCT_OUTBOUND_STATUS_INVALID);

        verify(projectFulfillmentProgressService).lockProjectForUpdate(eq(200L));
        verify(projectProductOutboundItemMapper, never()).selectListByOutboundId(any());
        verify(projectStockBalanceService, never()).decreaseStock(any(ProjectStockAdjustReqDTO.class));
    }

    @Test
    void testReverseProductOutbound_successIncreasesBalanceAndMarksReversed() {
        Long id = 100L;
        ProjectProductOutboundDO outbound = ProjectProductOutboundDO.builder()
                .id(id)
                .outboundNo("CK-001")
                .projectId(200L)
                .warehouseCode("A01")
                .warehouseName("成品仓")
                .status(ProjectOutboundStatusEnum.CONFIRMED.getStatus())
                .build();
        ProjectProductOutboundItemDO item = ProjectProductOutboundItemDO.builder()
                .id(300L)
                .outboundId(id)
                .materialId(10L)
                .warehouseId(11L)
                .warehouseCode("A")
                .warehouseName("成品仓")
                .qty(new BigDecimal("3.0000"))
                .unit("台")
                .unitPrice(new BigDecimal("2.00"))
                .amount(new BigDecimal("6.00"))
                .build();
        when(projectProductOutboundMapper.selectById(eq(id))).thenReturn(outbound);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(outbound);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id))).thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(1);

        Long operatorUserId = 30L;
        projectProductOutboundService.reverseProductOutbound(id, operatorUserId, "发货取消");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectProductOutboundMapper, projectFulfillmentProgressService,
                projectStockBalanceService, projectOperationLogService);
        order.verify(projectProductOutboundMapper).selectById(eq(id));
        order.verify(projectFulfillmentProgressService).lockProjectForUpdate(eq(200L));
        order.verify(projectProductOutboundMapper).selectByIdForUpdate(eq(id));
        order.verify(projectStockBalanceService).increaseStock(any(ProjectStockAdjustReqDTO.class));
        order.verify(projectProductOutboundMapper).updateById(any(ProjectProductOutboundDO.class));
        order.verify(projectFulfillmentProgressService).reconcileAfterOutbound(eq(200L), eq(operatorUserId));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ArgumentCaptor<ProjectStockAdjustReqDTO> stockCaptor = ArgumentCaptor.forClass(ProjectStockAdjustReqDTO.class);
        verify(projectStockBalanceService).increaseStock(stockCaptor.capture());
        assertEquals(ProjectBizTypeConstants.PRODUCT_OUTBOUND, stockCaptor.getValue().getBizType());
        assertEquals("A", stockCaptor.getValue().getWarehouseCode());
        assertEquals("成品仓", stockCaptor.getValue().getWarehouseName());
        assertEquals("reverse:product_outbound:100:300", stockCaptor.getValue().getIdempotencyKey());
        assertEquals(Boolean.TRUE, stockCaptor.getValue().getReverseFlag());
        assertEquals(null, stockCaptor.getValue().getReverseSourceId());
        assertEquals("product_outbound:100:300", stockCaptor.getValue().getReverseSourceIdempotencyKey());
        assertBigDecimal("3.0000", stockCaptor.getValue().getQty());

        ArgumentCaptor<ProjectProductOutboundDO> outboundCaptor =
                ArgumentCaptor.forClass(ProjectProductOutboundDO.class);
        verify(projectProductOutboundMapper).updateById(outboundCaptor.capture());
        assertEquals(ProjectOutboundStatusEnum.REVERSED.getStatus(), outboundCaptor.getValue().getStatus());
        assertEquals(Boolean.TRUE, outboundCaptor.getValue().getReversed());
        assertEquals("发货取消", outboundCaptor.getValue().getReverseReason());
        verify(projectFulfillmentProgressService).reconcileAfterOutbound(eq(200L), eq(operatorUserId));
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals(PRODUCT_OUTBOUND_OBJECT_CODE, log.getObjectCode());
        assertEquals(id, log.getBizId());
        assertEquals(200L, log.getProjectId());
        assertEquals("product_outbound_reverse", log.getActionType());
        assertEquals(operatorUserId, log.getOperatorUserId());
        assertEquals("发货取消", log.getReason());
        assertEquals(ProjectOutboundStatusEnum.CONFIRMED.getStatus(), log.getBeforeSnapshot().get("status"));
        assertEquals(ProjectOutboundStatusEnum.REVERSED.getStatus(), log.getAfterSnapshot().get("status"));
    }

    @Test
    void testReverseProductOutbound_zeroAffectedRowsFailsBeforeReconcileAndSuccessLog() {
        Long id = 100L;
        ProjectProductOutboundDO outbound = ProjectProductOutboundDO.builder()
                .id(id)
                .outboundNo("CK-001")
                .projectId(200L)
                .status(ProjectOutboundStatusEnum.CONFIRMED.getStatus())
                .build();
        ProjectProductOutboundItemDO item = ProjectProductOutboundItemDO.builder()
                .id(300L)
                .outboundId(id)
                .materialId(10L)
                .warehouseId(11L)
                .warehouseCode("A")
                .warehouseName("成品仓")
                .qty(new BigDecimal("3.0000"))
                .build();
        when(projectProductOutboundMapper.selectById(eq(id))).thenReturn(outbound);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(outbound);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(0);

        assertServiceException(() -> projectProductOutboundService.reverseProductOutbound(id, 30L, "发货取消"),
                PRODUCT_OUTBOUND_STATUS_INVALID);

        verify(projectStockBalanceService).increaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductOutboundMapper).updateById(any(ProjectProductOutboundDO.class));
        verify(projectFulfillmentProgressService, never()).reconcileAfterOutbound(any(Long.class), any(Long.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testReverseProductOutbound_twoAffectedRowsFailsBeforeReconcileAndSuccessLog() {
        Long id = 100L;
        ProjectProductOutboundDO outbound = ProjectProductOutboundDO.builder()
                .id(id)
                .outboundNo("CK-001")
                .projectId(200L)
                .status(ProjectOutboundStatusEnum.CONFIRMED.getStatus())
                .build();
        ProjectProductOutboundItemDO item = ProjectProductOutboundItemDO.builder()
                .id(300L)
                .outboundId(id)
                .materialId(10L)
                .warehouseId(11L)
                .warehouseCode("A")
                .warehouseName("成品仓")
                .qty(new BigDecimal("3.0000"))
                .build();
        when(projectProductOutboundMapper.selectById(eq(id))).thenReturn(outbound);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(outbound);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(2);

        assertServiceException(() -> projectProductOutboundService.reverseProductOutbound(id, 30L, "发货取消"),
                PRODUCT_OUTBOUND_STATUS_INVALID);

        verify(projectStockBalanceService).increaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductOutboundMapper).updateById(any(ProjectProductOutboundDO.class));
        verify(projectFulfillmentProgressService, never()).reconcileAfterOutbound(any(Long.class), any(Long.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testReverseProductOutbound_stockIncreaseFailureStopsBeforeDocumentUpdateReconcileAndSuccessLog() {
        Long id = 100L;
        ProjectProductOutboundDO outbound = ProjectProductOutboundDO.builder()
                .id(id)
                .outboundNo("CK-001")
                .projectId(200L)
                .status(ProjectOutboundStatusEnum.CONFIRMED.getStatus())
                .build();
        ProjectProductOutboundItemDO item = ProjectProductOutboundItemDO.builder()
                .id(300L)
                .outboundId(id)
                .materialId(10L)
                .warehouseId(11L)
                .warehouseCode("A")
                .warehouseName("成品仓")
                .qty(new BigDecimal("3.0000"))
                .build();
        IllegalStateException stockFailure = new IllegalStateException("stock balance update failed");
        when(projectProductOutboundMapper.selectById(eq(id))).thenReturn(outbound);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(outbound);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        doThrow(stockFailure).when(projectStockBalanceService)
                .increaseStock(any(ProjectStockAdjustReqDTO.class));

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> projectProductOutboundService.reverseProductOutbound(id, 30L, "发货取消"));

        assertSame(stockFailure, thrown);
        verify(projectStockBalanceService).increaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verify(projectFulfillmentProgressService, never()).reconcileAfterOutbound(any(Long.class), any(Long.class));
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testReverseProductOutbound_reasonRequired() {
        assertServiceException(() -> projectProductOutboundService.reverseProductOutbound(100L, 30L, " "),
                PRODUCT_OUTBOUND_STATUS_INVALID);
        verify(projectStockBalanceService, never()).increaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verifyNoInteractions(projectProductOutboundMapper, projectProductOutboundItemMapper,
                projectMaterialMapper, projectStockLedgerMapper);
    }

    @Test
    void testReverseProductOutbound_supplementaryReasonAt500CodePointsSucceeds() {
        Long id = 100L;
        String reason = supplementaryText(500);
        ProjectProductOutboundDO outbound = ProjectProductOutboundDO.builder()
                .id(id)
                .outboundNo("CK-001")
                .projectId(200L)
                .status(ProjectOutboundStatusEnum.CONFIRMED.getStatus())
                .build();
        ProjectProductOutboundItemDO item = ProjectProductOutboundItemDO.builder()
                .id(300L)
                .outboundId(id)
                .materialId(10L)
                .warehouseId(11L)
                .warehouseCode("A")
                .warehouseName("成品仓")
                .qty(new BigDecimal("3.0000"))
                .build();
        when(projectProductOutboundMapper.selectById(eq(id))).thenReturn(outbound);
        when(projectProductOutboundMapper.selectByIdForUpdate(eq(id))).thenReturn(outbound);
        when(projectProductOutboundItemMapper.selectListByOutboundId(eq(id)))
                .thenReturn(Collections.singletonList(item));
        when(projectMaterialMapper.selectById(eq(10L))).thenReturn(material(10L, "10.0000"));
        when(projectProductOutboundMapper.updateById(any(ProjectProductOutboundDO.class))).thenReturn(1);

        projectProductOutboundService.reverseProductOutbound(id, 30L, reason);

        ArgumentCaptor<ProjectProductOutboundDO> outboundCaptor =
                ArgumentCaptor.forClass(ProjectProductOutboundDO.class);
        verify(projectProductOutboundMapper).updateById(outboundCaptor.capture());
        assertEquals(reason, outboundCaptor.getValue().getReverseReason());
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        assertEquals(reason, logCaptor.getValue().getReason());
    }

    @Test
    void testReverseProductOutbound_supplementaryReasonAt501CodePointsFailsBeforeLookup() {
        String reason = supplementaryText(501);

        assertServiceException(() -> projectProductOutboundService.reverseProductOutbound(100L, 30L, reason),
                PRODUCT_OUTBOUND_STATUS_INVALID);

        verifyNoInteractions(projectProductOutboundMapper, projectProductOutboundItemMapper,
                projectMaterialMapper, projectStockLedgerMapper, projectStockBalanceService,
                projectFulfillmentProgressService, projectOperationLogService);
    }

    @Test
    void testReverseProductOutbound_repeatedReversalFailsBeforeStock() {
        Long id = 100L;
        when(projectProductOutboundMapper.selectById(eq(id))).thenReturn(ProjectProductOutboundDO.builder()
                .id(id)
                .projectId(200L)
                .status(ProjectOutboundStatusEnum.REVERSED.getStatus())
                .build());

        assertServiceException(() -> projectProductOutboundService.reverseProductOutbound(id, 30L, "再次冲销"),
                PRODUCT_OUTBOUND_STATUS_INVALID);
        verify(projectFulfillmentProgressService, never()).lockProjectForUpdate(any());
        verify(projectStockBalanceService, never()).increaseStock(any(ProjectStockAdjustReqDTO.class));
        verify(projectProductOutboundMapper, never()).updateById(any(ProjectProductOutboundDO.class));
        verify(projectFulfillmentProgressService, never()).reconcileAfterOutbound(any(Long.class), any(Long.class));
    }

    @Test
    void testGetProductOutboundPage() {
        ProjectProductOutboundPageReqVO pageReqVO = new ProjectProductOutboundPageReqVO();
        ProjectProductOutboundDO outbound = ProjectProductOutboundDO.builder().id(100L).build();
        PageResult<ProjectProductOutboundDO> pageResult = new PageResult<>(Collections.singletonList(outbound), 1L);
        when(projectProductOutboundMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectProductOutboundDO> result = projectProductOutboundService.getProductOutboundPage(pageReqVO);

        assertPojoEquals(pageResult, result);
    }

    @Test
    void testValidateProductOutbound_notExists() {
        assertServiceException(() -> projectProductOutboundService.validateProductOutbound(100L),
                PRODUCT_OUTBOUND_NOT_EXISTS);
    }

    private static Map<String, Object> productOutboundSnapshot(ProjectProductOutboundDO outbound,
            List<ProjectProductOutboundItemDO> items) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", outbound.getId());
        snapshot.put("outboundNo", outbound.getOutboundNo());
        snapshot.put("projectId", outbound.getProjectId());
        snapshot.put("customerName", outbound.getCustomerName());
        snapshot.put("outboundDate", outbound.getOutboundDate());
        snapshot.put("vehicleNo", outbound.getVehicleNo());
        snapshot.put("warehouseCode", outbound.getWarehouseCode());
        snapshot.put("warehouseName", outbound.getWarehouseName());
        snapshot.put("totalQty", outbound.getTotalQty());
        snapshot.put("status", outbound.getStatus());
        snapshot.put("confirmUserId", outbound.getConfirmUserId());
        snapshot.put("confirmTime", outbound.getConfirmTime());
        snapshot.put("reversed", outbound.getReversed());
        snapshot.put("reverseSourceId", outbound.getReverseSourceId());
        snapshot.put("reverseReason", outbound.getReverseReason());
        snapshot.put("idempotencyKey", outbound.getIdempotencyKey());
        snapshot.put("signoffStatus", outbound.getSignoffStatus());
        snapshot.put("signoffTime", outbound.getSignoffTime());
        snapshot.put("warrantyStartDate", outbound.getWarrantyStartDate());
        snapshot.put("warrantyEndDate", outbound.getWarrantyEndDate());
        snapshot.put("customData", outbound.getCustomData());
        snapshot.put("remark", outbound.getRemark());
        snapshot.put("items", items.stream()
                .map(ProjectProductOutboundServiceImplTest::productOutboundItemSnapshot)
                .collect(Collectors.toList()));
        return snapshot;
    }

    private static Map<String, Object> productOutboundItemSnapshot(ProjectProductOutboundItemDO item) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", item.getId());
        snapshot.put("outboundId", item.getOutboundId());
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

    private static String supplementaryText(int codePointCount) {
        String codePoint = new String(Character.toChars(0x1F527));
        StringBuilder text = new StringBuilder(codePoint.length() * codePointCount);
        for (int i = 0; i < codePointCount; i++) {
            text.append(codePoint);
        }
        return text.toString();
    }

    private ProjectProductOutboundSaveReqVO saveReqVO(String outboundNo) {
        ProjectProductOutboundSaveReqVO reqVO = new ProjectProductOutboundSaveReqVO();
        reqVO.setOutboundNo(outboundNo);
        reqVO.setProjectId(200L);
        reqVO.setWarehouseId("11");
        reqVO.setCustomerName("Customer");
        reqVO.setOutboundDate(LocalDate.of(2026, 7, 7));
        reqVO.setVehicleNo("JAD4312");
        ProjectProductOutboundSaveReqVO.Item item = new ProjectProductOutboundSaveReqVO.Item();
        item.setMaterialId(10L);
        item.setWarehouseId(11L);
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

    private void assertPersistenceFailure(Runnable action, String operation, int actualRows, int expectedRows) {
        IllegalStateException failure = assertThrows(IllegalStateException.class, action::run);
        assertEquals("Persistence write failed: operation=" + operation
                + ", actualRows=" + actualRows + ", expectedRows=" + expectedRows, failure.getMessage());
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
