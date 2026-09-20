package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormGroupDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormGroupDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormGroupDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormGroupDefMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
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
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_GROUP_DEF_NOT_EXISTS;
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

class ProjectFormGroupDefServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectFormGroupDefServiceImpl projectFormGroupDefService;

    @Mock
    private ProjectFormGroupDefMapper projectFormGroupDefMapper;
    @Mock
    private ProjectFormDefMapper projectFormDefMapper;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @Test
    void testCreateFormGroupDef_successWithDefaults() {
        ProjectFormGroupDefSaveReqVO reqVO = saveReqVO()
                .setCollapsible(null)
                .setDefaultExpand(null)
                .setSortNo(null);
        when(projectFormDefMapper.selectById(eq(10L))).thenReturn(ProjectFormDefDO.builder().id(10L).build());
        doAnswer(invocation -> {
            ProjectFormGroupDefDO formGroupDef = invocation.getArgument(0);
            formGroupDef.setId(100L);
            return 1;
        }).when(projectFormGroupDefMapper).insert(any(ProjectFormGroupDefDO.class));

        Long id = projectFormGroupDefService.createFormGroupDef(reqVO);

        assertEquals(100L, id);
        ArgumentCaptor<ProjectFormGroupDefDO> captor = ArgumentCaptor.forClass(ProjectFormGroupDefDO.class);
        verify(projectFormGroupDefMapper).insert(captor.capture());
        ProjectFormGroupDefDO inserted = captor.getValue();
        assertEquals(10L, inserted.getFormId());
        assertEquals("apply", inserted.getGroupCode());
        assertEquals("Apply Info", inserted.getGroupName());
        assertEquals("ep:document", inserted.getIcon());
        assertTrue(inserted.getCollapsible());
        assertTrue(inserted.getDefaultExpand());
        assertEquals(0, inserted.getSortNo());
    }

    @Test
    void testCreateFormGroupDef_formNotExists() {
        assertServiceException(() -> projectFormGroupDefService.createFormGroupDef(saveReqVO()),
                FORM_DEF_NOT_EXISTS);
        verify(projectFormGroupDefMapper, never()).insert(any(ProjectFormGroupDefDO.class));
    }

    @Test
    void testUpdateFormGroupDef_success() {
        ProjectFormGroupDefSaveReqVO reqVO = saveReqVO().setId(100L)
                .setGroupName("Approval Info")
                .setDefaultExpand(false)
                .setSortNo(20);
        when(projectFormGroupDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectFormGroupDefDO.builder().id(100L).build());
        when(projectFormDefMapper.selectById(eq(10L))).thenReturn(ProjectFormDefDO.builder().id(10L).build());
        when(projectFormGroupDefMapper.updateById(any(ProjectFormGroupDefDO.class))).thenReturn(1);

        projectFormGroupDefService.updateFormGroupDef(reqVO);

        ArgumentCaptor<ProjectFormGroupDefDO> captor = ArgumentCaptor.forClass(ProjectFormGroupDefDO.class);
        verify(projectFormGroupDefMapper).updateById(captor.capture());
        assertEquals(100L, captor.getValue().getId());
        assertEquals("Approval Info", captor.getValue().getGroupName());
        assertEquals(Boolean.FALSE, captor.getValue().getDefaultExpand());
        assertEquals(20, captor.getValue().getSortNo());
    }

    @Test
    void testUpdateFormGroupDef_notExists() {
        ProjectFormGroupDefSaveReqVO reqVO = saveReqVO().setId(100L);

        assertServiceException(() -> projectFormGroupDefService.updateFormGroupDef(reqVO),
                FORM_GROUP_DEF_NOT_EXISTS);
        verify(projectFormGroupDefMapper, never()).updateById(any(ProjectFormGroupDefDO.class));
    }

    @Test
    void testUpdateFormGroupDef_formNotExists() {
        ProjectFormGroupDefSaveReqVO reqVO = saveReqVO().setId(100L);
        when(projectFormGroupDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectFormGroupDefDO.builder().id(100L).build());

        assertServiceException(() -> projectFormGroupDefService.updateFormGroupDef(reqVO),
                FORM_DEF_NOT_EXISTS);
        verify(projectFormGroupDefMapper, never()).updateById(any(ProjectFormGroupDefDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateFormGroupDef_nonSingleAffectedRowsFails(int actualRows) {
        ProjectFormGroupDefSaveReqVO reqVO = saveReqVO().setId(100L);
        when(projectFormGroupDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectFormGroupDefDO.builder().id(100L).build());
        when(projectFormDefMapper.selectById(eq(10L))).thenReturn(ProjectFormDefDO.builder().id(10L).build());
        when(projectFormGroupDefMapper.updateById(any(ProjectFormGroupDefDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectFormGroupDefService.updateFormGroupDef(reqVO),
                "updateFormGroupDef", actualRows);
    }

    @Test
    void testDeleteFormGroupDef_success() {
        List<String> statuses = new ArrayList<>(Collections.singletonList("draft"));
        Map<String, Object> nestedRule = new LinkedHashMap<>();
        nestedRule.put("statuses", statuses);
        Map<String, Object> visibleRule = new LinkedHashMap<>();
        visibleRule.put("condition", nestedRule);
        ProjectFormGroupDefDO formGroupDef = ProjectFormGroupDefDO.builder()
                .id(100L)
                .formId(10L)
                .groupCode("apply")
                .groupName("Apply Info")
                .icon("document")
                .collapsible(true)
                .defaultExpand(false)
                .visibleRule(visibleRule)
                .sortNo(10)
                .build();
        when(projectFormGroupDefMapper.selectByIdForUpdate(eq(100L)))
                .thenReturn(formGroupDef);
        doAnswer(invocation -> {
            statuses.set(0, "mutated after snapshot");
            return 1;
        }).when(projectFormGroupDefMapper).deleteById(eq(100L));
        String reason = supplementaryText(500);

        projectFormGroupDefService.deleteFormGroupDef(100L, 30L, "\u00a0" + reason + "\u2003");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectFormGroupDefMapper, projectOperationLogService);
        order.verify(projectFormGroupDefMapper).selectByIdForUpdate(eq(100L));
        order.verify(projectFormGroupDefMapper).deleteById(eq(100L));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_form_group_def", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertNull(log.getProjectId());
        assertEquals("form_group_def_delete", log.getActionType());
        assertEquals("删除表单分组定义", log.getActionName());
        assertEquals(reason, log.getReason());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals(100L, log.getBeforeSnapshot().get("id"));
        assertEquals(10L, log.getBeforeSnapshot().get("formId"));
        assertEquals("apply", log.getBeforeSnapshot().get("groupCode"));
        assertEquals("Apply Info", log.getBeforeSnapshot().get("groupName"));
        assertEquals("document", log.getBeforeSnapshot().get("icon"));
        assertEquals(true, log.getBeforeSnapshot().get("collapsible"));
        assertEquals(false, log.getBeforeSnapshot().get("defaultExpand"));
        Map<?, ?> snapshotRule = (Map<?, ?>) log.getBeforeSnapshot().get("visibleRule");
        Map<?, ?> snapshotCondition = (Map<?, ?>) snapshotRule.get("condition");
        assertEquals(Collections.singletonList("draft"), snapshotCondition.get("statuses"));
        assertEquals(10, log.getBeforeSnapshot().get("sortNo"));
        assertEquals(Collections.singletonMap("deleted", true), log.getAfterSnapshot());
    }

    @Test
    void testDeleteFormGroupDef_notExists() {
        assertServiceException(() -> projectFormGroupDefService.deleteFormGroupDef(100L, 30L, "cleanup"),
                FORM_GROUP_DEF_NOT_EXISTS);
        verify(projectFormGroupDefMapper, never()).deleteById(any(Long.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteFormGroupDef_nonSingleAffectedRowsFailsWithoutSuccessLog(int actualRows) {
        when(projectFormGroupDefMapper.selectByIdForUpdate(eq(100L)))
                .thenReturn(ProjectFormGroupDefDO.builder().id(100L).formId(10L).build());
        when(projectFormGroupDefMapper.deleteById(eq(100L))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectFormGroupDefService.deleteFormGroupDef(100L, 30L, "cleanup"),
                "deleteFormGroupDef", actualRows);

        verify(projectFormGroupDefMapper).deleteById(eq(100L));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " \t ", "\u00a0\u2003"})
    void testDeleteFormGroupDef_blankReasonFailsBeforeLookup(String reason) {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectFormGroupDefService.deleteFormGroupDef(100L, 30L, reason));

        assertEquals("reason cannot be blank", failure.getMessage());
        verifyNoInteractions(projectFormGroupDefMapper, projectFormDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteFormGroupDef_reasonOver500CodePointsFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectFormGroupDefService.deleteFormGroupDef(100L, 30L, supplementaryText(501)));

        assertEquals("reason cannot exceed 500 code points", failure.getMessage());
        verifyNoInteractions(projectFormGroupDefMapper, projectFormDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteFormGroupDef_missingOperatorFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectFormGroupDefService.deleteFormGroupDef(100L, null, "cleanup"));

        assertEquals("operatorUserId cannot be null", failure.getMessage());
        verifyNoInteractions(projectFormGroupDefMapper, projectFormDefMapper, projectOperationLogService);
    }

    @Test
    void testGetFormGroupDef_notExists() {
        assertServiceException(() -> projectFormGroupDefService.getFormGroupDef(100L),
                FORM_GROUP_DEF_NOT_EXISTS);
    }

    @Test
    void testGetFormGroupDefPage_delegatesMapper() {
        ProjectFormGroupDefPageReqVO reqVO = new ProjectFormGroupDefPageReqVO()
                .setFormId(10L)
                .setGroupCode("apply")
                .setGroupName("Apply")
                .setCollapsible(true)
                .setDefaultExpand(true);
        PageResult<ProjectFormGroupDefDO> pageResult = new PageResult<>(
                Collections.singletonList(ProjectFormGroupDefDO.builder().id(100L).build()), 1L);
        when(projectFormGroupDefMapper.selectPage(eq(reqVO))).thenReturn(pageResult);

        PageResult<ProjectFormGroupDefDO> result = projectFormGroupDefService.getFormGroupDefPage(reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(100L, result.getList().get(0).getId());
        verify(projectFormGroupDefMapper).selectPage(eq(reqVO));
    }

    private ProjectFormGroupDefSaveReqVO saveReqVO() {
        return new ProjectFormGroupDefSaveReqVO()
                .setFormId(10L)
                .setGroupCode("apply")
                .setGroupName("Apply Info")
                .setIcon("ep:document")
                .setCollapsible(true)
                .setDefaultExpand(true)
                .setVisibleRule(Collections.singletonMap("scene", "mobile"))
                .setSortNo(10);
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
