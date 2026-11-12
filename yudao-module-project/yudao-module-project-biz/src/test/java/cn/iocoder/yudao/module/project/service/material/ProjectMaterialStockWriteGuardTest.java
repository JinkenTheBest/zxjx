package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectMaterialStockWriteGuardTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectMaterialServiceImpl service;
    @Mock
    private ProjectMaterialMapper mapper;
    @Mock
    private ProjectCustomIndexService customIndexService;
    @Mock
    private ProjectOperationLogService operationLogService;
    @Mock
    private ProjectMaterialStockAdjustmentService stockAdjustmentService;

    @ParameterizedTest
    @CsvSource(value = {"1,null", "-1,0", "0,1", "null,-1"}, nullValues = "null")
    void createRejectsEveryNonZeroStockBeforeWrites(BigDecimal current, BigDecimal available) {
        ProjectMaterialSaveReqVO req = request(current, available);
        stubInsert();

        assertStockWriteRejected(() -> service.createMaterial(req));

        verify(mapper, never()).insert(any(ProjectMaterialDO.class));
        verifyNoInteractions(customIndexService, operationLogService, stockAdjustmentService);
    }

    @ParameterizedTest
    @CsvSource(value = {"null,null", "0.0000,-0.00"}, nullValues = "null")
    void createWithoutStockPersistsExplicitZeroAndKeepsArchiveFields(BigDecimal current, BigDecimal available) {
        ProjectMaterialSaveReqVO req = request(current, available);
        stubInsert();

        assertEquals(101L, service.createMaterial(req));

        ArgumentCaptor<ProjectMaterialDO> saved = ArgumentCaptor.forClass(ProjectMaterialDO.class);
        verify(mapper).insert(saved.capture());
        assertEquals(BigDecimal.ZERO, saved.getValue().getCurrentStock());
        assertEquals(BigDecimal.ZERO, saved.getValue().getAvailableStock());
        assertEquals("钢板", saved.getValue().getMaterialName());
        assertEquals("张", saved.getValue().getUnit());
        assertEquals(req.getReferencePrice(), saved.getValue().getReferencePrice());
        assertEquals(req.getSafeStock(), saved.getValue().getSafeStock());
        verify(customIndexService).refreshIndex("project_material", 101L, req.getCustomData());
        verifyNoInteractions(operationLogService, stockAdjustmentService);
    }

    @ParameterizedTest
    @CsvSource({"9,8", "10,9", "0,8", "-1,8", "10,-1"})
    void updateRejectsStockDifferentFromLockedRecordBeforeWrites(BigDecimal current, BigDecimal available) {
        ProjectMaterialSaveReqVO req = request(current, available);
        stubLockedMaterial(new BigDecimal("10"), new BigDecimal("8"));

        assertStockWriteRejected(() -> service.updateMaterial(req));

        verify(mapper).selectByIdForUpdate(101L);
        verify(mapper, never()).updateById(any(ProjectMaterialDO.class));
        verifyNoInteractions(customIndexService, operationLogService, stockAdjustmentService);
    }

    @ParameterizedTest
    @CsvSource(value = {"null,null", "10.0000,8.0", "10,null", "null,8"}, nullValues = "null")
    void archiveUpdateNeverIncludesStockEvenIfRequestRepeatsItsCurrentValue(BigDecimal current, BigDecimal available) {
        ProjectMaterialSaveReqVO req = request(current, available);
        stubLockedMaterial(new BigDecimal("10"), new BigDecimal("8"));

        service.updateMaterial(req);

        ArgumentCaptor<ProjectMaterialDO> saved = ArgumentCaptor.forClass(ProjectMaterialDO.class);
        verify(mapper).selectByIdForUpdate(101L);
        verify(mapper).updateById(saved.capture());
        assertNull(saved.getValue().getCurrentStock());
        assertNull(saved.getValue().getAvailableStock());
        assertEquals(req.getMaterialName(), saved.getValue().getMaterialName());
        assertEquals(req.getReferencePrice(), saved.getValue().getReferencePrice());
        assertEquals(req.getCustomData(), saved.getValue().getCustomData());
        verify(customIndexService).refreshIndex("project_material", 101L, req.getCustomData());
        verifyNoInteractions(operationLogService, stockAdjustmentService);
    }

    @Test
    void updateDoesNotTreatMissingExistingStockAsZero() {
        stubLockedMaterial(null, null);

        assertStockWriteRejected(() -> service.updateMaterial(request(BigDecimal.ZERO, null)));

        verify(mapper, never()).updateById(any(ProjectMaterialDO.class));
        verifyNoInteractions(customIndexService, operationLogService, stockAdjustmentService);
    }

    private ProjectMaterialSaveReqVO request(BigDecimal current, BigDecimal available) {
        ProjectMaterialSaveReqVO req = new ProjectMaterialSaveReqVO();
        req.setId(101L);
        req.setMaterialCode("MAT-GUARD");
        req.setMaterialName("钢板");
        req.setUnit("张");
        req.setStatus(0);
        req.setCurrentStock(current);
        req.setAvailableStock(available);
        req.setSafeStock(new BigDecimal("20"));
        req.setReferencePrice(new BigDecimal("12.50"));
        req.setCustomData(Collections.singletonMap("grade", "A"));
        return req;
    }

    private void stubInsert() {
        // 旧入口写入后的回查也可成功，让红灯只来自缺失的库存写入限制。
        lenient().when(mapper.insert(any(ProjectMaterialDO.class))).thenAnswer(invocation -> {
            ProjectMaterialDO saved = invocation.getArgument(0);
            saved.setId(101L);
            lenient().when(mapper.selectById(101L)).thenReturn(saved);
            return 1;
        });
    }

    private void stubLockedMaterial(BigDecimal current, BigDecimal available) {
        ProjectMaterialDO stored = ProjectMaterialDO.builder().id(101L).materialCode("MAT-GUARD")
                .currentStock(current).availableStock(available).build();
        when(mapper.selectByIdForUpdate(101L)).thenReturn(stored);
        lenient().when(mapper.updateById(any(ProjectMaterialDO.class))).thenReturn(1);
        lenient().when(mapper.selectById(101L)).thenReturn(stored);
    }

    private void assertStockWriteRejected(org.junit.jupiter.api.function.Executable action) {
        ServiceException failure = assertThrows(ServiceException.class, action);
        assertEquals(BAD_REQUEST.getCode(), failure.getCode());
        assertEquals("物料保存失败：库存只能通过首次初始化或出入库变更", failure.getMessage());
    }
}
