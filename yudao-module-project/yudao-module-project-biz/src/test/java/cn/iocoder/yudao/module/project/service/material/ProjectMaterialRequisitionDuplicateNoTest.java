package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionPolicy;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.Arguments;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.Collections;
import java.util.stream.Stream;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_REQUISITION_NO_DUPLICATE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectMaterialRequisitionDuplicateNoTest {
    private ProjectMaterialRequisitionServiceImpl service;
    private ProjectMaterialRequisitionMapper headers;
    private ProjectMaterialRequisitionItemMapper items;
    private ProjectCustomIndexService indexes;
    private ProjectMaterialRequisitionSaveReqVO request;
    private ProjectMaterialRequisitionDO existing;

    @BeforeEach
    void setUp() {
        service = new ProjectMaterialRequisitionServiceImpl();
        headers = mock(ProjectMaterialRequisitionMapper.class);
        items = mock(ProjectMaterialRequisitionItemMapper.class);
        indexes = mock(ProjectCustomIndexService.class);
        ProjectMaterialMapper materials = mock(ProjectMaterialMapper.class);
        ProjectWarehouseService warehouses = mock(ProjectWarehouseService.class);
        ReflectionTestUtils.setField(service, "projectMaterialRequisitionMapper", headers);
        ReflectionTestUtils.setField(service, "projectMaterialRequisitionItemMapper", items);
        ReflectionTestUtils.setField(service, "projectCustomIndexService", indexes);
        ReflectionTestUtils.setField(service, "projectMaterialMapper", materials);
        ReflectionTestUtils.setField(service, "warehouseService", warehouses);
        ReflectionTestUtils.setField(service, "requisitionStockService", mock(ProjectMaterialRequisitionStockService.class));
        ReflectionTestUtils.setField(service, "ownershipPolicy", new ProjectMaterialRequisitionOwnershipPolicy());
        ReflectionTestUtils.setField(service, "applicationActionPolicy", new ProjectApplicationActionPolicy());
        when(headers.insert(any(ProjectMaterialRequisitionDO.class))).thenAnswer(call -> {
            ((ProjectMaterialRequisitionDO) call.getArgument(0)).setId(100L); return 1;
        });
        when(headers.updateDraft(any())).thenReturn(1);
        when(items.insert(any(ProjectMaterialRequisitionItemDO.class))).thenReturn(1);
        when(items.selectListByRequisitionId(100L)).thenReturn(Collections.emptyList());
        when(materials.selectById(20L)).thenReturn(ProjectMaterialDO.builder().id(20L).referencePrice(BigDecimal.ONE).build());
        when(warehouses.requireAvailableInOrder(anyList(), anyString())).thenReturn(Collections.singletonMap(11L,
                ProjectWarehouseDO.builder().id(11L).code("A").name("甲仓").build()));
        existing = ProjectMaterialRequisitionDO.builder().id(100L).requisitionNo("LL-032-DUP")
                .approvalStatus("draft").latestFlag(true).versionNo(1).applicantUserId(7L).build();
        existing.setCreator("7");
        when(headers.selectByIdForUpdate(100L)).thenReturn(existing);
        request = new ProjectMaterialRequisitionSaveReqVO();
        request.setId(100L); request.setRequisitionNo("LL-032-DUP"); request.setOwnerType("COMPANY"); request.setApplicantUserId(7L);
        ProjectMaterialRequisitionSaveReqVO.Item line = new ProjectMaterialRequisitionSaveReqVO.Item();
        line.setMaterialId(20L); line.setWarehouseId(11L); line.setQty(new BigDecimal("5"));
        request.setItems(Collections.singletonList(line));
    }

    static Stream<Arguments> entryAndKey() {
        return Stream.of("create", "createMy", "update", "updateMy").flatMap(entry ->
                Stream.of("uk_requisition_no", "project_material_requisition.uk_requisition_no")
                        .map(key -> Arguments.of(entry, key)));
    }

    @ParameterizedTest
    @MethodSource("entryAndKey")
    void duplicateAtHeaderWriteReturnsChineseBusinessFailure(String entry, String key) {
        // 预检未见记录（如逻辑删除、数据可见范围或并发插入），但真实唯一约束仍生效。
        failHeader(duplicate(key));
        ServiceException error = assertThrows(ServiceException.class, () -> invoke(entry));
        assertEquals(MATERIAL_REQUISITION_NO_DUPLICATE.getCode(), error.getCode());
        assertEquals("领料申请保存失败：申请单号已被使用，请更换单号", error.getMessage());
        assertNoFollowingWrites();
    }

    @ParameterizedTest
    @ValueSource(strings = {"create", "createMy", "update", "updateMy"})
    void unknownConstraintIsNotMisreportedAsDuplicateNumber(String entry) {
        DuplicateKeyException error = duplicate("PRIMARY"); failHeader(error);
        assertSame(error, assertThrows(DuplicateKeyException.class, () -> invoke(entry)));
        assertNoFollowingWrites();
    }

    @ParameterizedTest
    @ValueSource(strings = {"create", "createMy", "update", "updateMy"})
    void similarConstraintNameIsNotMisreported(String entry) {
        DuplicateKeyException error = duplicate("uk_requisition_no_other"); failHeader(error);
        assertSame(error, assertThrows(DuplicateKeyException.class, () -> invoke(entry)));
        assertNoFollowingWrites();
    }

    @ParameterizedTest
    @ValueSource(strings = {"create", "createMy", "update", "updateMy"})
    void otherDatabaseFailureIsNotSwallowed(String entry) {
        DataAccessResourceFailureException error = new DataAccessResourceFailureException("数据库不可用");
        failHeader(error);
        assertSame(error, assertThrows(DataAccessResourceFailureException.class, () -> invoke(entry)));
        assertNoFollowingWrites();
    }

    @ParameterizedTest
    @ValueSource(strings = {"create", "createMy", "update", "updateMy"})
    void normalSaveStillWritesItemsAndRefreshesIndex(String entry) {
        assertDoesNotThrow(() -> invoke(entry));
        verify(items).insert(argThat((ProjectMaterialRequisitionItemDO line) -> Long.valueOf(100L).equals(line.getRequisitionId()) && line.getQty().compareTo(new BigDecimal("5")) == 0));
        verify(indexes).refreshIndex(eq(ProjectMaterialRequisitionServiceImpl.PROCESS_KEY), eq(100L), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"create", "update"})
    void precheckDuplicateUsesSameChineseFailure(String entry) {
        when(headers.selectByRequisitionNo("LL-032-DUP")).thenReturn(ProjectMaterialRequisitionDO.builder().id(200L).build());
        ServiceException error = assertThrows(ServiceException.class, () -> invoke(entry));
        assertEquals(MATERIAL_REQUISITION_NO_DUPLICATE.getCode(), error.getCode());
        assertEquals("领料申请保存失败：申请单号已被使用，请更换单号", error.getMessage());
        verify(headers, never()).insert(any(ProjectMaterialRequisitionDO.class));
        verify(headers, never()).updateDraft(any());
        assertNoFollowingWrites();
    }

    @ParameterizedTest
    @ValueSource(strings = {"update", "updateMy"})
    void keepingOwnNumberDoesNotBecomeDuplicate(String entry) {
        when(headers.selectByRequisitionNo("LL-032-DUP")).thenReturn(existing);
        assertDoesNotThrow(() -> invoke(entry)); verify(headers).updateDraft(any());
    }

    private DuplicateKeyException duplicate(String key) {
        return new DuplicateKeyException("单据头写入唯一约束冲突", new SQLIntegrityConstraintViolationException(
                "Duplicate entry 'LL-032-DUP-166' for key '" + key + "'", "23000", 1062));
    }
    private void failHeader(RuntimeException error) {
        doThrow(error).when(headers).insert(any(ProjectMaterialRequisitionDO.class));
        doThrow(error).when(headers).updateDraft(any());
    }
    private void invoke(String entry) {
        switch (entry) {
            case "create": service.createMaterialRequisition(7L, null, request); break;
            case "createMy": service.createMyMaterialRequisition(7L, null, request); break;
            case "update": service.updateMaterialRequisition(7L, request); break;
            case "updateMy": service.updateMyMaterialRequisition(7L, request); break;
            default: fail(entry);
        }
    }
    private void assertNoFollowingWrites() {
        verify(items, never()).deleteByRequisitionId(anyLong());
        verify(items, never()).insert(any(ProjectMaterialRequisitionItemDO.class));
        verifyNoInteractions(indexes);
    }
}
