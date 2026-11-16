package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseStockRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionPolicy;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseStockQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectMaterialRequisitionStockValidationTest {
    private ProjectMaterialRequisitionServiceImpl service;
    private ProjectMaterialRequisitionMapper headers;
    private ProjectMaterialRequisitionItemMapper items;
    private ProjectWarehouseStockQueryService stockQuery;
    private BpmProcessInstanceApi processes;
    private ProjectCustomIndexService indexes;
    private ProjectOperationLogService logs;
    private ApplicationEventPublisher events;
    private ProjectMaterialRequisitionSaveReqVO request;

    @BeforeEach
    void setUp() {
        service = new ProjectMaterialRequisitionServiceImpl();
        headers = mock(ProjectMaterialRequisitionMapper.class);
        items = mock(ProjectMaterialRequisitionItemMapper.class);
        stockQuery = mock(ProjectWarehouseStockQueryService.class);
        processes = mock(BpmProcessInstanceApi.class);
        indexes = mock(ProjectCustomIndexService.class);
        logs = mock(ProjectOperationLogService.class);
        events = mock(ApplicationEventPublisher.class);
        ProjectWarehouseService warehouses = mock(ProjectWarehouseService.class);
        ProjectMaterialMapper materials = mock(ProjectMaterialMapper.class);
        ProjectMaterialRequisitionStockService stock = new ProjectMaterialRequisitionStockService();
        ReflectionTestUtils.setField(stock, "warehouseService", warehouses);
        ReflectionTestUtils.setField(stock, "stockQueryService", stockQuery);
        ReflectionTestUtils.setField(service, "requisitionStockService", stock);
        ReflectionTestUtils.setField(service, "warehouseService", warehouses);
        ReflectionTestUtils.setField(service, "projectMaterialMapper", materials);
        ReflectionTestUtils.setField(service, "projectMaterialRequisitionMapper", headers);
        ReflectionTestUtils.setField(service, "projectMaterialRequisitionItemMapper", items);
        ReflectionTestUtils.setField(service, "ownershipPolicy", new ProjectMaterialRequisitionOwnershipPolicy());
        ReflectionTestUtils.setField(service, "applicationActionPolicy", new ProjectApplicationActionPolicy());
        ReflectionTestUtils.setField(service, "projectCustomIndexService", indexes);
        ReflectionTestUtils.setField(service, "processInstanceApi", processes);
        ReflectionTestUtils.setField(service, "projectOperationLogService", logs);
        ReflectionTestUtils.setField(service, "applicationEventPublisher", events);
        ReflectionTestUtils.setField(service, "projectApplicationProcessConfigService", mock(ProjectApplicationProcessConfigService.class));
        Map<Long, ProjectWarehouseDO> warehouseMap = new LinkedHashMap<>();
        warehouseMap.put(11L, ProjectWarehouseDO.builder().id(11L).code("A").name("甲仓").build());
        warehouseMap.put(12L, ProjectWarehouseDO.builder().id(12L).code("B").name("乙仓").build());
        when(warehouses.requireAvailableInOrder(anyList(), anyString())).thenReturn(warehouseMap);
        when(materials.selectById(anyLong())).thenAnswer(call -> ProjectMaterialDO.builder()
                .id(call.getArgument(0)).materialName("同名物料").referencePrice(BigDecimal.ONE).build());
        when(stockQuery.getRequisitionStock(anyLong(), anyLong())).thenAnswer(call -> {
            ProjectWarehouseStockRespVO result = new ProjectWarehouseStockRespVO();
            result.setWarehouseId(call.getArgument(0));
            result.setMaterialId(call.getArgument(1));
            result.setWarehouseName("甲仓");
            result.setMaterialName("同名物料");
            result.setAvailableStock(new BigDecimal("10"));
            return result;
        });
        ProjectMaterialRequisitionDO existing = ProjectMaterialRequisitionDO.builder().id(100L)
                .applicantUserId(7L).approvalStatus("draft")
                .versionNo(1).latestFlag(true).build();
        existing.setCreator("7");
        when(headers.selectByIdForUpdate(100L)).thenReturn(existing);
        when(headers.insert(any(ProjectMaterialRequisitionDO.class))).thenAnswer(call -> {
            ((ProjectMaterialRequisitionDO) call.getArgument(0)).setId(100L);
            return 1;
        });
        when(headers.updateDraft(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);
        when(headers.updateById(any(ProjectMaterialRequisitionDO.class))).thenReturn(1);
        when(items.insert(any(ProjectMaterialRequisitionItemDO.class))).thenReturn(1);
        when(items.deleteByRequisitionId(100L)).thenAnswer(call -> request.getItems().size());
        when(items.selectListByRequisitionId(100L)).thenAnswer(call -> persistedItems());
        when(processes.createProcessInstance(anyLong(), any())).thenReturn("process-032");
        request = new ProjectMaterialRequisitionSaveReqVO();
        request.setId(100L);
        request.setRequisitionNo("LL-032-STOCK");
        request.setOwnerType("COMPANY");
        request.setApplicantUserId(7L);
        request.setItems(Collections.singletonList(line(11L, 20L, "14")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"create", "createMy", "update", "updateMy", "submit", "submitMy"})
    void rejectsFourteenWhenAvailableTenBeforeAnyWrite(String entry) {
        ServiceException error = assertThrows(ServiceException.class, () -> invoke(entry));
        assertTrue(error.getMessage().contains("库存不足"), error.getMessage());
        assertTrue(error.getMessage().contains("14"), error.getMessage());
        assertTrue(error.getMessage().contains("10"), error.getMessage());
        assertNoWrites();
    }

    @ParameterizedTest
    @ValueSource(strings = {"create", "createMy", "update", "updateMy", "submit", "submitMy"})
    void sumsRepeatedWarehouseAndMaterialBeforeAnyWrite(String entry) {
        request.setItems(Arrays.asList(line(11L, 20L, "6"), line(11L, 20L, "5")));
        assertTrue(assertThrows(ServiceException.class, () -> invoke(entry)).getMessage().contains("库存不足"));
        assertNoWrites();
    }

    @ParameterizedTest
    @ValueSource(strings = {"create", "createMy", "update", "updateMy", "submit", "submitMy"})
    void allowsExactlyAvailableQuantity(String entry) {
        request.setItems(Collections.singletonList(line(11L, 20L, "10")));
        assertDoesNotThrow(() -> invoke(entry));
        verify(stockQuery).getRequisitionStock(11L, 20L);
        if (entry.startsWith("submit")) verify(processes).createProcessInstance(eq(7L), any());
        else if (entry.startsWith("update")) verify(headers).updateDraft(any());
        else verify(headers).insert(any(ProjectMaterialRequisitionDO.class));
    }

    @Test
    void checksSameNamedMaterialsAndDifferentWarehousesIndependently() {
        request.setItems(Arrays.asList(line(11L, 20L, "10"), line(12L, 20L, "10"), line(11L, 21L, "10")));
        service.createMaterialRequisition(7L, null, request);
        verify(stockQuery).getRequisitionStock(11L, 20L);
        verify(stockQuery).getRequisitionStock(12L, 20L);
        verify(stockQuery).getRequisitionStock(11L, 21L);
    }

    @Test
    void groupsDecimalQuantitiesWithoutRounding() {
        request.setItems(Arrays.asList(line(11L, 20L, "5.0001"), line(11L, 20L, "5")));
        assertTrue(assertThrows(ServiceException.class, () -> invoke("create")).getMessage().contains("库存不足"));
        assertNoWrites();
    }

    @Test
    void missingBalanceIsZeroAvailableAndCannotSave() {
        ProjectWarehouseStockRespVO empty = new ProjectWarehouseStockRespVO();
        empty.setWarehouseId(11L);
        empty.setMaterialId(20L);
        empty.setAvailableStock(BigDecimal.ZERO);
        when(stockQuery.getRequisitionStock(11L, 20L)).thenReturn(empty);
        assertThrows(ServiceException.class, () -> invoke("create"));
        assertNoWrites();
    }

    @Test
    void missingInventoryDataCannotSave() {
        when(stockQuery.getRequisitionStock(11L, 20L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> invoke("create"));
        assertNoWrites();
    }

    private void invoke(String entry) {
        switch (entry) {
            case "create": service.createMaterialRequisition(7L, null, request); break;
            case "createMy": service.createMyMaterialRequisition(7L, null, request); break;
            case "update": service.updateMaterialRequisition(7L, request); break;
            case "updateMy": service.updateMyMaterialRequisition(7L, request); break;
            case "submit": service.submitMaterialRequisition(7L, 100L, null); break;
            case "submitMy": service.submitMyMaterialRequisition(7L, 100L, null); break;
            default: fail(entry);
        }
    }

    private void assertNoWrites() {
        verify(headers, never()).insert(any(ProjectMaterialRequisitionDO.class));
        verify(headers, never()).updateDraft(any());
        verify(headers, never()).updateById(any(ProjectMaterialRequisitionDO.class));
        verify(items, never()).deleteByRequisitionId(anyLong());
        verify(items, never()).insert(any(ProjectMaterialRequisitionItemDO.class));
        verifyNoInteractions(processes, indexes, logs, events);
    }

    private ProjectMaterialRequisitionSaveReqVO.Item line(Long warehouse, Long material, String quantity) {
        ProjectMaterialRequisitionSaveReqVO.Item line = new ProjectMaterialRequisitionSaveReqVO.Item();
        line.setWarehouseId(warehouse);
        line.setMaterialId(material);
        line.setQty(new BigDecimal(quantity));
        return line;
    }

    private List<ProjectMaterialRequisitionItemDO> persistedItems() {
        return request.getItems().stream().map(line -> ProjectMaterialRequisitionItemDO.builder()
                .id(200L).requisitionId(100L).warehouseId(line.getWarehouseId())
                .warehouseCode(line.getWarehouseId() == 11L ? "A" : "B")
                .materialId(line.getMaterialId()).qty(line.getQty()).build()).collect(Collectors.toList());
    }
}
