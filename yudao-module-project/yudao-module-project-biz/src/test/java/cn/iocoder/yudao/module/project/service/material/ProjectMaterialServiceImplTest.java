package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectMaterialServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectMaterialServiceImpl projectMaterialService;

    @Mock
    private ProjectMaterialMapper projectMaterialMapper;
    @Mock
    private ProjectCustomIndexService projectCustomIndexService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @Test
    void testCreateMaterial_success() {
        ProjectMaterialSaveReqVO createReqVO = randomPojo(ProjectMaterialSaveReqVO.class, o -> {
            o.setId(null);
            o.setMaterialCode("MAT-001");
            o.setSafeStock(new BigDecimal("0.0000"));
            o.setCurrentStock(null);
            o.setAvailableStock(null);
        });
        doAnswer(invocation -> {
            ProjectMaterialDO material = invocation.getArgument(0);
            material.setId(100L);
            return 1;
        }).when(projectMaterialMapper).insert(any(ProjectMaterialDO.class));

        Long materialId = projectMaterialService.createMaterial(createReqVO);

        assertEquals(100L, materialId);
        verify(projectMaterialMapper).insert(any(ProjectMaterialDO.class));
        verify(projectCustomIndexService).refreshIndex(eq("project_material"), eq(100L),
                eq(createReqVO.getCustomData()));
    }

    @Test
    void testCreateMaterial_materialCodeDuplicate() {
        ProjectMaterialSaveReqVO createReqVO = randomPojo(ProjectMaterialSaveReqVO.class, o -> {
            o.setId(null);
            o.setMaterialCode("MAT-DUP");
            o.setSafeStock(null);
            o.setCurrentStock(null);
            o.setAvailableStock(null);
        });
        when(projectMaterialMapper.selectByMaterialCode(eq("MAT-DUP"))).thenReturn(new ProjectMaterialDO());

        assertServiceException(() -> projectMaterialService.createMaterial(createReqVO), MATERIAL_CODE_DUPLICATE);
    }

    @Test
    void testUpdateMaterial_success() {
        ProjectMaterialDO dbMaterial = randomPojo(ProjectMaterialDO.class, o -> {
            o.setId(10L);
            o.setMaterialCode("MAT-OLD");
        });
        ProjectMaterialSaveReqVO updateReqVO = randomPojo(ProjectMaterialSaveReqVO.class, o -> {
            o.setId(dbMaterial.getId());
            o.setMaterialCode("MAT-NEW");
            o.setSafeStock(new BigDecimal("12.0000"));
            o.setCurrentStock(null);
            o.setAvailableStock(null);
        });
        when(projectMaterialMapper.selectByIdForUpdate(eq(dbMaterial.getId()))).thenReturn(dbMaterial);
        when(projectMaterialMapper.updateById(any(ProjectMaterialDO.class))).thenReturn(1);

        projectMaterialService.updateMaterial(updateReqVO);

        verify(projectMaterialMapper).updateById(any(ProjectMaterialDO.class));
        verify(projectCustomIndexService).refreshIndex(eq("project_material"), eq(10L),
                eq(updateReqVO.getCustomData()));
    }

    @Test
    void testUpdateMaterial_notExists() {
        ProjectMaterialSaveReqVO updateReqVO = randomPojo(ProjectMaterialSaveReqVO.class, o -> o.setId(randomLongId()));

        assertServiceException(() -> projectMaterialService.updateMaterial(updateReqVO), MATERIAL_NOT_EXISTS);
    }

    @Test
    void testUpdateMaterial_materialCodeDuplicate() {
        ProjectMaterialDO dbMaterial = randomPojo(ProjectMaterialDO.class, o -> {
            o.setId(10L);
            o.setMaterialCode("MAT-OLD");
        });
        ProjectMaterialDO duplicateMaterial = randomPojo(ProjectMaterialDO.class, o -> {
            o.setId(20L);
            o.setMaterialCode("MAT-DUP");
        });
        ProjectMaterialSaveReqVO updateReqVO = randomPojo(ProjectMaterialSaveReqVO.class, o -> {
            o.setId(dbMaterial.getId());
            o.setMaterialCode("MAT-DUP");
            o.setSafeStock(BigDecimal.ZERO);
            o.setCurrentStock(null);
            o.setAvailableStock(null);
        });
        when(projectMaterialMapper.selectByIdForUpdate(eq(dbMaterial.getId()))).thenReturn(dbMaterial);
        when(projectMaterialMapper.selectByMaterialCode(eq("MAT-DUP"))).thenReturn(duplicateMaterial);

        assertServiceException(() -> projectMaterialService.updateMaterial(updateReqVO), MATERIAL_CODE_DUPLICATE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "8"})
    void setSafeStockLocksMaterialAndUpdatesOnlyThresholdEvenWithBlankUnit(String value) {
        Long id = 10L;
        ProjectMaterialDO before = ProjectMaterialDO.builder().id(id).materialName("钢板").unit("")
                .status(0).safeStock(new BigDecimal("5")).maxStock(new BigDecimal("4"))
                .currentStock(new BigDecimal("12")).availableStock(new BigDecimal("10"))
                .customData(Collections.singletonMap("colour", "银色")).build();
        when(projectMaterialMapper.selectByIdForUpdate(id)).thenReturn(before);
        when(projectMaterialMapper.updateById(any(ProjectMaterialDO.class))).thenReturn(1);

        BigDecimal safeStock = new BigDecimal(value);
        projectMaterialService.updateSafeStock(id, safeStock);

        ArgumentCaptor<ProjectMaterialDO> update = ArgumentCaptor.forClass(ProjectMaterialDO.class);
        InOrder order = inOrder(projectMaterialMapper);
        order.verify(projectMaterialMapper).selectByIdForUpdate(id);
        order.verify(projectMaterialMapper).updateById(update.capture());
        assertPojoEquals(ProjectMaterialDO.builder().id(id).safeStock(safeStock).build(), update.getValue());
        verifyNoInteractions(projectCustomIndexService, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "1.25", "100000000000000"})
    void everyMaterialWriteRejectsInvalidNewSafeStock(String value) {
        Long id = 10L;
        ProjectMaterialSaveReqVO request = new ProjectMaterialSaveReqVO();
        request.setMaterialCode("MAT-001");
        request.setSafeStock(new BigDecimal(value));
        when(projectMaterialMapper.selectByIdForUpdate(id))
                .thenReturn(ProjectMaterialDO.builder().id(id).safeStock(new BigDecimal("2.3456")).build());

        ServiceException createError = assertThrows(ServiceException.class,
                () -> projectMaterialService.createMaterial(request));
        request.setId(id);
        ServiceException updateError = assertThrows(ServiceException.class,
                () -> projectMaterialService.updateMaterial(request));
        ServiceException thresholdError = assertThrows(ServiceException.class,
                () -> projectMaterialService.updateSafeStock(id, request.getSafeStock()));

        for (ServiceException error : new ServiceException[]{createError, updateError, thresholdError}) {
            assertEquals(400, error.getCode());
            assertTrue(error.getMessage().contains("非负整数"));
        }
        verify(projectMaterialMapper, never()).insert(any(ProjectMaterialDO.class));
        verify(projectMaterialMapper, never()).updateById(any(ProjectMaterialDO.class));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"2.34560"})
    void editingOtherFieldsLeavesHistoricalFractionalSafeStockAlone(String unchanged) {
        Long id = 10L;
        ProjectMaterialSaveReqVO request = new ProjectMaterialSaveReqVO();
        request.setId(id);
        request.setMaterialCode("MAT-001");
        request.setSafeStock(unchanged == null ? null : new BigDecimal(unchanged));
        request.setMaxStock(new BigDecimal("8.125"));
        when(projectMaterialMapper.selectByIdForUpdate(id))
                .thenReturn(ProjectMaterialDO.builder().id(id).safeStock(new BigDecimal("2.3456")).build());
        when(projectMaterialMapper.updateById(any(ProjectMaterialDO.class))).thenReturn(1);

        projectMaterialService.updateMaterial(request);

        ArgumentCaptor<ProjectMaterialDO> update = ArgumentCaptor.forClass(ProjectMaterialDO.class);
        verify(projectMaterialMapper).updateById(update.capture());
        assertNull(update.getValue().getSafeStock());
        assertEquals(new BigDecimal("8.125"), update.getValue().getMaxStock());
    }

    @Test
    void sameSafeStockDoesNotWriteAndMissingMaterialCannotBeUpdated() {
        when(projectMaterialMapper.selectByIdForUpdate(10L))
                .thenReturn(ProjectMaterialDO.builder().id(10L).safeStock(new BigDecimal("0.0000")).build());

        projectMaterialService.updateSafeStock(10L, BigDecimal.ZERO);
        ServiceException missing = assertThrows(ServiceException.class,
                () -> projectMaterialService.updateSafeStock(11L, new BigDecimal("2")));
        assertEquals(MATERIAL_NOT_EXISTS.getCode(), missing.getCode());
        assertTrue(missing.getMessage().contains("安全库存设置失败"));
        verify(projectMaterialMapper, never()).updateById(any(ProjectMaterialDO.class));
    }

    @Test
    void testDeleteMaterial_success() {
        Long id = 100L;
        Long operatorUserId = 30L;
        String normalizedReason = supplementaryText(500);
        ProjectMaterialDO dbMaterial = ProjectMaterialDO.builder()
                .id(id)
                .materialCode("MAT-001")
                .materialName("不锈钢板")
                .specModel("304-2mm")
                .unit("张")
                .safeStock(new BigDecimal("10.00"))
                .maxStock(new BigDecimal("100.00"))
                .currentStock(new BigDecimal("40.00"))
                .availableStock(new BigDecimal("35.00"))
                .referencePrice(new BigDecimal("88.50"))
                .warningLevel("LOW")
                .status(1)
                .customData(Collections.singletonMap("grade", "A"))
                .build();
        when(projectMaterialMapper.selectByIdForUpdate(eq(id))).thenReturn(dbMaterial);
        when(projectMaterialMapper.deleteById(eq(id))).thenReturn(1);

        projectMaterialService.deleteMaterial(id, operatorUserId, "  " + normalizedReason + "  ");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectMaterialMapper, projectCustomIndexService, projectOperationLogService);
        order.verify(projectMaterialMapper).selectByIdForUpdate(eq(id));
        order.verify(projectMaterialMapper).deleteById(eq(id));
        order.verify(projectCustomIndexService).deleteIndex(eq("project_material"), eq(id));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_material", log.getObjectCode());
        assertEquals(id, log.getBizId());
        assertNull(log.getProjectId());
        assertEquals("material_delete", log.getActionType());
        assertEquals("删除物料档案", log.getActionName());
        assertEquals(normalizedReason, log.getReason());
        assertEquals(operatorUserId, log.getOperatorUserId());
        assertSnapshotContains(materialSnapshot(dbMaterial), log.getBeforeSnapshot());
        assertEquals(Collections.singletonMap("deleted", true), log.getAfterSnapshot());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteMaterial_nonSingleAffectedRowsFailsWithoutSuccessLog(int actualRows) {
        Long id = 100L;
        ProjectMaterialDO dbMaterial = ProjectMaterialDO.builder().id(id).materialCode("MAT-001").build();
        when(projectMaterialMapper.selectByIdForUpdate(eq(id))).thenReturn(dbMaterial);
        when(projectMaterialMapper.deleteById(eq(id))).thenReturn(actualRows);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectMaterialService.deleteMaterial(id, 30L, "obsolete"));

        assertEquals("Persistence write failed: operation=delete material, actualRows=" + actualRows
                + ", expectedRows=1", failure.getMessage());
        verify(projectMaterialMapper).deleteById(eq(id));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDeleteMaterial_notExists() {
        Long id = randomLongId();

        assertServiceException(() -> projectMaterialService.deleteMaterial(id, 30L, "obsolete"), MATERIAL_NOT_EXISTS);
        verify(projectMaterialMapper).selectByIdForUpdate(eq(id));
        verify(projectMaterialMapper, never()).selectById(eq(id));
    }

    @Test
    void testDeleteMaterial_blankReasonFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectMaterialService.deleteMaterial(100L, 30L, " \u3000\t "));

        assertEquals("reason must not be blank", failure.getMessage());
        verifyNoInteractions(projectMaterialMapper, projectCustomIndexService, projectOperationLogService);
    }

    @Test
    void testDeleteMaterial_reasonOver500CodePointsFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectMaterialService.deleteMaterial(100L, 30L, supplementaryText(501)));

        assertEquals("reason cannot exceed 500 characters", failure.getMessage());
        verifyNoInteractions(projectMaterialMapper, projectCustomIndexService, projectOperationLogService);
    }

    @Test
    void testGetMaterialPage() {
        ProjectMaterialPageReqVO pageReqVO = new ProjectMaterialPageReqVO();
        ProjectMaterialDO material = randomPojo(ProjectMaterialDO.class);
        PageResult<ProjectMaterialDO> pageResult = new PageResult<>(Collections.singletonList(material), 1L);
        when(projectMaterialMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectMaterialDO> result = projectMaterialService.getMaterialPage(pageReqVO);

        assertPojoEquals(pageResult, result);
    }

    private static Map<String, Object> materialSnapshot(ProjectMaterialDO material) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", material.getId());
        snapshot.put("materialCode", material.getMaterialCode());
        snapshot.put("materialName", material.getMaterialName());
        snapshot.put("specModel", material.getSpecModel());
        snapshot.put("unit", material.getUnit());
        snapshot.put("safeStock", material.getSafeStock());
        snapshot.put("maxStock", material.getMaxStock());
        snapshot.put("currentStock", material.getCurrentStock());
        snapshot.put("availableStock", material.getAvailableStock());
        snapshot.put("referencePrice", material.getReferencePrice());
        snapshot.put("warningLevel", material.getWarningLevel());
        snapshot.put("status", material.getStatus());
        snapshot.put("customData", material.getCustomData());
        return snapshot;
    }

    private static void assertSnapshotContains(Map<String, Object> expected, Map<String, Object> actual) {
        assertTrue(actual.keySet().containsAll(expected.keySet()));
        expected.forEach((key, value) -> assertEquals(value, actual.get(key), key));
    }

    private static String supplementaryText(int codePointCount) {
        return String.join("", Collections.nCopies(codePointCount, "\uD83D\uDD27"));
    }

}
