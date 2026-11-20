package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundRespVO;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.*;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.*;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.*;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectStockAdjustReqDTO;
import cn.iocoder.yudao.module.project.service.material.ProjectInitializationMaterialService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBalanceService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockInboundBatchService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseServiceImpl;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 真实采购/仓库服务；Mapper、库存和操作日志隔离，不代表数据库事务或实际库存集成。 */
@MockitoSettings(strictness = Strictness.LENIENT)
class ProjectPurchaseInboundWarehouseTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectPurchaseInboundService service;
    @Mock private ProjectPurchaseInboundMapper inboundMapper;
    @Mock private ProjectPurchaseInboundItemMapper itemMapper;
    @Mock private ProjectPlanApprovalMapper planMapper;
    @Mock private ProjectPurchaseInboundCompanySourceService companySourceService;
    @Mock private ProjectPlanPurchaseItemMapper planItemMapper;
    @Mock private ProjectMaterialMapper materialMapper;
    @Mock private ProjectInitializationMaterialService materialIdentityService;
    @Mock private ProjectBaseMapper projectMapper;
    @Mock private ProjectStockBalanceService stockService;
    @Mock private ProjectStockInboundBatchService inboundBatchService;
    @Mock private ProjectOperationLogService operationLogService;
    @Mock private ProjectWarehouseMapper warehouseMapper;
    @Spy private ProjectWarehouseServiceImpl warehouseService = new ProjectWarehouseServiceImpl();
    private ProjectPurchaseInboundDO document;
    private final List<ProjectPurchaseInboundItemDO> savedItems = new ArrayList<>();
    private final Map<Long, ProjectWarehouseDO> warehouses = new HashMap<>();
    private List<ProjectPlanPurchaseItemDO> approved;
    private long itemId;

    @BeforeEach void setUp() {
        TenantContextHolder.setTenantId(166L);
        ProjectPurchaseInboundSourceService sourceService = new ProjectPurchaseInboundSourceService();
        ReflectionTestUtils.setField(sourceService, "planItemMapper", planItemMapper);
        ReflectionTestUtils.setField(sourceService, "inboundMapper", inboundMapper);
        ReflectionTestUtils.setField(sourceService, "itemMapper", itemMapper);
        ReflectionTestUtils.setField(sourceService, "projectMapper", projectMapper);
        ReflectionTestUtils.setField(service, "sourceService", sourceService);
        ReflectionTestUtils.setField(warehouseService, "warehouseMapper", warehouseMapper);
        warehouses.put(11L, warehouse(11L, "WH_A", "一号仓", 166L, 0));
        warehouses.put(22L, warehouse(22L, "WH_B", "二号仓", 166L, 0));
        warehouses.put(33L, warehouse(33L, "WH_OTHER", "其他租户仓", 167L, 0));
        warehouses.put(44L, warehouse(44L, "WH_DISABLED", "停用仓", 166L, 1));
        when(warehouseMapper.selectById(anyLong())).thenAnswer(i -> warehouses.get(i.getArgument(0)));
        when(planMapper.selectByIdForUpdate(100L)).thenReturn(ProjectPlanApprovalDO.builder()
                .id(100L).planNo("CG-100").planType("purchase").status("approved").build());
        when(companySourceService.lockApprovedPlan(100L)).thenAnswer(i -> planMapper.selectByIdForUpdate(100L));
        ProjectBaseDO project = ProjectBaseDO.builder().id(10L).projectName("项目甲").build();
        when(projectMapper.selectById(10L)).thenReturn(project);
        when(projectMapper.selectByIdForUpdate(10L)).thenReturn(project);
        approved = Arrays.asList(source(1L, 7L, "2", "1.50"), source(2L, 8L, "3", "2.25"));
        when(planItemMapper.selectListByPlanApprovalId(100L)).thenAnswer(i -> approved);
        when(materialMapper.selectById(anyLong())).thenAnswer(i -> ProjectMaterialDO.builder()
                .id(i.getArgument(0)).status(0).build());
        when(inboundMapper.selectByIdForUpdate(500L)).thenAnswer(i -> document);
        when(inboundMapper.selectById(500L)).thenAnswer(i -> document);
        when(inboundMapper.insert(any(ProjectPurchaseInboundDO.class))).thenAnswer(i -> {
            document = i.getArgument(0); document.setId(500L); return 1;
        });
        when(inboundMapper.updateById(any(ProjectPurchaseInboundDO.class))).thenAnswer(i -> {
            document = i.getArgument(0); return 1;
        });
        when(inboundMapper.updateDraft(any(ProjectPurchaseInboundDO.class))).thenAnswer(i -> {
            document = i.getArgument(0); return 1;
        });
        when(itemMapper.selectByInboundId(500L)).thenAnswer(i -> new ArrayList<>(savedItems));
        when(itemMapper.insert(any(ProjectPurchaseInboundItemDO.class))).thenAnswer(i -> {
            ProjectPurchaseInboundItemDO item = i.getArgument(0);
            item.setId(++itemId); savedItems.add(item); return 1;
        });
        when(itemMapper.deleteByInboundId(500L)).thenAnswer(i -> {
            int size = savedItems.size(); savedItems.clear(); return size;
        });
    }

    @AfterEach void tearDown() { TenantContextHolder.clear(); }

    @Test void createPersistsCurrentWarehouseAndReadsBackApprovedPrices() {
        assertEquals(500L, service.create(request(), 186L));
        assertEquals("draft", document.getStatus());
        assertEquals(new BigDecimal("5"), document.getTotalQty());
        assertWarehouses(service.get(500L), 11L, "WH_A", "一号仓", 11L, "WH_A", "一号仓");
        assertEquals(new BigDecimal("1.50"), savedItems.get(0).getUnitPrice());
        assertEquals(new BigDecimal("6.75"), savedItems.get(1).getAmount());
        verifyNoInteractions(stockService);
    }

    @Test void manualMaterialDraftRequiresNoArchiveAndConfirmBindsReceiptBeforeStock() {
        ProjectPurchaseInboundSaveReqVO req = manualMaterialRequest();
        ProjectMaterialDO matched = ProjectMaterialDO.builder().id(27L).materialName("轴承")
                .specModel("6205").unit("套").status(0).build();
        when(materialIdentityService.resolveForPurchase("轴承", "6205", "套", 166L, 186L))
                .thenReturn(matched);
        when(materialMapper.selectByIdForUpdate(27L)).thenReturn(matched);
        when(itemMapper.updateById(any(ProjectPurchaseInboundItemDO.class))).thenReturn(1);

        assertEquals(500L, service.create(req, 186L));
        assertNull(savedItems.get(0).getMaterialId());
        assertEquals("6205", service.get(500L).getItems().get(0).getSpecModel());
        assertEquals("6205", service.planItems(100L, 10L, "PROJECT").get(0).getSpecModel());
        verifyNoInteractions(materialIdentityService, stockService);

        service.confirm(500L, 186L);
        service.confirm(500L, 186L);

        InOrder order = inOrder(materialIdentityService, itemMapper, materialMapper, stockService, inboundBatchService);
        order.verify(materialIdentityService).resolveForPurchase("轴承", "6205", "套", 166L, 186L);
        order.verify(itemMapper).updateById(argThat((ProjectPurchaseInboundItemDO item) -> item.getId().equals(savedItems.get(0).getId())
                && item.getMaterialId().equals(27L)));
        order.verify(materialMapper).selectByIdForUpdate(27L);
        order.verify(stockService).increaseStock(argThat(stock -> stock.getMaterialId().equals(27L)
                && stock.getQty().compareTo(new BigDecimal("2")) == 0));
        order.verify(inboundBatchService).createForNewlyConfirmedInbound("project_purchase_inbound", 500L, 11L);
        order.verify(inboundBatchService).requireExistingForInbound("project_purchase_inbound", 500L, 11L);
        assertNull(approved.get(0).getMaterialId());
        verify(planItemMapper, never()).updateById(any(ProjectPlanPurchaseItemDO.class));
        verifyNoMoreInteractions(materialIdentityService, stockService);
    }

    @Test void confirmRejectsCatalogIdentityChangedBeforeLockBeforePosting() {
        service.create(manualMaterialRequest(), 186L);
        when(materialIdentityService.resolveForPurchase("轴承", "6205", "套", 166L, 186L))
                .thenReturn(ProjectMaterialDO.builder().id(27L).status(0).build());
        when(itemMapper.updateById(any(ProjectPurchaseInboundItemDO.class))).thenReturn(1);
        when(materialMapper.selectByIdForUpdate(27L)).thenReturn(ProjectMaterialDO.builder().id(27L)
                .materialName("轴承").specModel("6205").unit("箱").status(0).build());

        ServiceException error = assertThrows(ServiceException.class, () -> service.confirm(500L, 186L));

        assertTrue(error.getMessage().contains("档案名称、规格或单位已变化"));
        verifyNoInteractions(stockService, inboundBatchService);
    }

    @Test void manualMaterialChangedSnapshotIsRejectedBeforeCatalogOrStockWrites() {
        service.create(manualMaterialRequest(), 186L);
        savedItems.get(0).setSpecModel("并非获批规格");

        ServiceException error = assertThrows(ServiceException.class, () -> service.confirm(500L, 186L));

        assertTrue(error.getMessage().contains("批准内容不一致"));
        verifyNoInteractions(materialIdentityService, stockService, inboundBatchService);
        verify(planItemMapper, never()).updateById(any(ProjectPlanPurchaseItemDO.class));
        verify(itemMapper, never()).updateById(any(ProjectPurchaseInboundItemDO.class));
    }

    private ProjectPurchaseInboundSaveReqVO manualMaterialRequest() {
        ProjectPlanPurchaseItemDO source = approved.get(0);
        source.setManualMaterial(true);
        source.setMaterialId(null);
        source.setMaterialName("轴承");
        source.setSpecModel("6205");
        source.setUnit("套");
        ProjectPurchaseInboundSaveReqVO req = request();
        req.setItems(Collections.singletonList(req.getItems().get(0)));
        return req;
    }

    @Test void updateKeepsCurrentWarehouseAndReadsBackFreshCatalogName() {
        seed("draft");
        ProjectPurchaseInboundSaveReqVO req = request(); req.setId(500L);
        warehouses.get(11L).setName("更新仓名");
        service.update(req, 186L);
        assertWarehouses(service.get(500L), 11L, "WH_A", "更新仓名", 11L, "WH_A", "更新仓名");
        assertEquals("draft", document.getStatus());
        verifyNoInteractions(stockService);
    }

    @ParameterizedTest @NullSource @ValueSource(longs = {0, -1, 999, 33, 44})
    void createRejectsInvalidSecondWarehouseBeforeAnyWrite(Long warehouseId) {
        ProjectPurchaseInboundSaveReqVO req = request(); req.getItems().get(1).setWarehouseId(warehouseId);
        ServiceException error = assertThrows(ServiceException.class, () -> service.create(req, 186L));
        assertTrue(error.getMessage().contains("采购入库") && error.getMessage().contains("仓库"));
        assertNoWrite();
        assertNull(document);
    }

    @Test void updateRejectsInvalidSecondWarehouseBeforeReplacingDraft() {
        seed("draft");
        ProjectPurchaseInboundSaveReqVO req = request(); req.setId(500L);
        req.getItems().get(0).setWarehouseId(22L); req.getItems().get(1).setWarehouseId(null);
        assertThrows(ServiceException.class, () -> service.update(req, 186L));
        assertNoWrite();
        assertEquals(11L, savedItems.get(0).getWarehouseId());
        assertEquals(11L, savedItems.get(1).getWarehouseId());
    }

    @Test void confirmUsesEachSavedWarehouseAndRemainsIdempotent() {
        seed("draft");
        service.confirm(500L, 186L); service.confirm(500L, 186L);
        ArgumentCaptor<ProjectStockAdjustReqDTO> requests = ArgumentCaptor.forClass(ProjectStockAdjustReqDTO.class);
        verify(stockService, times(2)).increaseStock(requests.capture());
        assertStock(requests.getAllValues().get(0), savedItems.get(0), false);
        assertStock(requests.getAllValues().get(1), savedItems.get(1), false);
        verify(inboundMapper, times(1)).updateById(any(ProjectPurchaseInboundDO.class));
        assertEquals("confirmed", document.getStatus());
        assertEquals(186L, document.getConfirmUserId());
        assertNotNull(document.getConfirmTime());
        InOrder order = inOrder(stockService, inboundMapper, inboundBatchService);
        order.verify(stockService, times(2)).increaseStock(any());
        order.verify(inboundMapper).updateById(any(ProjectPurchaseInboundDO.class));
        order.verify(inboundBatchService).createForNewlyConfirmedInbound("project_purchase_inbound", 500L, 11L);
        order.verify(inboundBatchService).requireExistingForInbound("project_purchase_inbound", 500L, 11L);
        verifyNoMoreInteractions(inboundBatchService);
    }

    @ParameterizedTest @ValueSource(strings = {"disabled", "missing", "otherTenant", "changedCode", "missingId"})
    void confirmRevalidatesWholeDocumentBeforePosting(String change) {
        seed("draft"); invalidateSecondWarehouse(change);
        ServiceException error = assertThrows(ServiceException.class, () -> service.confirm(500L, 186L));
        assertTrue(error.getMessage().contains("采购入库") && error.getMessage().contains("仓库"));
        assertNoWrite();
        assertEquals("draft", document.getStatus());
    }

    @Test void reverseUsesOriginalWarehousesAndOriginalSourceKeysExactlyOnce() {
        seed("confirmed");
        service.reverse(500L, 186L, "原单冲销"); service.reverse(500L, 186L, "原单冲销");
        ArgumentCaptor<ProjectStockAdjustReqDTO> requests = ArgumentCaptor.forClass(ProjectStockAdjustReqDTO.class);
        verify(stockService, times(2)).decreaseStock(requests.capture());
        assertStock(requests.getAllValues().get(0), savedItems.get(0), true);
        assertStock(requests.getAllValues().get(1), savedItems.get(1), true);
        verify(inboundMapper, times(1)).updateById(any(ProjectPurchaseInboundDO.class));
        assertEquals("reversed", document.getStatus());
        assertEquals("原单冲销", document.getReverseReason());
    }

    @ParameterizedTest @ValueSource(strings = {"disabled", "missing", "otherTenant", "changedCode", "missingId"})
    void reverseRevalidatesWholeDocumentBeforeAnyDecrease(String change) {
        seed("confirmed"); invalidateSecondWarehouse(change);
        ServiceException error = assertThrows(ServiceException.class, () -> service.reverse(500L, 186L, "原单冲销"));
        assertTrue(error.getMessage().contains("采购入库") && error.getMessage().contains("仓库"));
        assertNoWrite();
        assertEquals("confirmed", document.getStatus());
    }

    @Test void createStillRejectsPartialSourceQuantity() {
        ProjectPurchaseInboundSaveReqVO req = request(); req.getItems().get(0).setQty(BigDecimal.ONE);
        assertTrue(assertThrows(ServiceException.class, () -> service.create(req, 186L)).getMessage().contains("批准数量一次入库"));
        assertNoWrite();
    }

    @Test void createAcceptsSelectedCompleteSourceWithoutRequiringOtherLines() {
        ProjectPurchaseInboundSaveReqVO req = request(); req.setItems(Collections.singletonList(req.getItems().get(0)));
        assertEquals(500L, service.create(req, 186L));
        assertEquals(1, savedItems.size()); assertEquals(1L, savedItems.get(0).getPlanItemId());
        assertEquals(new BigDecimal("2"), document.getTotalQty());
    }

    @Test void createStillRejectsAlreadyReceivedSource() {
        when(inboundMapper.selectConfirmedByPlanProject(100L, 10L)).thenReturn(Collections.singletonList(
                ProjectPurchaseInboundDO.builder().id(499L).build()));
        when(itemMapper.selectByInboundIds(Collections.singletonList(499L))).thenReturn(Collections.singletonList(
                ProjectPurchaseInboundItemDO.builder().planItemId(1L).qty(new BigDecimal("2")).build()));
        assertTrue(assertThrows(ServiceException.class, () -> service.create(request(), 186L)).getMessage().contains("不能重复入库"));
        assertNoWrite();
    }

    @Test void confirmStillRejectsChangedApprovedPriceBeforeStock() {
        seed("draft"); savedItems.get(1).setUnitPrice(BigDecimal.ONE);
        assertTrue(assertThrows(ServiceException.class, () -> service.confirm(500L, 186L)).getMessage().contains("批准内容不一致"));
        assertNoWrite();
    }

    @ParameterizedTest @NullSource @ValueSource(strings = {"", " ", "abc", "0", "-1", "33", "44", "999", "9223372036854775808"})
    void createRejectsMissingInvalidOrUnavailableCurrentWarehouse(String warehouseId) {
        ProjectPurchaseInboundSaveReqVO req = request(); req.setWarehouseId(warehouseId);
        ServiceException error = assertThrows(ServiceException.class, () -> service.create(req, 186L));
        assertTrue(error.getMessage().contains("采购入库") && error.getMessage().contains("仓库"));
        assertNoWrite();
    }

    @Test void missingCurrentWarehouseFailsBeanValidation() {
        ProjectPurchaseInboundSaveReqVO req = request(); req.setWarehouseId(null);
        try (javax.validation.ValidatorFactory factory = javax.validation.Validation.buildDefaultValidatorFactory()) {
            assertTrue(factory.getValidator().validate(req).stream().anyMatch(v ->
                    "warehouseId".equals(v.getPropertyPath().toString()) && v.getMessage().contains("当前仓库")));
        }
    }

    @Test void createRejectsMixedWarehousesBeforeAnyWrite() {
        ProjectPurchaseInboundSaveReqVO req = request(); req.getItems().get(1).setWarehouseId(22L);
        assertTrue(assertThrows(ServiceException.class, () -> service.create(req, 186L)).getMessage().contains("仓库"));
        assertNoWrite();
    }

    @Test void updateRejectsMissingCurrentWarehouseBeforeAnyWrite() {
        seed("draft"); ProjectPurchaseInboundSaveReqVO req = request(); req.setId(500L); req.setWarehouseId(null);
        assertThrows(ServiceException.class, () -> service.update(req, 186L)); assertNoWrite();
    }

    @Test void updateRejectsRebindingExistingDocumentToAnotherCurrentWarehouse() {
        seed("draft"); ProjectPurchaseInboundSaveReqVO req = request(); req.setId(500L); req.setWarehouseId("22");
        req.getItems().forEach(item -> item.setWarehouseId(22L));
        assertThrows(ServiceException.class, () -> service.update(req, 186L)); assertNoWrite();
        assertEquals(11L, savedItems.get(0).getWarehouseId());
    }

    @Test void updateRejectsLegacyMixedWarehouseDocumentWithoutRewritingIt() {
        seed("draft"); savedItems.get(1).setWarehouseId(22L); savedItems.get(1).setWarehouseCode("WH_B");
        savedItems.get(1).setWarehouseName("二号仓");
        ProjectPurchaseInboundSaveReqVO req = request(); req.setId(500L);
        assertThrows(ServiceException.class, () -> service.update(req, 186L)); assertNoWrite();
        assertEquals(22L, savedItems.get(1).getWarehouseId());
    }

    @Test void confirmRejectsStoredMixedWarehousesBeforeStock() {
        seed("draft"); savedItems.get(1).setWarehouseId(22L); savedItems.get(1).setWarehouseCode("WH_B");
        savedItems.get(1).setWarehouseName("二号仓");
        assertTrue(assertThrows(ServiceException.class, () -> service.confirm(500L, 186L)).getMessage().contains("仓库"));
        assertNoWrite();
    }

    @Test void createKeepsLargeStringWarehouseIdExact() {
        Long id = 9007199254740993L; warehouses.put(id, warehouse(id, "WH_BIG", "大编号仓", 166L, 0));
        ProjectPurchaseInboundSaveReqVO req = request(); req.setWarehouseId(id.toString());
        req.getItems().forEach(item -> item.setWarehouseId(id)); service.create(req, 186L);
        assertEquals(id, service.get(500L).getItems().get(0).getWarehouseId());
    }

    @ParameterizedTest @CsvSource({"PROJECT,1.123456789", "PROJECT,0.000000001", "PROJECT,99999999999999999.99",
            "COMPANY,1.123456789", "COMPANY,0.000000001", "COMPANY,99999999999999999.99"})
    void approvedPriceRejectsPrecisionOutsideExistingEightDecimalContract(String owner, String price) {
        ProjectPurchaseInboundSaveReqVO req = ownedRequest(owner);
        approved.get(0).setUnitPrice(new BigDecimal(price));
        assertTrue(assertThrows(ServiceException.class, () -> service.create(req, 186L))
                .getMessage().contains("采购"));
        assertNoWrite();
    }

    @ParameterizedTest @ValueSource(strings = {"PROJECT", "COMPANY"})
    void approvedFractionalQuantityCannotBeSilentlyCarriedIntoInbound(String owner) {
        approved.get(0).setQty(new BigDecimal("1.5"));
        assertTrue(assertThrows(ServiceException.class, () -> service.create(ownedRequest(owner), 186L))
                .getMessage().contains("正整数"));
        assertNoWrite();
    }

    private ProjectPurchaseInboundSaveReqVO ownedRequest(String owner) {
        Long projectId = "PROJECT".equals(owner) ? 10L : null;
        approved.forEach(source -> { source.setOwnerType(owner); source.setProjectId(projectId); });
        ProjectPurchaseInboundSaveReqVO req = request(); req.setOwnerType(owner); req.setProjectId(projectId);
        return req;
    }

    @Test void confirmPassesExplicitOperatorToEveryStockRequest() {
        seed("draft"); service.confirm(500L, 186L);
        ArgumentCaptor<ProjectStockAdjustReqDTO> requests = ArgumentCaptor.forClass(ProjectStockAdjustReqDTO.class);
        verify(stockService, times(2)).increaseStock(requests.capture());
        assertTrue(requests.getAllValues().stream().allMatch(req -> Long.valueOf(186L).equals(req.getOperatorUserId())));
    }

    private void assertNoWrite() {
        verify(inboundMapper, never()).insert(any(ProjectPurchaseInboundDO.class));
        verify(inboundMapper, never()).updateById(any(ProjectPurchaseInboundDO.class));
        verify(inboundMapper, never()).updateDraft(any(ProjectPurchaseInboundDO.class));
        verify(itemMapper, never()).insert(any(ProjectPurchaseInboundItemDO.class));
        verify(itemMapper, never()).deleteByInboundId(anyLong());
        verifyNoInteractions(stockService, operationLogService);
    }

    private void assertStock(ProjectStockAdjustReqDTO request, ProjectPurchaseInboundItemDO item, boolean reverse) {
        String key = "project_purchase_inbound:500:" + item.getId();
        assertEquals(item.getWarehouseCode(), request.getWarehouseCode());
        assertEquals(item.getWarehouseName(), request.getWarehouseName());
        assertEquals(item.getMaterialId(), request.getMaterialId());
        assertEquals(10L, request.getProjectId());
        assertEquals(item.getQty(), request.getQty());
        assertEquals(item.getUnitPrice(), request.getUnitPrice());
        assertEquals(item.getAmount(), request.getAmount());
        assertEquals(reverse, request.getReverseFlag());
        assertEquals(reverse ? "reverse:" + key : key, request.getIdempotencyKey());
        assertEquals(reverse ? key : null, request.getReverseSourceIdempotencyKey());
        assertEquals(item.getId(), request.getBizItemId());
    }

    private void assertWarehouses(ProjectPurchaseInboundRespVO response, Long id1, String code1, String name1,
                                  Long id2, String code2, String name2) {
        assertEquals(2, response.getItems().size());
        assertEquals(id1, response.getItems().get(0).getWarehouseId());
        assertEquals(code1, response.getItems().get(0).getWarehouseCode());
        assertEquals(name1, response.getItems().get(0).getWarehouseName());
        assertEquals(id2, response.getItems().get(1).getWarehouseId());
        assertEquals(code2, response.getItems().get(1).getWarehouseCode());
        assertEquals(name2, response.getItems().get(1).getWarehouseName());
    }

    private void invalidateSecondWarehouse(String change) {
        Long id = savedItems.get(1).getWarehouseId();
        if ("disabled".equals(change)) warehouses.get(id).setStatus(1);
        if ("missing".equals(change)) warehouses.remove(id);
        if ("otherTenant".equals(change)) warehouses.get(id).setTenantId(167L);
        if ("changedCode".equals(change)) warehouses.get(id).setCode("WH_CHANGED");
        if ("missingId".equals(change)) savedItems.get(1).setWarehouseId(null);
    }

    private void seed(String status) {
        document = ProjectPurchaseInboundDO.builder().id(500L).inboundNo("RK-500").planApprovalId(100L)
                .planNo("CG-100").projectId(10L).status(status).totalQty(new BigDecimal("5")).build();
        for (int index = 0; index < approved.size(); index++) {
            ProjectPlanPurchaseItemDO source = approved.get(index);
            ProjectWarehouseDO warehouse = warehouses.get(index == 0 || "draft".equals(status) ? 11L : 22L);
            savedItems.add(ProjectPurchaseInboundItemDO.builder().id(++itemId).inboundId(500L)
                    .planItemId(source.getId()).materialId(source.getMaterialId()).materialName(source.getMaterialName())
                    .unit(source.getUnit()).qty(source.getQty()).unitPrice(source.getUnitPrice())
                    .amount(source.getQty().multiply(source.getUnitPrice()))
                    .warehouseId(warehouse.getId()).warehouseCode(warehouse.getCode()).warehouseName(warehouse.getName()).build());
        }
    }

    private ProjectPurchaseInboundSaveReqVO request() {
        ProjectPurchaseInboundSaveReqVO req = new ProjectPurchaseInboundSaveReqVO();
        req.setOwnerType("PROJECT");
        req.setWarehouseId("11");
        req.setInboundNo("RK-500"); req.setProjectId(10L); req.setPlanApprovalId(100L); req.setInboundDate(LocalDate.of(2026, 10, 22));
        List<ProjectPurchaseInboundSaveReqVO.Item> items = new ArrayList<>();
        for (int index = 0; index < approved.size(); index++) {
            ProjectPurchaseInboundSaveReqVO.Item item = new ProjectPurchaseInboundSaveReqVO.Item();
            item.setPlanItemId(approved.get(index).getId()); item.setQty(approved.get(index).getQty());
            item.setWarehouseId(11L); items.add(item);
        }
        req.setItems(items); return req;
    }

    private ProjectPlanPurchaseItemDO source(Long id, Long materialId, String qty, String price) {
        return ProjectPlanPurchaseItemDO.builder().id(id).planApprovalId(100L).ownerType("PROJECT").projectId(10L)
                .materialId(materialId).materialName("物料" + materialId).unit("件")
                .qty(new BigDecimal(qty)).unitPrice(new BigDecimal(price)).build();
    }

    private ProjectWarehouseDO warehouse(Long id, String code, String name, Long tenantId, Integer status) {
        ProjectWarehouseDO row = ProjectWarehouseDO.builder().id(id).code(code).name(name).status(status).build();
        row.setTenantId(tenantId); return row;
    }
}
