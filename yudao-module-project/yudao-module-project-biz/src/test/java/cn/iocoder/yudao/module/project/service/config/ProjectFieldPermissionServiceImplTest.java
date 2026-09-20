package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldPermissionPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldPermissionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldPermissionDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldPermissionMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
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
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_PERMISSION_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_PERMISSION_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_PERMISSION_TARGET_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectFieldPermissionServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectFieldPermissionServiceImpl projectFieldPermissionService;

    @Mock
    private ProjectFieldPermissionMapper projectFieldPermissionMapper;
    @Mock
    private ProjectFieldDefMapper projectFieldDefMapper;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @Test
    void testCreateFieldPermission_roleScopeSuccess() {
        ProjectFieldPermissionSaveReqVO reqVO = saveReqVO().setRoleId(200L);
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode(eq("cost_apply"), eq("amount")))
                .thenReturn(ProjectFieldDefDO.builder().id(20L).build());
        doAnswer(invocation -> {
            ProjectFieldPermissionDO permission = invocation.getArgument(0);
            permission.setId(100L);
            return 1;
        }).when(projectFieldPermissionMapper).insert(any(ProjectFieldPermissionDO.class));

        Long id = projectFieldPermissionService.createFieldPermission(reqVO);

        assertEquals(100L, id);
        ArgumentCaptor<ProjectFieldPermissionDO> captor = ArgumentCaptor.forClass(ProjectFieldPermissionDO.class);
        verify(projectFieldPermissionMapper).insert(captor.capture());
        ProjectFieldPermissionDO inserted = captor.getValue();
        assertEquals("cost_apply", inserted.getObjectCode());
        assertEquals("amount", inserted.getFieldCode());
        assertEquals("approve", inserted.getScene());
        assertEquals(200L, inserted.getRoleId());
        assertEquals(null, inserted.getUserId());
        assertFalse(inserted.getVisible());
        assertFalse(inserted.getEditable());
    }

    @Test
    void testCreateFieldPermission_userScopeSuccess() {
        ProjectFieldPermissionSaveReqVO reqVO = saveReqVO().setUserId(99L).setVisible(true).setEditable(false);
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode(eq("cost_apply"), eq("amount")))
                .thenReturn(ProjectFieldDefDO.builder().id(20L).build());
        doAnswer(invocation -> {
            ProjectFieldPermissionDO permission = invocation.getArgument(0);
            permission.setId(101L);
            return 1;
        }).when(projectFieldPermissionMapper).insert(any(ProjectFieldPermissionDO.class));

        Long id = projectFieldPermissionService.createFieldPermission(reqVO);

        assertEquals(101L, id);
        ArgumentCaptor<ProjectFieldPermissionDO> captor = ArgumentCaptor.forClass(ProjectFieldPermissionDO.class);
        verify(projectFieldPermissionMapper).insert(captor.capture());
        assertEquals(99L, captor.getValue().getUserId());
        assertEquals(null, captor.getValue().getRoleId());
        assertTrue(captor.getValue().getVisible());
        assertFalse(captor.getValue().getEditable());
    }

    @Test
    void testCreateFieldPermission_targetInvalidWhenBlank() {
        ProjectFieldPermissionSaveReqVO reqVO = saveReqVO();

        assertServiceException(() -> projectFieldPermissionService.createFieldPermission(reqVO),
                FIELD_PERMISSION_TARGET_INVALID);
        verify(projectFieldPermissionMapper, never()).insert(any(ProjectFieldPermissionDO.class));
    }

    @Test
    void testCreateFieldPermission_targetInvalidWhenBothRoleAndUser() {
        ProjectFieldPermissionSaveReqVO reqVO = saveReqVO().setRoleId(200L).setUserId(99L);

        assertServiceException(() -> projectFieldPermissionService.createFieldPermission(reqVO),
                FIELD_PERMISSION_TARGET_INVALID);
        verify(projectFieldPermissionMapper, never()).insert(any(ProjectFieldPermissionDO.class));
    }

    @Test
    void testCreateFieldPermission_fieldNotExists() {
        ProjectFieldPermissionSaveReqVO reqVO = saveReqVO().setRoleId(200L);

        assertServiceException(() -> projectFieldPermissionService.createFieldPermission(reqVO),
                FIELD_DEF_NOT_EXISTS);
        verify(projectFieldPermissionMapper, never()).insert(any(ProjectFieldPermissionDO.class));
    }

    @Test
    void testCreateFieldPermission_duplicate() {
        ProjectFieldPermissionSaveReqVO reqVO = saveReqVO().setRoleId(200L);
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode(eq("cost_apply"), eq("amount")))
                .thenReturn(ProjectFieldDefDO.builder().id(20L).build());
        when(projectFieldPermissionMapper.selectByScope(eq("cost_apply"), eq("amount"), eq("approve"),
                eq(200L), isNull())).thenReturn(ProjectFieldPermissionDO.builder().id(99L).build());

        assertServiceException(() -> projectFieldPermissionService.createFieldPermission(reqVO),
                FIELD_PERMISSION_DUPLICATE);
        verify(projectFieldPermissionMapper, never()).insert(any(ProjectFieldPermissionDO.class));
    }

    @Test
    void testUpdateFieldPermission_success() {
        ProjectFieldPermissionSaveReqVO reqVO = saveReqVO().setId(100L).setRoleId(200L)
                .setVisible(true).setEditable(false);
        when(projectFieldPermissionMapper.selectById(eq(100L)))
                .thenReturn(ProjectFieldPermissionDO.builder().id(100L).build());
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode(eq("cost_apply"), eq("amount")))
                .thenReturn(ProjectFieldDefDO.builder().id(20L).build());
        when(projectFieldPermissionMapper.updateById(any(ProjectFieldPermissionDO.class))).thenReturn(1);

        projectFieldPermissionService.updateFieldPermission(reqVO);

        ArgumentCaptor<ProjectFieldPermissionDO> captor = ArgumentCaptor.forClass(ProjectFieldPermissionDO.class);
        verify(projectFieldPermissionMapper).updateById(captor.capture());
        assertEquals(100L, captor.getValue().getId());
        assertEquals(200L, captor.getValue().getRoleId());
        assertEquals(null, captor.getValue().getUserId());
        assertTrue(captor.getValue().getVisible());
        assertFalse(captor.getValue().getEditable());
    }

    @Test
    void testUpdateFieldPermission_notExists() {
        ProjectFieldPermissionSaveReqVO reqVO = saveReqVO().setId(100L).setRoleId(200L);

        assertServiceException(() -> projectFieldPermissionService.updateFieldPermission(reqVO),
                FIELD_PERMISSION_NOT_EXISTS);
        verify(projectFieldPermissionMapper, never()).updateById(any(ProjectFieldPermissionDO.class));
    }

    @Test
    void testUpdateFieldPermission_duplicateOtherId() {
        ProjectFieldPermissionSaveReqVO reqVO = saveReqVO().setId(100L).setUserId(99L);
        when(projectFieldPermissionMapper.selectById(eq(100L)))
                .thenReturn(ProjectFieldPermissionDO.builder().id(100L).build());
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode(eq("cost_apply"), eq("amount")))
                .thenReturn(ProjectFieldDefDO.builder().id(20L).build());
        when(projectFieldPermissionMapper.selectByScope(eq("cost_apply"), eq("amount"), eq("approve"),
                isNull(), eq(99L))).thenReturn(ProjectFieldPermissionDO.builder().id(101L).build());

        assertServiceException(() -> projectFieldPermissionService.updateFieldPermission(reqVO),
                FIELD_PERMISSION_DUPLICATE);
        verify(projectFieldPermissionMapper, never()).updateById(any(ProjectFieldPermissionDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateFieldPermission_nonSingleAffectedRowsFails(int actualRows) {
        ProjectFieldPermissionSaveReqVO reqVO = saveReqVO().setId(100L).setRoleId(200L);
        when(projectFieldPermissionMapper.selectById(eq(100L)))
                .thenReturn(ProjectFieldPermissionDO.builder().id(100L).build());
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode(eq("cost_apply"), eq("amount")))
                .thenReturn(ProjectFieldDefDO.builder().id(20L).build());
        when(projectFieldPermissionMapper.updateById(any(ProjectFieldPermissionDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectFieldPermissionService.updateFieldPermission(reqVO),
                "updateFieldPermission", actualRows);
    }

    @Test
    void testDeleteFieldPermission_successLogsCompleteSnapshotAfterPersistence() {
        ProjectFieldPermissionDO permission = ProjectFieldPermissionDO.builder()
                .id(100L)
                .objectCode("cost_apply")
                .fieldCode("amount")
                .roleId(200L)
                .userId(null)
                .scene("approve")
                .visible(false)
                .editable(true)
                .build();
        Map<String, Object> expectedSnapshot = fieldPermissionSnapshot(permission);
        when(projectFieldPermissionMapper.selectByIdForUpdate(eq(100L))).thenReturn(permission);
        doAnswer(invocation -> {
            permission.setEditable(false);
            return 1;
        }).when(projectFieldPermissionMapper).deleteById(eq(100L));
        String reason = supplementaryText(500);

        projectFieldPermissionService.deleteFieldPermission(100L, 30L, "\u00a0" + reason + "\u2003");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectFieldPermissionMapper, projectOperationLogService);
        order.verify(projectFieldPermissionMapper).selectByIdForUpdate(eq(100L));
        order.verify(projectFieldPermissionMapper).deleteById(eq(100L));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_field_permission", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertEquals("field_permission_delete", log.getActionType());
        assertEquals("删除字段权限", log.getActionName());
        assertEquals(reason, log.getReason());
        assertEquals(30L, log.getOperatorUserId());
        assertSnapshotContains(expectedSnapshot, log.getBeforeSnapshot());
        assertEquals(Collections.singletonMap("deleted", true), log.getAfterSnapshot());
    }

    @Test
    void testDeleteFieldPermission_notExists() {
        assertServiceException(() -> projectFieldPermissionService.deleteFieldPermission(100L, 30L, "cleanup"),
                FIELD_PERMISSION_NOT_EXISTS);
        verify(projectFieldPermissionMapper, never()).deleteById(any(Long.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteFieldPermission_nonSingleAffectedRowsFailsWithoutSuccessLog(int actualRows) {
        when(projectFieldPermissionMapper.selectByIdForUpdate(eq(100L)))
                .thenReturn(ProjectFieldPermissionDO.builder().id(100L).objectCode("cost_apply").build());
        when(projectFieldPermissionMapper.deleteById(eq(100L))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectFieldPermissionService.deleteFieldPermission(100L, 30L, "cleanup"),
                "deleteFieldPermission", actualRows);

        verify(projectFieldPermissionMapper).deleteById(eq(100L));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " \t ", "\u00a0\u2003"})
    void testDeleteFieldPermission_blankReasonFailsBeforeLookup(String reason) {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectFieldPermissionService.deleteFieldPermission(100L, 30L, reason));

        assertEquals("reason cannot be blank", failure.getMessage());
        verifyNoInteractions(projectFieldPermissionMapper, projectFieldDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteFieldPermission_reasonOver500CodePointsFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectFieldPermissionService.deleteFieldPermission(100L, 30L, supplementaryText(501)));

        assertEquals("reason cannot exceed 500 code points", failure.getMessage());
        verifyNoInteractions(projectFieldPermissionMapper, projectFieldDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteFieldPermission_missingOperatorFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectFieldPermissionService.deleteFieldPermission(100L, null, "cleanup"));

        assertEquals("operatorUserId cannot be null", failure.getMessage());
        verifyNoInteractions(projectFieldPermissionMapper, projectFieldDefMapper, projectOperationLogService);
    }

    @Test
    void testGetFieldPermission_notExists() {
        assertServiceException(() -> projectFieldPermissionService.getFieldPermission(100L),
                FIELD_PERMISSION_NOT_EXISTS);
    }

    @Test
    void testGetFieldPermissionPage_delegatesMapper() {
        ProjectFieldPermissionPageReqVO reqVO = new ProjectFieldPermissionPageReqVO()
                .setObjectCode("cost_apply")
                .setScene("approve")
                .setRoleId(200L);
        PageResult<ProjectFieldPermissionDO> pageResult = new PageResult<>(
                Collections.singletonList(ProjectFieldPermissionDO.builder().id(100L).build()), 1L);
        when(projectFieldPermissionMapper.selectPage(eq(reqVO))).thenReturn(pageResult);

        PageResult<ProjectFieldPermissionDO> result = projectFieldPermissionService.getFieldPermissionPage(reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(100L, result.getList().get(0).getId());
        verify(projectFieldPermissionMapper).selectPage(eq(reqVO));
    }

    private ProjectFieldPermissionSaveReqVO saveReqVO() {
        return new ProjectFieldPermissionSaveReqVO()
                .setObjectCode("cost_apply")
                .setFieldCode("amount")
                .setScene("approve")
                .setVisible(false)
                .setEditable(false);
    }

    private static Map<String, Object> fieldPermissionSnapshot(ProjectFieldPermissionDO permission) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", permission.getId());
        snapshot.put("objectCode", permission.getObjectCode());
        snapshot.put("fieldCode", permission.getFieldCode());
        snapshot.put("roleId", permission.getRoleId());
        snapshot.put("userId", permission.getUserId());
        snapshot.put("scene", permission.getScene());
        snapshot.put("visible", permission.getVisible());
        snapshot.put("editable", permission.getEditable());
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
