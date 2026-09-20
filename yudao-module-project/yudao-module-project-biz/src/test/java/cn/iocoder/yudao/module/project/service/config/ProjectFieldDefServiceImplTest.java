package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper;
import cn.iocoder.yudao.module.project.service.contract.ProjectContractFinancialFieldPolicy;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Spy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_FINANCIAL_FIELD_FORBIDDEN;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_DEF_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_DEF_NOT_EXISTS;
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

class ProjectFieldDefServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectFieldDefServiceImpl projectFieldDefService;

    @Mock
    private ProjectFieldDefMapper projectFieldDefMapper;
    @Mock
    private ProjectObjectDefMapper projectObjectDefMapper;
    @Mock
    private ProjectOperationLogService projectOperationLogService;
    @Spy
    private ProjectContractFinancialFieldPolicy projectContractFinancialFieldPolicy =
            new ProjectContractFinancialFieldPolicy();

    @Test
    void testCreateFieldDef_successWithDefaults() {
        ProjectFieldDefSaveReqVO reqVO = saveReqVO()
                .setCoreFlag(null)
                .setDataSourceType(null)
                .setRequired(null)
                .setUniqueFlag(null)
                .setReadonlyFlag(null)
                .setSearchable(null)
                .setSortable(null)
                .setGroupable(null)
                .setExportable(null)
                .setSortNo(null)
                .setStatus(null);
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(10L).build());
        doAnswer(invocation -> {
            ProjectFieldDefDO fieldDef = invocation.getArgument(0);
            fieldDef.setId(100L);
            return 1;
        }).when(projectFieldDefMapper).insert(any(ProjectFieldDefDO.class));

        Long id = projectFieldDefService.createFieldDef(reqVO);

        assertEquals(100L, id);
        ArgumentCaptor<ProjectFieldDefDO> captor = ArgumentCaptor.forClass(ProjectFieldDefDO.class);
        verify(projectFieldDefMapper).insert(captor.capture());
        ProjectFieldDefDO inserted = captor.getValue();
        assertEquals("cost_apply", inserted.getObjectCode());
        assertEquals("amount", inserted.getFieldCode());
        assertEquals("申请金额", inserted.getFieldName());
        assertEquals("money", inserted.getFieldType());
        assertFalse(inserted.getCoreFlag());
        assertEquals(0, inserted.getDataSourceType());
        assertFalse(inserted.getRequired());
        assertFalse(inserted.getUniqueFlag());
        assertFalse(inserted.getReadonlyFlag());
        assertFalse(inserted.getSearchable());
        assertFalse(inserted.getSortable());
        assertFalse(inserted.getGroupable());
        assertTrue(inserted.getExportable());
        assertEquals(0, inserted.getSortNo());
        assertEquals(0, inserted.getStatus());
    }

    @Test
    void testCreateFieldDef_objectNotExists() {
        assertServiceException(() -> projectFieldDefService.createFieldDef(saveReqVO()), OBJECT_DEF_NOT_EXISTS);
        verify(projectFieldDefMapper, never()).insert(any(ProjectFieldDefDO.class));
    }

    @Test
    void testCreateFieldDef_duplicateCode() {
        ProjectFieldDefSaveReqVO reqVO = saveReqVO();
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(10L).build());
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode(eq("cost_apply"), eq("amount")))
                .thenReturn(ProjectFieldDefDO.builder().id(99L).build());

        assertServiceException(() -> projectFieldDefService.createFieldDef(reqVO), FIELD_DEF_CODE_DUPLICATE);
        verify(projectFieldDefMapper, never()).insert(any(ProjectFieldDefDO.class));
    }

    @Test
    void testCreateFieldDef_rejectsContractFinancialFieldCodeBeforePersistence() {
        ProjectFieldDefSaveReqVO reqVO = saveReqVO()
                .setObjectCode("project_contract")
                .setFieldCode(" ＣＯＮＴＲＡＣＴ＿ＡＭＯＵＮＴ ");

        assertServiceException(() -> projectFieldDefService.createFieldDef(reqVO),
                CONTRACT_FINANCIAL_FIELD_FORBIDDEN);

        verifyNoInteractions(projectFieldDefMapper, projectObjectDefMapper, projectOperationLogService);
    }

    @Test
    void testCreateFieldDef_rejectsContractFinancialPhysicalColumnBeforePersistence() {
        ProjectFieldDefSaveReqVO reqVO = saveReqVO()
                .setObjectCode("project_contract")
                .setPhysicalColumn("profit-rate");

        assertServiceException(() -> projectFieldDefService.createFieldDef(reqVO),
                CONTRACT_FINANCIAL_FIELD_FORBIDDEN);

        verifyNoInteractions(projectFieldDefMapper, projectObjectDefMapper, projectOperationLogService);
    }

    @Test
    void testUpdateFieldDef_success() {
        ProjectFieldDefSaveReqVO reqVO = saveReqVO().setId(100L).setFieldName("审批金额")
                .setRequired(true).setSortNo(20).setStatus(1);
        when(projectFieldDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectFieldDefDO.builder().id(100L).build());
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(10L).build());
        when(projectFieldDefMapper.updateById(any(ProjectFieldDefDO.class))).thenReturn(1);

        projectFieldDefService.updateFieldDef(reqVO);

        ArgumentCaptor<ProjectFieldDefDO> captor = ArgumentCaptor.forClass(ProjectFieldDefDO.class);
        verify(projectFieldDefMapper).updateById(captor.capture());
        assertEquals(100L, captor.getValue().getId());
        assertEquals("审批金额", captor.getValue().getFieldName());
        assertTrue(captor.getValue().getRequired());
        assertEquals(20, captor.getValue().getSortNo());
        assertEquals(1, captor.getValue().getStatus());
    }

    @Test
    void testUpdateFieldDef_notExists() {
        ProjectFieldDefSaveReqVO reqVO = saveReqVO().setId(100L);

        assertServiceException(() -> projectFieldDefService.updateFieldDef(reqVO), FIELD_DEF_NOT_EXISTS);
        verify(projectFieldDefMapper, never()).updateById(any(ProjectFieldDefDO.class));
    }

    @Test
    void testUpdateFieldDef_duplicateOtherId() {
        ProjectFieldDefSaveReqVO reqVO = saveReqVO().setId(100L);
        when(projectFieldDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectFieldDefDO.builder().id(100L).build());
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(10L).build());
        when(projectFieldDefMapper.selectByObjectCodeAndFieldCode(eq("cost_apply"), eq("amount")))
                .thenReturn(ProjectFieldDefDO.builder().id(101L).build());

        assertServiceException(() -> projectFieldDefService.updateFieldDef(reqVO), FIELD_DEF_CODE_DUPLICATE);
        verify(projectFieldDefMapper, never()).updateById(any(ProjectFieldDefDO.class));
    }

    @Test
    void testUpdateFieldDef_rejectsContractFinancialFieldCodeBeforePersistence() {
        ProjectFieldDefSaveReqVO reqVO = saveReqVO().setId(100L)
                .setObjectCode("project_contract")
                .setFieldCode("received.amount");

        assertServiceException(() -> projectFieldDefService.updateFieldDef(reqVO),
                CONTRACT_FINANCIAL_FIELD_FORBIDDEN);

        verifyNoInteractions(projectFieldDefMapper, projectObjectDefMapper, projectOperationLogService);
    }

    @Test
    void testUpdateFieldDef_rejectsContractFinancialPhysicalColumnBeforePersistence() {
        ProjectFieldDefSaveReqVO reqVO = saveReqVO().setId(100L)
                .setObjectCode("project_contract")
                .setPhysicalColumn(" income amount ");

        assertServiceException(() -> projectFieldDefService.updateFieldDef(reqVO),
                CONTRACT_FINANCIAL_FIELD_FORBIDDEN);

        verifyNoInteractions(projectFieldDefMapper, projectObjectDefMapper, projectOperationLogService);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateFieldDef_nonSingleAffectedRowsFails(int actualRows) {
        ProjectFieldDefSaveReqVO reqVO = saveReqVO().setId(100L);
        when(projectFieldDefMapper.selectById(eq(100L)))
                .thenReturn(ProjectFieldDefDO.builder().id(100L).build());
        when(projectObjectDefMapper.selectByObjectCode(eq("cost_apply")))
                .thenReturn(ProjectObjectDefDO.builder().id(10L).build());
        when(projectFieldDefMapper.updateById(any(ProjectFieldDefDO.class))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectFieldDefService.updateFieldDef(reqVO),
                "updateFieldDef", actualRows);
    }

    @Test
    void testDeleteFieldDef_successLogsCompleteSnapshotAfterPersistence() {
        List<String> dictionaries = new ArrayList<>(Collections.singletonList("currency"));
        Map<String, Object> dataSourceConfig = new LinkedHashMap<>();
        dataSourceConfig.put("dictionaries", dictionaries);
        List<Integer> minimums = new ArrayList<>(Collections.singletonList(0));
        Map<String, Object> validateRule = new LinkedHashMap<>();
        validateRule.put("minimums", minimums);
        List<Integer> precisions = new ArrayList<>(Collections.singletonList(2));
        Map<String, Object> extraConfig = new LinkedHashMap<>();
        extraConfig.put("precisions", precisions);
        ProjectFieldDefDO fieldDef = ProjectFieldDefDO.builder()
                .id(100L)
                .objectCode("cost_apply")
                .fieldCode("amount")
                .fieldName("申请金额")
                .fieldType("money")
                .coreFlag(false)
                .physicalColumn("apply_amount")
                .dataSourceType(1)
                .dataSourceConfig(dataSourceConfig)
                .defaultValue("0")
                .required(true)
                .uniqueFlag(false)
                .readonlyFlag(false)
                .searchable(true)
                .sortable(true)
                .groupable(false)
                .exportable(true)
                .formulaExpr("amount * rate")
                .validateRule(validateRule)
                .extraConfig(extraConfig)
                .sortNo(10)
                .status(0)
                .build();
        Map<String, Object> expectedSnapshot = fieldDefSnapshot(fieldDef);
        expectedSnapshot.put("dataSourceConfig",
                Collections.singletonMap("dictionaries", Collections.singletonList("currency")));
        expectedSnapshot.put("validateRule",
                Collections.singletonMap("minimums", Collections.singletonList(0)));
        expectedSnapshot.put("extraConfig",
                Collections.singletonMap("precisions", Collections.singletonList(2)));
        when(projectFieldDefMapper.selectByIdForUpdate(eq(100L))).thenReturn(fieldDef);
        doAnswer(invocation -> {
            dictionaries.set(0, "mutated after snapshot");
            minimums.set(0, -1);
            precisions.set(0, 9);
            return 1;
        }).when(projectFieldDefMapper).deleteById(eq(100L));
        String reason = supplementaryText(500);

        projectFieldDefService.deleteFieldDef(100L, 30L, "\u00a0" + reason + "\u2003");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectFieldDefMapper, projectOperationLogService);
        order.verify(projectFieldDefMapper).selectByIdForUpdate(eq(100L));
        order.verify(projectFieldDefMapper).deleteById(eq(100L));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_field_def", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertEquals("field_def_delete", log.getActionType());
        assertEquals("删除字段定义", log.getActionName());
        assertEquals(reason, log.getReason());
        assertEquals(30L, log.getOperatorUserId());
        assertSnapshotContains(expectedSnapshot, log.getBeforeSnapshot());
        assertEquals(Collections.singletonMap("deleted", true), log.getAfterSnapshot());
    }

    @Test
    void testDeleteFieldDef_notExists() {
        assertServiceException(() -> projectFieldDefService.deleteFieldDef(100L, 30L, "cleanup"),
                FIELD_DEF_NOT_EXISTS);
        verify(projectFieldDefMapper, never()).deleteById(any(Long.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testDeleteFieldDef_nonSingleAffectedRowsFailsWithoutSuccessLog(int actualRows) {
        when(projectFieldDefMapper.selectByIdForUpdate(eq(100L)))
                .thenReturn(ProjectFieldDefDO.builder().id(100L).objectCode("cost_apply").build());
        when(projectFieldDefMapper.deleteById(eq(100L))).thenReturn(actualRows);

        assertPersistenceFailure(() -> projectFieldDefService.deleteFieldDef(100L, 30L, "cleanup"),
                "deleteFieldDef", actualRows);

        verify(projectFieldDefMapper).deleteById(eq(100L));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " \t ", "\u00a0\u2003"})
    void testDeleteFieldDef_blankReasonFailsBeforeLookup(String reason) {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectFieldDefService.deleteFieldDef(100L, 30L, reason));

        assertEquals("reason cannot be blank", failure.getMessage());
        verifyNoInteractions(projectFieldDefMapper, projectObjectDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteFieldDef_reasonOver500CodePointsFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectFieldDefService.deleteFieldDef(100L, 30L, supplementaryText(501)));

        assertEquals("reason cannot exceed 500 code points", failure.getMessage());
        verifyNoInteractions(projectFieldDefMapper, projectObjectDefMapper, projectOperationLogService);
    }

    @Test
    void testDeleteFieldDef_missingOperatorFailsBeforeLookup() {
        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> projectFieldDefService.deleteFieldDef(100L, null, "cleanup"));

        assertEquals("operatorUserId cannot be null", failure.getMessage());
        verifyNoInteractions(projectFieldDefMapper, projectObjectDefMapper, projectOperationLogService);
    }

    @Test
    void testGetFieldDef_notExists() {
        assertServiceException(() -> projectFieldDefService.getFieldDef(100L), FIELD_DEF_NOT_EXISTS);
    }

    @Test
    void testGetFieldDefPage_delegatesMapper() {
        ProjectFieldDefPageReqVO reqVO = new ProjectFieldDefPageReqVO()
                .setObjectCode("cost_apply")
                .setFieldCode("amount")
                .setFieldType("money")
                .setStatus(0);
        PageResult<ProjectFieldDefDO> pageResult = new PageResult<>(
                Collections.singletonList(ProjectFieldDefDO.builder().id(100L).build()), 1L);
        when(projectFieldDefMapper.selectPage(eq(reqVO))).thenReturn(pageResult);

        PageResult<ProjectFieldDefDO> result = projectFieldDefService.getFieldDefPage(reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(100L, result.getList().get(0).getId());
        verify(projectFieldDefMapper).selectPage(eq(reqVO));
    }

    private ProjectFieldDefSaveReqVO saveReqVO() {
        return new ProjectFieldDefSaveReqVO()
                .setObjectCode("cost_apply")
                .setFieldCode("amount")
                .setFieldName("申请金额")
                .setFieldType("money")
                .setCoreFlag(false)
                .setDataSourceType(0)
                .setRequired(false)
                .setUniqueFlag(false)
                .setReadonlyFlag(false)
                .setSearchable(true)
                .setSortable(true)
                .setGroupable(false)
                .setExportable(true)
                .setSortNo(10)
                .setStatus(0);
    }

    private static Map<String, Object> fieldDefSnapshot(ProjectFieldDefDO fieldDef) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", fieldDef.getId());
        snapshot.put("objectCode", fieldDef.getObjectCode());
        snapshot.put("fieldCode", fieldDef.getFieldCode());
        snapshot.put("fieldName", fieldDef.getFieldName());
        snapshot.put("fieldType", fieldDef.getFieldType());
        snapshot.put("coreFlag", fieldDef.getCoreFlag());
        snapshot.put("physicalColumn", fieldDef.getPhysicalColumn());
        snapshot.put("dataSourceType", fieldDef.getDataSourceType());
        snapshot.put("dataSourceConfig", fieldDef.getDataSourceConfig());
        snapshot.put("defaultValue", fieldDef.getDefaultValue());
        snapshot.put("required", fieldDef.getRequired());
        snapshot.put("uniqueFlag", fieldDef.getUniqueFlag());
        snapshot.put("readonlyFlag", fieldDef.getReadonlyFlag());
        snapshot.put("searchable", fieldDef.getSearchable());
        snapshot.put("sortable", fieldDef.getSortable());
        snapshot.put("groupable", fieldDef.getGroupable());
        snapshot.put("exportable", fieldDef.getExportable());
        snapshot.put("formulaExpr", fieldDef.getFormulaExpr());
        snapshot.put("validateRule", fieldDef.getValidateRule());
        snapshot.put("extraConfig", fieldDef.getExtraConfig());
        snapshot.put("sortNo", fieldDef.getSortNo());
        snapshot.put("status", fieldDef.getStatus());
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
