package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectObjectDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectObjectDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentProcessGate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OBJECT_DEF_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OBJECT_DEF_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

class ProjectObjectDefServiceImplTest extends BaseMockitoUnitTest {

    @org.mockito.Mock
    private cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseProcessGate purchaseProcessGate;

    @InjectMocks
    private ProjectObjectDefServiceImpl projectObjectDefService;

    @Mock
    private ProjectObjectDefMapper projectObjectDefMapper;
    @Mock
    private ProjectOperationLogService projectOperationLogService;
    @Mock
    private ProjectStockCostAdjustmentProcessGate stockCostProcessGate;

    @Test
    void testCreateObjectDef_successWithDefaults() {
        ProjectObjectDefSaveReqVO reqVO = saveReqVO()
                .setEnableProcess(null)
                .setStatus(null);
        doAnswer(invocation -> {
            ProjectObjectDefDO objectDef = invocation.getArgument(0);
            objectDef.setId(100L);
            return 1;
        }).when(projectObjectDefMapper).insert(any(ProjectObjectDefDO.class));

        Long id = projectObjectDefService.createObjectDef(reqVO);

        assertEquals(100L, id);
        ArgumentCaptor<ProjectObjectDefDO> captor = ArgumentCaptor.forClass(ProjectObjectDefDO.class);
        verify(projectObjectDefMapper).insert(captor.capture());
        ProjectObjectDefDO inserted = captor.getValue();
        assertEquals("cost_apply", inserted.getObjectCode());
        assertEquals("Cost Apply", inserted.getObjectName());
        assertEquals("project_cost_apply", inserted.getTableName());
        assertEquals(1, inserted.getObjectType());
        assertFalse(inserted.getEnableProcess());
        assertEquals(0, inserted.getStatus());
    }

    @Test
    void testCreateObjectDef_duplicateCode() {
        ProjectObjectDefSaveReqVO reqVO = saveReqVO();
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(99L).build());

        assertServiceException(() -> projectObjectDefService.createObjectDef(reqVO), OBJECT_DEF_CODE_DUPLICATE);
        verify(projectObjectDefMapper, never()).insert(any(ProjectObjectDefDO.class));
    }

    @Test
    void testUpdateObjectDef_success() {
        ProjectObjectDefSaveReqVO reqVO = saveReqVO().setId(100L)
                .setObjectName("Cost Application")
                .setEnableProcess(true)
                .setDefaultProcessKey("project_cost_apply")
                .setStatus(1);
        when(projectObjectDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectObjectDefDO.builder().id(100L).build());
        when(projectObjectDefMapper.updateById(any(ProjectObjectDefDO.class))).thenReturn(1);

        projectObjectDefService.updateObjectDef(reqVO);

        ArgumentCaptor<ProjectObjectDefDO> captor = ArgumentCaptor.forClass(ProjectObjectDefDO.class);
        verify(projectObjectDefMapper).updateById(captor.capture());
        assertEquals(100L, captor.getValue().getId());
        assertEquals("Cost Application", captor.getValue().getObjectName());
        assertEquals(Boolean.TRUE, captor.getValue().getEnableProcess());
        assertEquals("project_cost_apply", captor.getValue().getDefaultProcessKey());
        assertEquals(1, captor.getValue().getStatus());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void invalidStockCostProcessCannotBeSaved(boolean update) {
        ProjectObjectDefSaveReqVO reqVO = saveReqVO()
                .setObjectCode(ProjectStockCostAdjustmentProcessGate.OBJECT)
                .setDefaultProcessKey("gj").setEnableProcess(true);
        if (update) {
            reqVO.setId(100L);
            when(projectObjectDefMapper.selectById(100L)).thenReturn(ProjectObjectDefDO.builder().id(100L).build());
        }
        String reason = "库存成本调整流程失败：已发布的审批流程缺少“入账结果”节点，请联系管理员修正流程配置";
        when(stockCostProcessGate.definition("gj")).thenThrow(new ServiceException(400, reason));

        ServiceException error = assertThrows(ServiceException.class, () -> {
            if (update) {
                projectObjectDefService.updateObjectDef(reqVO);
            } else {
                projectObjectDefService.createObjectDef(reqVO);
            }
        });
        assertEquals(reason, error.getMessage());
        verify(projectObjectDefMapper, never()).insert(any(ProjectObjectDefDO.class));
        verify(projectObjectDefMapper, never()).updateById(any(ProjectObjectDefDO.class));
    }

    @Test
    void disablingStockCostProcessDoesNotRequireValidModel() {
        ProjectObjectDefSaveReqVO reqVO = saveReqVO().setId(100L)
                .setObjectCode(ProjectStockCostAdjustmentProcessGate.OBJECT).setEnableProcess(false);
        when(projectObjectDefMapper.selectById(100L)).thenReturn(ProjectObjectDefDO.builder().id(100L).build());
        when(projectObjectDefMapper.updateById(any(ProjectObjectDefDO.class))).thenReturn(1);

        projectObjectDefService.updateObjectDef(reqVO);

        verifyNoInteractions(stockCostProcessGate);
        verify(projectObjectDefMapper).updateById(any(ProjectObjectDefDO.class));
    }

    @Test
    void testUpdateObjectDef_notExists() {
        ProjectObjectDefSaveReqVO reqVO = saveReqVO().setId(100L);

        assertServiceException(() -> projectObjectDefService.updateObjectDef(reqVO), OBJECT_DEF_NOT_EXISTS);
        verify(projectObjectDefMapper, never()).updateById(any(ProjectObjectDefDO.class));
    }

    @Test
    void testUpdateObjectDef_duplicateOtherId() {
        ProjectObjectDefSaveReqVO reqVO = saveReqVO().setId(100L);
        when(projectObjectDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectObjectDefDO.builder().id(100L).build());
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(101L).build());

        assertServiceException(() -> projectObjectDefService.updateObjectDef(reqVO), OBJECT_DEF_CODE_DUPLICATE);
        verify(projectObjectDefMapper, never()).updateById(any(ProjectObjectDefDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateObjectDef_nonSingleAffectedRowsFails(int actualRows) {
        ProjectObjectDefSaveReqVO reqVO = saveReqVO().setId(100L);
        when(projectObjectDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectObjectDefDO.builder().id(100L).build());
        when(projectObjectDefMapper.updateById(any(ProjectObjectDefDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectObjectDefService.updateObjectDef(reqVO),
                "updateObjectDef", actualRows);
    }

    @Test
    void testDeleteObjectDef_successLogsCompleteSnapshotAfterPersistence() {
        ProjectObjectDefDO objectDef = ProjectObjectDefDO.builder()
                .id(100L)
                .objectCode("cost_apply")
                .objectName("Cost Apply")
                .tableName("project_cost_apply")
                .objectType(1)
                .enableProcess(true)
                .defaultProcessKey("project_cost_apply")
                .status(0)
                .remark("Cost application object")
                .build();
        Map<String, Object> expectedSnapshot = objectDefSnapshot(objectDef);
        when(projectObjectDefMapper.selectByIdForUpdate(eq(100L))).thenReturn(objectDef);
        doAnswer(invocation -> {
            objectDef.setObjectName("mutated after snapshot");
            return 1;
        }).when(projectObjectDefMapper).deleteById(eq(100L));
        String reason = supplementaryText(500);

        projectObjectDefService.deleteObjectDef(100L, 30L, "\u00a0" + reason + "\u2003");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectObjectDefMapper, projectOperationLogService);
        order.verify(projectObjectDefMapper).selectByIdForUpdate(eq(100L));
        order.verify(projectObjectDefMapper).deleteById(eq(100L));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_object_def", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertEquals("object_def_delete", log.getActionType());
        assertEquals("删除业务对象定义", log.getActionName());
        assertEquals(reason, log.getReason());
        assertEquals(30L, log.getOperatorUserId());
        assertSnapshotContains(expectedSnapshot, log.getBeforeSnapshot());
        assertEquals(Collections.singletonMap("deleted", true), log.getAfterSnapshot());
    }

    @Test
    void testDeleteObjectDef_notExists() {
        assertServiceException(() -> projectObjectDefService.deleteObjectDef(100L, 30L, "cleanup"),
                OBJECT_DEF_NOT_EXISTS);
        verify(projectObjectDefMapper, never()).deleteById(any(Long.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteObjectDef_nonSingleAffectedRowsFailsWithoutSuccessLog(int actualRows) {
        when(projectObjectDefMapper.selectByIdForUpdate(eq(100L)))
                .thenReturn(ProjectObjectDefDO.builder().id(100L).objectCode("cost_apply").build());
        when(projectObjectDefMapper.deleteById(eq(100L))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectObjectDefService.deleteObjectDef(100L, 30L, "cleanup"),
                "deleteObjectDef", actualRows);

        verify(projectObjectDefMapper).deleteById(eq(100L));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " \t ", "\u00a0\u2003"})
    void testDeleteObjectDef_blankReasonFailsBeforeLookup(String reason) {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectObjectDefService.deleteObjectDef(100L, 30L, reason));

        assertEquals("reason cannot be blank", failure.getMessage());
        verifyNoInteractions(projectObjectDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteObjectDef_reasonOver500CodePointsFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectObjectDefService.deleteObjectDef(100L, 30L, supplementaryText(501)));

        assertEquals("reason cannot exceed 500 code points", failure.getMessage());
        verifyNoInteractions(projectObjectDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteObjectDef_missingOperatorFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectObjectDefService.deleteObjectDef(100L, null, "cleanup"));

        assertEquals("operatorUserId cannot be null", failure.getMessage());
        verifyNoInteractions(projectObjectDefMapper, projectOperationLogService);
    }

    @Test
    void testGetObjectDef_notExists() {
        assertServiceException(() -> projectObjectDefService.getObjectDef(100L), OBJECT_DEF_NOT_EXISTS);
    }

    @Test
    void testGetObjectDefPage_delegatesMapper() {
        ProjectObjectDefPageReqVO reqVO = new ProjectObjectDefPageReqVO()
                .setObjectCode("cost_apply")
                .setObjectType(1)
                .setStatus(0);
        PageResult<ProjectObjectDefDO> pageResult = new PageResult<>(
                Collections.singletonList(ProjectObjectDefDO.builder().id(100L).build()), 1L);
        when(projectObjectDefMapper.selectPage(eq(reqVO))).thenReturn(pageResult);

        PageResult<ProjectObjectDefDO> result = projectObjectDefService.getObjectDefPage(reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(100L, result.getList().get(0).getId());
        verify(projectObjectDefMapper).selectPage(eq(reqVO));
    }

    private ProjectObjectDefSaveReqVO saveReqVO() {
        return new ProjectObjectDefSaveReqVO()
                .setObjectCode("cost_apply")
                .setObjectName("Cost Apply")
                .setTableName("project_cost_apply")
                .setObjectType(1)
                .setEnableProcess(false)
                .setDefaultProcessKey("project_cost_apply")
                .setStatus(0)
                .setRemark("Cost application object");
    }

    private static Map<String, Object> objectDefSnapshot(ProjectObjectDefDO objectDef) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", objectDef.getId());
        snapshot.put("objectCode", objectDef.getObjectCode());
        snapshot.put("objectName", objectDef.getObjectName());
        snapshot.put("tableName", objectDef.getTableName());
        snapshot.put("objectType", objectDef.getObjectType());
        snapshot.put("enableProcess", objectDef.getEnableProcess());
        snapshot.put("defaultProcessKey", objectDef.getDefaultProcessKey());
        snapshot.put("status", objectDef.getStatus());
        snapshot.put("remark", objectDef.getRemark());
        return snapshot;
    }

    private static void assertSnapshotContains(Map<String, Object> expected, Map<String, Object> actual) {
        assertTrue(actual.keySet().containsAll(expected.keySet()));
        expected.forEach((key, value) -> assertEquals(value, actual.get(key), key));
    }

    private static void assertPersistenceFailure(Runnable action, String operation, int actualRows) {
        IllegalStateException failure = assertThrows(IllegalStateException.class, action::run);
        assertEquals("Persistence write failed: operation=" + operation + ", actualRows=" + actualRows
                + ", expectedRows=1", failure.getMessage());
    }

    private static String supplementaryText(int codePointCount) {
        return String.join("", Collections.nCopies(codePointCount, "\uD83D\uDEE0"));
    }

}
