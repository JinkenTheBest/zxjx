package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_DEF_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OBJECT_DEF_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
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

class ProjectFormDefServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectFormDefServiceImpl projectFormDefService;

    @Mock
    private ProjectFormDefMapper projectFormDefMapper;
    @Mock
    private ProjectObjectDefMapper projectObjectDefMapper;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @Test
    void testCreateFormDef_successWithDefaults() {
        ProjectFormDefSaveReqVO reqVO = saveReqVO()
                .setVersion(null)
                .setActiveFlag(null);
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(10L).build());
        doAnswer(invocation -> {
            ProjectFormDefDO formDef = invocation.getArgument(0);
            formDef.setId(100L);
            return 1;
        }).when(projectFormDefMapper).insert(any(ProjectFormDefDO.class));

        Long id = projectFormDefService.createFormDef(reqVO);

        assertEquals(100L, id);
        ArgumentCaptor<ProjectFormDefDO> captor = ArgumentCaptor.forClass(ProjectFormDefDO.class);
        verify(projectFormDefMapper).insert(captor.capture());
        ProjectFormDefDO inserted = captor.getValue();
        assertEquals("cost_apply", inserted.getObjectCode());
        assertEquals("cost_apply_create", inserted.getFormCode());
        assertEquals("Cost Apply Create", inserted.getFormName());
        assertEquals("create", inserted.getScene());
        assertEquals(1, inserted.getVersion());
        assertTrue(inserted.getActiveFlag());
    }

    @Test
    void testCreateFormDef_objectNotExists() {
        assertServiceException(() -> projectFormDefService.createFormDef(saveReqVO()), OBJECT_DEF_NOT_EXISTS);
        verify(projectFormDefMapper, never()).insert(any(ProjectFormDefDO.class));
    }

    @Test
    void testCreateFormDef_duplicateCode() {
        ProjectFormDefSaveReqVO reqVO = saveReqVO();
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(10L).build());
        when(projectFormDefMapper.selectByFormCode(eq("cost_apply_create")))
                .thenReturn(ProjectFormDefDO.builder().id(99L).build());

        assertServiceException(() -> projectFormDefService.createFormDef(reqVO), FORM_DEF_CODE_DUPLICATE);
        verify(projectFormDefMapper, never()).insert(any(ProjectFormDefDO.class));
    }

    @Test
    void testUpdateFormDef_success() {
        ProjectFormDefSaveReqVO reqVO = saveReqVO().setId(100L)
                .setFormName("Cost Apply Approval")
                .setScene("approve")
                .setVersion(2)
                .setActiveFlag(false);
        when(projectFormDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectFormDefDO.builder().id(100L).build());
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(10L).build());
        when(projectFormDefMapper.updateById(any(ProjectFormDefDO.class))).thenReturn(1);

        projectFormDefService.updateFormDef(reqVO);

        ArgumentCaptor<ProjectFormDefDO> captor = ArgumentCaptor.forClass(ProjectFormDefDO.class);
        verify(projectFormDefMapper).updateById(captor.capture());
        assertEquals(100L, captor.getValue().getId());
        assertEquals("Cost Apply Approval", captor.getValue().getFormName());
        assertEquals("approve", captor.getValue().getScene());
        assertEquals(2, captor.getValue().getVersion());
        assertEquals(Boolean.FALSE, captor.getValue().getActiveFlag());
    }

    @Test
    void testUpdateFormDef_notExists() {
        ProjectFormDefSaveReqVO reqVO = saveReqVO().setId(100L);

        assertServiceException(() -> projectFormDefService.updateFormDef(reqVO), FORM_DEF_NOT_EXISTS);
        verify(projectFormDefMapper, never()).updateById(any(ProjectFormDefDO.class));
    }

    @Test
    void testUpdateFormDef_duplicateOtherId() {
        ProjectFormDefSaveReqVO reqVO = saveReqVO().setId(100L);
        when(projectFormDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectFormDefDO.builder().id(100L).build());
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(10L).build());
        when(projectFormDefMapper.selectByFormCode(eq("cost_apply_create")))
                .thenReturn(ProjectFormDefDO.builder().id(101L).build());

        assertServiceException(() -> projectFormDefService.updateFormDef(reqVO), FORM_DEF_CODE_DUPLICATE);
        verify(projectFormDefMapper, never()).updateById(any(ProjectFormDefDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateFormDef_nonSingleAffectedRowsFails(int actualRows) {
        ProjectFormDefSaveReqVO reqVO = saveReqVO().setId(100L);
        when(projectFormDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectFormDefDO.builder().id(100L).build());
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(10L).build());
        when(projectFormDefMapper.updateById(any(ProjectFormDefDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectFormDefService.updateFormDef(reqVO),
                "updateFormDef", actualRows);
    }

    @Test
    void testDeleteFormDef_logsCompleteSnapshotAfterDelete() {
        List<String> sections = new ArrayList<>(Collections.singletonList("base"));
        Map<String, Object> nestedLayout = new LinkedHashMap<>();
        nestedLayout.put("sections", sections);
        Map<String, Object> layoutConfig = new LinkedHashMap<>();
        layoutConfig.put("layout", nestedLayout);
        ProjectFormDefDO formDef = ProjectFormDefDO.builder()
                .id(100L)
                .objectCode("cost_apply")
                .formCode("cost_apply_create")
                .formName("Cost Apply Create")
                .scene("create")
                .version(2)
                .activeFlag(false)
                .layoutConfig(layoutConfig)
                .build();
        when(projectFormDefMapper.selectByIdForUpdate(eq(100L)))
                .thenReturn(formDef);
        doAnswer(invocation -> {
            sections.set(0, "mutated after snapshot");
            return 1;
        }).when(projectFormDefMapper).deleteById(eq(100L));
        String reason = supplementaryText(500);

        projectFormDefService.deleteFormDef(100L, 30L, "\u00a0" + reason + "\u2003");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder inOrder = inOrder(projectFormDefMapper, projectOperationLogService);
        inOrder.verify(projectFormDefMapper).selectByIdForUpdate(eq(100L));
        inOrder.verify(projectFormDefMapper).deleteById(eq(100L));
        inOrder.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_form_def", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertEquals("form_def_delete", log.getActionType());
        assertEquals("删除表单定义", log.getActionName());
        assertEquals(reason, log.getReason());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals(100L, log.getBeforeSnapshot().get("id"));
        assertEquals("cost_apply", log.getBeforeSnapshot().get("objectCode"));
        assertEquals("cost_apply_create", log.getBeforeSnapshot().get("formCode"));
        assertEquals("Cost Apply Create", log.getBeforeSnapshot().get("formName"));
        assertEquals("create", log.getBeforeSnapshot().get("scene"));
        assertEquals(2, log.getBeforeSnapshot().get("version"));
        assertEquals(Boolean.FALSE, log.getBeforeSnapshot().get("activeFlag"));
        Map<?, ?> snapshotLayout = (Map<?, ?>) log.getBeforeSnapshot().get("layoutConfig");
        Map<?, ?> snapshotNestedLayout = (Map<?, ?>) snapshotLayout.get("layout");
        assertEquals(Collections.singletonList("base"), snapshotNestedLayout.get("sections"));
        assertEquals(Collections.singletonMap("deleted", true), log.getAfterSnapshot());
    }

    @Test
    void testDeleteFormDef_notExists() {
        assertServiceException(() -> projectFormDefService.deleteFormDef(100L, 30L, "cleanup"),
                FORM_DEF_NOT_EXISTS);
        verify(projectFormDefMapper, never()).deleteById(any(Long.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteFormDef_nonSingleAffectedRowsFailsWithoutSuccessLog(int actualRows) {
        when(projectFormDefMapper.selectByIdForUpdate(eq(100L)))
                .thenReturn(ProjectFormDefDO.builder().id(100L).build());
        when(projectFormDefMapper.deleteById(eq(100L))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectFormDefService.deleteFormDef(100L, 30L, "cleanup"),
                "deleteFormDef", actualRows);

        verify(projectFormDefMapper).deleteById(eq(100L));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " \t ", "\u00a0\u2003"})
    void testDeleteFormDef_blankReasonFailsBeforeLookup(String reason) {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectFormDefService.deleteFormDef(100L, 30L, reason));

        assertEquals("reason cannot be blank", failure.getMessage());
        verifyNoInteractions(projectFormDefMapper, projectObjectDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteFormDef_reasonOver500CodePointsFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectFormDefService.deleteFormDef(100L, 30L, supplementaryText(501)));

        assertEquals("reason cannot exceed 500 code points", failure.getMessage());
        verifyNoInteractions(projectFormDefMapper, projectObjectDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteFormDef_missingOperatorFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectFormDefService.deleteFormDef(100L, null, "cleanup"));

        assertEquals("operatorUserId cannot be null", failure.getMessage());
        verifyNoInteractions(projectFormDefMapper, projectObjectDefMapper, projectOperationLogService);
    }

    @Test
    void testGetFormDef_notExists() {
        assertServiceException(() -> projectFormDefService.getFormDef(100L), FORM_DEF_NOT_EXISTS);
    }

    @Test
    void testGetFormDefPage_delegatesMapper() {
        ProjectFormDefPageReqVO reqVO = new ProjectFormDefPageReqVO()
                .setObjectCode("cost_apply")
                .setFormCode("cost_apply_create")
                .setScene("create")
                .setActiveFlag(true);
        PageResult<ProjectFormDefDO> pageResult = new PageResult<>(
                Collections.singletonList(ProjectFormDefDO.builder().id(100L).build()), 1L);
        when(projectFormDefMapper.selectPage(eq(reqVO))).thenReturn(pageResult);

        PageResult<ProjectFormDefDO> result = projectFormDefService.getFormDefPage(reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(100L, result.getList().get(0).getId());
        verify(projectFormDefMapper).selectPage(eq(reqVO));
    }

    private ProjectFormDefSaveReqVO saveReqVO() {
        return new ProjectFormDefSaveReqVO()
                .setObjectCode("cost_apply")
                .setFormCode("cost_apply_create")
                .setFormName("Cost Apply Create")
                .setScene("create")
                .setVersion(1)
                .setActiveFlag(true)
                .setLayoutConfig(Collections.singletonMap("columns", 2));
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
