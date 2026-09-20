package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormFieldDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormFieldDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormFieldDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormGroupDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormFieldDefMapper;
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
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_FIELD_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_GROUP_DEF_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectFormFieldDefServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectFormFieldDefServiceImpl projectFormFieldDefService;

    @Mock
    private ProjectFormFieldDefMapper projectFormFieldDefMapper;
    @Mock
    private ProjectFormDefMapper projectFormDefMapper;
    @Mock
    private ProjectFieldDefMapper projectFieldDefMapper;
    @Mock
    private ProjectFormGroupDefMapper projectFormGroupDefMapper;
    @Mock
    private ProjectOperationLogService projectOperationLogService;

    @Test
    void testCreateFormFieldDef_successWithDefaults() {
        ProjectFormFieldDefSaveReqVO reqVO = saveReqVO()
                .setSpan(null)
                .setRequired(null)
                .setReadonly(null)
                .setHidden(null)
                .setSortNo(null);
        mockValidFormFieldContext();
        doAnswer(invocation -> {
            ProjectFormFieldDefDO formFieldDef = invocation.getArgument(0);
            formFieldDef.setId(100L);
            return 1;
        }).when(projectFormFieldDefMapper).insert(any(ProjectFormFieldDefDO.class));

        Long id = projectFormFieldDefService.createFormFieldDef(reqVO);

        assertEquals(100L, id);
        ArgumentCaptor<ProjectFormFieldDefDO> captor = ArgumentCaptor.forClass(ProjectFormFieldDefDO.class);
        verify(projectFormFieldDefMapper).insert(captor.capture());
        ProjectFormFieldDefDO inserted = captor.getValue();
        assertEquals(10L, inserted.getFormId());
        assertEquals(30L, inserted.getGroupId());
        assertEquals("amount", inserted.getFieldCode());
        assertEquals("money-input", inserted.getComponentType());
        assertEquals(12, inserted.getSpan());
        assertFalse(inserted.getRequired());
        assertFalse(inserted.getReadonly());
        assertFalse(inserted.getHidden());
        assertEquals(0, inserted.getSortNo());
    }

    @Test
    void testCreateFormFieldDef_withoutGroup() {
        ProjectFormFieldDefSaveReqVO reqVO = saveReqVO().setGroupId(null);
        when(projectFormDefMapper.selectById(eq(10L))).thenReturn(formDef());
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode(eq("cost_apply"), eq("amount")))
                .thenReturn(ProjectFieldDefDO.builder().id(20L).objectCode("cost_apply").fieldCode("amount").build());
        doAnswer(invocation -> {
            ProjectFormFieldDefDO formFieldDef = invocation.getArgument(0);
            formFieldDef.setId(101L);
            return 1;
        }).when(projectFormFieldDefMapper).insert(any(ProjectFormFieldDefDO.class));

        Long id = projectFormFieldDefService.createFormFieldDef(reqVO);

        assertEquals(101L, id);
        ArgumentCaptor<ProjectFormFieldDefDO> captor = ArgumentCaptor.forClass(ProjectFormFieldDefDO.class);
        verify(projectFormFieldDefMapper).insert(captor.capture());
        assertNull(captor.getValue().getGroupId());
        verify(projectFormGroupDefMapper, never()).selectById(any(Long.class));
    }

    @Test
    void testCreateFormFieldDef_formNotExists() {
        assertServiceException(() -> projectFormFieldDefService.createFormFieldDef(saveReqVO()), FORM_DEF_NOT_EXISTS);
        verify(projectFormFieldDefMapper, never()).insert(any(ProjectFormFieldDefDO.class));
    }

    @Test
    void testCreateFormFieldDef_fieldNotExistsForFormObject() {
        ProjectFormFieldDefSaveReqVO reqVO = saveReqVO();
        when(projectFormDefMapper.selectById(eq(10L))).thenReturn(formDef());

        assertServiceException(() -> projectFormFieldDefService.createFormFieldDef(reqVO), FIELD_DEF_NOT_EXISTS);
        verify(projectFormFieldDefMapper, never()).insert(any(ProjectFormFieldDefDO.class));
    }

    @Test
    void testCreateFormFieldDef_groupNotBelongsToForm() {
        ProjectFormFieldDefSaveReqVO reqVO = saveReqVO();
        when(projectFormDefMapper.selectById(eq(10L))).thenReturn(formDef());
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode(eq("cost_apply"), eq("amount")))
                .thenReturn(ProjectFieldDefDO.builder().id(20L).build());
        when(projectFormGroupDefMapper.selectById(eq(30L)))
                .thenReturn(ProjectFormGroupDefDO.builder().id(30L).formId(11L).build());

        assertServiceException(() -> projectFormFieldDefService.createFormFieldDef(reqVO),
                FORM_GROUP_DEF_NOT_EXISTS);
        verify(projectFormFieldDefMapper, never()).insert(any(ProjectFormFieldDefDO.class));
    }

    @Test
    void testUpdateFormFieldDef_success() {
        ProjectFormFieldDefSaveReqVO reqVO = saveReqVO().setId(100L)
                .setLabel("Approve Amount")
                .setReadonly(true)
                .setSortNo(20);
        when(projectFormFieldDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectFormFieldDefDO.builder().id(100L).build());
        mockValidFormFieldContext();
        when(projectFormFieldDefMapper.updateById(any(ProjectFormFieldDefDO.class))).thenReturn(1);

        projectFormFieldDefService.updateFormFieldDef(reqVO);

        ArgumentCaptor<ProjectFormFieldDefDO> captor = ArgumentCaptor.forClass(ProjectFormFieldDefDO.class);
        verify(projectFormFieldDefMapper).updateById(captor.capture());
        assertEquals(100L, captor.getValue().getId());
        assertEquals("Approve Amount", captor.getValue().getLabel());
        assertEquals(Boolean.TRUE, captor.getValue().getReadonly());
        assertEquals(20, captor.getValue().getSortNo());
    }

    @Test
    void testUpdateFormFieldDef_notExists() {
        ProjectFormFieldDefSaveReqVO reqVO = saveReqVO().setId(100L);

        assertServiceException(() -> projectFormFieldDefService.updateFormFieldDef(reqVO),
                FORM_FIELD_DEF_NOT_EXISTS);
        verify(projectFormFieldDefMapper, never()).updateById(any(ProjectFormFieldDefDO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateFormFieldDef_nonSingleAffectedRowsFails(int actualRows) {
        ProjectFormFieldDefSaveReqVO reqVO = saveReqVO().setId(100L);
        when(projectFormFieldDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectFormFieldDefDO.builder().id(100L).build());
        mockValidFormFieldContext();
        when(projectFormFieldDefMapper.updateById(any(ProjectFormFieldDefDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectFormFieldDefService.updateFormFieldDef(reqVO),
                "updateFormFieldDef", actualRows);
    }

    @Test
    void testDeleteFormFieldDef_success() {
        List<String> visibleStatuses = new ArrayList<>(Collections.singletonList("draft"));
        Map<String, Object> visibleRule = new LinkedHashMap<>();
        visibleRule.put("statuses", visibleStatuses);
        List<String> linkageSources = new ArrayList<>(Collections.singletonList("contractAmount"));
        Map<String, Object> linkageRule = new LinkedHashMap<>();
        linkageRule.put("sources", linkageSources);
        List<Integer> precisions = new ArrayList<>(Collections.singletonList(2));
        Map<String, Object> componentProps = new LinkedHashMap<>();
        componentProps.put("precisions", precisions);
        ProjectFormFieldDefDO formFieldDef = ProjectFormFieldDefDO.builder()
                .id(100L)
                .formId(10L)
                .groupId(30L)
                .fieldCode("amount")
                .componentType("money-input")
                .label("Apply Amount")
                .placeholder("Enter apply amount")
                .span(12)
                .required(true)
                .readonly(false)
                .hidden(false)
                .visibleRule(visibleRule)
                .linkageRule(linkageRule)
                .componentProps(componentProps)
                .sortNo(10)
                .build();
        when(projectFormFieldDefMapper.selectByIdForUpdate(eq(100L)))
                .thenReturn(formFieldDef);
        doAnswer(invocation -> {
            visibleStatuses.set(0, "mutated after snapshot");
            linkageSources.set(0, "mutated after snapshot");
            precisions.set(0, 9);
            return 1;
        }).when(projectFormFieldDefMapper).deleteById(eq(100L));
        String reason = supplementaryText(500);

        projectFormFieldDefService.deleteFormFieldDef(100L, 30L, "\u00a0" + reason + "\u2003");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectFormFieldDefMapper, projectOperationLogService);
        order.verify(projectFormFieldDefMapper).selectByIdForUpdate(eq(100L));
        order.verify(projectFormFieldDefMapper).deleteById(eq(100L));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_form_field_def", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertNull(log.getProjectId());
        assertEquals("form_field_def_delete", log.getActionType());
        assertEquals("删除表单字段定义", log.getActionName());
        assertEquals(reason, log.getReason());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals(100L, log.getBeforeSnapshot().get("id"));
        assertEquals(10L, log.getBeforeSnapshot().get("formId"));
        assertEquals(30L, log.getBeforeSnapshot().get("groupId"));
        assertEquals("amount", log.getBeforeSnapshot().get("fieldCode"));
        assertEquals("money-input", log.getBeforeSnapshot().get("componentType"));
        assertEquals("Apply Amount", log.getBeforeSnapshot().get("label"));
        assertEquals("Enter apply amount", log.getBeforeSnapshot().get("placeholder"));
        assertEquals(12, log.getBeforeSnapshot().get("span"));
        assertEquals(true, log.getBeforeSnapshot().get("required"));
        assertEquals(false, log.getBeforeSnapshot().get("readonly"));
        assertEquals(false, log.getBeforeSnapshot().get("hidden"));
        Map<?, ?> snapshotVisibleRule = (Map<?, ?>) log.getBeforeSnapshot().get("visibleRule");
        Map<?, ?> snapshotLinkageRule = (Map<?, ?>) log.getBeforeSnapshot().get("linkageRule");
        Map<?, ?> snapshotComponentProps = (Map<?, ?>) log.getBeforeSnapshot().get("componentProps");
        assertEquals(Collections.singletonList("draft"), snapshotVisibleRule.get("statuses"));
        assertEquals(Collections.singletonList("contractAmount"), snapshotLinkageRule.get("sources"));
        assertEquals(Collections.singletonList(2), snapshotComponentProps.get("precisions"));
        assertEquals(10, log.getBeforeSnapshot().get("sortNo"));
        assertEquals(Collections.singletonMap("deleted", true), log.getAfterSnapshot());
    }

    @Test
    void testDeleteFormFieldDef_notExists() {
        assertServiceException(() -> projectFormFieldDefService.deleteFormFieldDef(100L, 30L, "cleanup"),
                FORM_FIELD_DEF_NOT_EXISTS);
        verify(projectFormFieldDefMapper, never()).deleteById(any(Long.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteFormFieldDef_nonSingleAffectedRowsFailsWithoutSuccessLog(int actualRows) {
        when(projectFormFieldDefMapper.selectByIdForUpdate(eq(100L)))
                .thenReturn(ProjectFormFieldDefDO.builder().id(100L).formId(10L).build());
        when(projectFormFieldDefMapper.deleteById(eq(100L))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectFormFieldDefService.deleteFormFieldDef(100L, 30L, "cleanup"),
                "deleteFormFieldDef", actualRows);

        verify(projectFormFieldDefMapper).deleteById(eq(100L));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " \t ", "\u00a0\u2003"})
    void testDeleteFormFieldDef_blankReasonFailsBeforeLookup(String reason) {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectFormFieldDefService.deleteFormFieldDef(100L, 30L, reason));

        assertEquals("reason cannot be blank", failure.getMessage());
        verifyNoInteractions(projectFormFieldDefMapper, projectFormDefMapper, projectFieldDefMapper,
                projectFormGroupDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteFormFieldDef_reasonOver500CodePointsFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectFormFieldDefService.deleteFormFieldDef(100L, 30L, supplementaryText(501)));

        assertEquals("reason cannot exceed 500 code points", failure.getMessage());
        verifyNoInteractions(projectFormFieldDefMapper, projectFormDefMapper, projectFieldDefMapper,
                projectFormGroupDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteFormFieldDef_missingOperatorFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectFormFieldDefService.deleteFormFieldDef(100L, null, "cleanup"));

        assertEquals("operatorUserId cannot be null", failure.getMessage());
        verifyNoInteractions(projectFormFieldDefMapper, projectFormDefMapper, projectFieldDefMapper,
                projectFormGroupDefMapper, projectOperationLogService);
    }

    @Test
    void testGetFormFieldDef_notExists() {
        assertServiceException(() -> projectFormFieldDefService.getFormFieldDef(100L),
                FORM_FIELD_DEF_NOT_EXISTS);
    }

    @Test
    void testGetFormFieldDefPage_delegatesMapper() {
        ProjectFormFieldDefPageReqVO reqVO = new ProjectFormFieldDefPageReqVO()
                .setFormId(10L)
                .setGroupId(30L)
                .setFieldCode("amount")
                .setComponentType("money-input")
                .setHidden(false);
        PageResult<ProjectFormFieldDefDO> pageResult = new PageResult<>(
                Collections.singletonList(ProjectFormFieldDefDO.builder().id(100L).build()), 1L);
        when(projectFormFieldDefMapper.selectPage(eq(reqVO))).thenReturn(pageResult);

        PageResult<ProjectFormFieldDefDO> result = projectFormFieldDefService.getFormFieldDefPage(reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(100L, result.getList().get(0).getId());
        verify(projectFormFieldDefMapper).selectPage(eq(reqVO));
    }

    private void mockValidFormFieldContext() {
        when(projectFormDefMapper.selectById(eq(10L))).thenReturn(formDef());
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode(eq("cost_apply"), eq("amount")))
                .thenReturn(ProjectFieldDefDO.builder().id(20L).objectCode("cost_apply").fieldCode("amount").build());
        when(projectFormGroupDefMapper.selectById(eq(30L))).thenReturn(formGroupDef());
    }

    private ProjectFormDefDO formDef() {
        return ProjectFormDefDO.builder().id(10L).objectCode("cost_apply").build();
    }

    private ProjectFormGroupDefDO formGroupDef() {
        return ProjectFormGroupDefDO.builder().id(30L).formId(10L).build();
    }

    private ProjectFormFieldDefSaveReqVO saveReqVO() {
        return new ProjectFormFieldDefSaveReqVO()
                .setFormId(10L)
                .setGroupId(30L)
                .setFieldCode("amount")
                .setComponentType("money-input")
                .setLabel("Apply Amount")
                .setPlaceholder("Please enter amount")
                .setSpan(12)
                .setRequired(true)
                .setReadonly(false)
                .setHidden(false)
                .setComponentProps(Collections.singletonMap("precision", 2))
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
