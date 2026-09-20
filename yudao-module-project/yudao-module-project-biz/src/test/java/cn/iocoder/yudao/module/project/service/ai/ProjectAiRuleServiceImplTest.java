package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiRulePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiRuleSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiRuleDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiRuleDefMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.Test;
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
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_RULE_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_RULE_CONFIG_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_RULE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_RULE_VERSION_CONFLICT;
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

class ProjectAiRuleServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAiRuleServiceImpl projectAiRuleService;

    @Mock
    private ProjectAiRuleDefMapper projectAiRuleDefMapper;
    @Mock
    private ProjectOperationLogService operationLogService;

    @Test
    void testCreateRule_successCopiesConfigAndDefaults() {
        ProjectAiRuleSaveReqVO reqVO = saveReqVO()
                .setEnabled(null)
                .setSortNo(null);
        doAnswer(invocation -> {
            ProjectAiRuleDefDO rule = invocation.getArgument(0);
            rule.setId(100L);
            return 1;
        }).when(projectAiRuleDefMapper).insert(any(ProjectAiRuleDefDO.class));

        Long id = projectAiRuleService.createRule(reqVO);

        assertEquals(100L, id);
        ArgumentCaptor<ProjectAiRuleDefDO> captor = ArgumentCaptor.forClass(ProjectAiRuleDefDO.class);
        verify(projectAiRuleDefMapper).insert(captor.capture());
        ProjectAiRuleDefDO inserted = captor.getValue();
        assertEquals("cost_amount_over_budget", inserted.getRuleCode());
        assertEquals("Cost amount over budget", inserted.getRuleName());
        assertEquals("cost_apply", inserted.getBizObject());
        assertEquals("cost_apply_risk", inserted.getAnalysisType());
        assertEquals("threshold", inserted.getRuleType());
        assertEquals("0.0800", inserted.getRuleConfig().get("applyAmountRateMediumThreshold"));
        assertEquals("Check amount against remaining budget", inserted.getPromptTemplate());
        assertTrue(inserted.getEnabled());
        assertEquals(0, inserted.getSortNo());
        assertEquals(1L, inserted.getVersion());
    }

    @Test
    void testCreateRule_auditsInitialVersion() {
        doAnswer(invocation -> {
            ProjectAiRuleDefDO rule = invocation.getArgument(0);
            rule.setId(100L);
            return 1;
        }).when(projectAiRuleDefMapper).insert(any(ProjectAiRuleDefDO.class));

        projectAiRuleService.createRule(saveReqVO());

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> captor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(captor.capture());
        ProjectOperationLogCreateReqDTO log = captor.getValue();
        assertEquals("ai_rule_create", log.getActionType());
        assertTrue(log.getBeforeSnapshot().isEmpty());
        assertEquals(1L, log.getAfterSnapshot().get("version"));
    }

    @Test
    void testCreateRule_duplicateCode() {
        when(projectAiRuleDefMapper.selectByRuleCode(eq("cost_amount_over_budget")))
                .thenReturn(ProjectAiRuleDefDO.builder().id(99L).build());

        assertServiceException(() -> projectAiRuleService.createRule(saveReqVO()), AI_RULE_CODE_DUPLICATE);
        verify(projectAiRuleDefMapper, never()).insert(any(ProjectAiRuleDefDO.class));
    }

    @Test
    void testUpdateRule_success() {
        ProjectAiRuleSaveReqVO reqVO = saveReqVO()
                .setId(100L)
                .setExpectedVersion(1L)
                .setEnabled(false)
                .setSortNo(20);
        when(projectAiRuleDefMapper.selectById(eq(100L))).thenReturn(existingRule(1L));
        when(projectAiRuleDefMapper.selectByRuleCode(eq("cost_amount_over_budget"))).thenReturn(null);
        when(projectAiRuleDefMapper.updateByIdAndVersion(any(ProjectAiRuleDefDO.class), eq(1L))).thenReturn(1);

        projectAiRuleService.updateRule(reqVO);

        ArgumentCaptor<ProjectAiRuleDefDO> captor = ArgumentCaptor.forClass(ProjectAiRuleDefDO.class);
        verify(projectAiRuleDefMapper).updateByIdAndVersion(captor.capture(), eq(1L));
        assertEquals(100L, captor.getValue().getId());
        assertEquals("cost_amount_over_budget", captor.getValue().getRuleCode());
        assertFalse(captor.getValue().getEnabled());
        assertEquals(20, captor.getValue().getSortNo());
        assertEquals(2L, captor.getValue().getVersion());
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(logCaptor.capture());
        assertEquals("ai_rule_disable", logCaptor.getValue().getActionType());
        assertEquals(1L, logCaptor.getValue().getBeforeSnapshot().get("version"));
        assertEquals(2L, logCaptor.getValue().getAfterSnapshot().get("version"));
    }

    @Test
    void testUpdateRule_staleVersionFailsWithoutAudit() {
        ProjectAiRuleSaveReqVO reqVO = saveReqVO().setId(100L).setExpectedVersion(1L);
        when(projectAiRuleDefMapper.selectById(eq(100L))).thenReturn(existingRule(2L));

        assertServiceException(() -> projectAiRuleService.updateRule(reqVO), AI_RULE_VERSION_CONFLICT);

        verify(projectAiRuleDefMapper, never()).updateByIdAndVersion(any(ProjectAiRuleDefDO.class), any(Long.class));
        verifyNoInteractions(operationLogService);
    }

    @Test
    void testUpdateRule_maxVersionFailsWithoutWrite() {
        ProjectAiRuleSaveReqVO reqVO = saveReqVO().setId(100L).setExpectedVersion(Long.MAX_VALUE);
        when(projectAiRuleDefMapper.selectById(eq(100L))).thenReturn(existingRule(Long.MAX_VALUE));

        assertServiceException(() -> projectAiRuleService.updateRule(reqVO), AI_RULE_VERSION_CONFLICT);

        verify(projectAiRuleDefMapper, never()).updateByIdAndVersion(any(ProjectAiRuleDefDO.class), any(Long.class));
        verifyNoInteractions(operationLogService);
    }

    @Test
    void testDeleteRule_maxVersionFailsWithoutWrite() {
        when(projectAiRuleDefMapper.selectById(eq(100L))).thenReturn(existingRule(Long.MAX_VALUE));

        assertServiceException(() -> projectAiRuleService.deleteRule(100L, 30L, "cleanup"),
                AI_RULE_VERSION_CONFLICT);

        verify(projectAiRuleDefMapper, never()).softDeleteByIdAndVersion(any(Long.class), any(Long.class));
        verifyNoInteractions(operationLogService);
    }

    @Test
    void testUpdateRule_conditionalWriteConflictFailsWithoutAudit() {
        ProjectAiRuleSaveReqVO reqVO = saveReqVO().setId(100L).setExpectedVersion(1L);
        when(projectAiRuleDefMapper.selectById(eq(100L))).thenReturn(existingRule(1L));
        when(projectAiRuleDefMapper.selectByRuleCode(eq("cost_amount_over_budget"))).thenReturn(null);
        when(projectAiRuleDefMapper.updateByIdAndVersion(any(ProjectAiRuleDefDO.class), eq(1L))).thenReturn(0);

        assertServiceException(() -> projectAiRuleService.updateRule(reqVO), AI_RULE_VERSION_CONFLICT);

        verifyNoInteractions(operationLogService);
    }

    @Test
    void testUpdateRule_notExists() {
        ProjectAiRuleSaveReqVO reqVO = saveReqVO().setId(100L);

        assertServiceException(() -> projectAiRuleService.updateRule(reqVO), AI_RULE_NOT_EXISTS);
        verify(projectAiRuleDefMapper, never()).updateById(any(ProjectAiRuleDefDO.class));
    }

    @Test
    void testUpdateRule_duplicateCode() {
        ProjectAiRuleSaveReqVO reqVO = saveReqVO().setId(100L).setExpectedVersion(1L);
        when(projectAiRuleDefMapper.selectById(eq(100L))).thenReturn(existingRule(1L));
        when(projectAiRuleDefMapper.selectByRuleCode(eq("cost_amount_over_budget")))
                .thenReturn(ProjectAiRuleDefDO.builder().id(200L).build());

        assertServiceException(() -> projectAiRuleService.updateRule(reqVO), AI_RULE_CODE_DUPLICATE);
        verify(projectAiRuleDefMapper, never()).updateById(any(ProjectAiRuleDefDO.class));
    }

    @Test
    void testDeleteRule_success() {
        String normalizedReason = deleteReason(500);
        Map<String, Object> ruleConfig = new LinkedHashMap<>();
        ruleConfig.put("applyAmountRateMediumThreshold", "0.0800");
        ruleConfig.put("applyAmountRateHighThreshold", "0.1200");
        ruleConfig.put("projectedCostRateHighThreshold", "0.9500");
        ProjectAiRuleDefDO rule = ProjectAiRuleDefDO.builder()
                .id(100L)
                .ruleCode("cost_amount_over_budget")
                .ruleName("Cost amount over budget")
                .bizObject("cost_apply")
                .analysisType("cost_apply_risk")
                .ruleType("threshold")
                .ruleConfig(ruleConfig)
                .promptTemplate("Check amount against remaining budget and projected cost")
                .enabled(true)
                .sortNo(10)
                .version(1L)
                .build();
        when(projectAiRuleDefMapper.selectById(eq(100L))).thenReturn(rule);
        when(projectAiRuleDefMapper.softDeleteByIdAndVersion(eq(100L), eq(1L))).thenReturn(1);

        projectAiRuleService.deleteRule(100L, 30L, "  " + normalizedReason + "  ");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectAiRuleDefMapper, operationLogService);
        order.verify(projectAiRuleDefMapper).selectById(eq(100L));
        order.verify(projectAiRuleDefMapper).softDeleteByIdAndVersion(eq(100L), eq(1L));
        order.verify(operationLogService).createOperationLog(logCaptor.capture());
        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project_ai_rule", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertEquals("ai_rule_delete", log.getActionType());
        assertEquals("删除 AI 规则", log.getActionName());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals(normalizedReason, log.getReason());
        assertEquals(500, log.getReason().codePointCount(0, log.getReason().length()));
        assertSnapshotContains(ruleSnapshot(rule), log.getBeforeSnapshot());
        assertEquals(Boolean.TRUE, log.getAfterSnapshot().get("deleted"));
        assertEquals(2L, log.getAfterSnapshot().get("version"));
    }

    @Test
    void testDeleteRule_notExists() {
        assertServiceException(() -> projectAiRuleService.deleteRule(100L, 30L, "cleanup"), AI_RULE_NOT_EXISTS);
        verify(projectAiRuleDefMapper, never()).softDeleteByIdAndVersion(any(Long.class), any(Long.class));
        verify(operationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDeleteRule_zeroAffectedRowsFailsWithoutSuccessLog() {
        when(projectAiRuleDefMapper.selectById(eq(100L))).thenReturn(existingRule(1L));
        when(projectAiRuleDefMapper.softDeleteByIdAndVersion(eq(100L), eq(1L))).thenReturn(0);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectAiRuleService.deleteRule(100L, 30L, "cleanup"));

        assertEquals("Persistence write failed: operation=deleteRule, actualRows=0, expectedRows=1",
                error.getMessage());
        verify(operationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDeleteRule_twoAffectedRowsFailsWithActualRowsWithoutSuccessLog() {
        when(projectAiRuleDefMapper.selectById(eq(100L))).thenReturn(existingRule(1L));
        when(projectAiRuleDefMapper.softDeleteByIdAndVersion(eq(100L), eq(1L))).thenReturn(2);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> projectAiRuleService.deleteRule(100L, 30L, "cleanup"));

        assertEquals("Persistence write failed: operation=deleteRule, actualRows=2, expectedRows=1",
                error.getMessage());
        verify(operationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDeleteRule_blankReasonFailsBeforeLookup() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> projectAiRuleService.deleteRule(100L, 30L, " \t "));

        assertEquals("reason cannot be blank", error.getMessage());
        verifyNoInteractions(projectAiRuleDefMapper, operationLogService);
    }

    @Test
    void testDeleteRule_fiveHundredOneCodePointReasonFailsBeforeLookup() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> projectAiRuleService.deleteRule(100L, 30L, "  " + deleteReason(501) + "  "));

        assertEquals("reason cannot exceed 500 code points", error.getMessage());
        verifyNoInteractions(projectAiRuleDefMapper, operationLogService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testDeleteRule_snapshotDoesNotShareMutableRuleConfigContainers() {
        List<Object> thresholds = new ArrayList<>();
        thresholds.add("0.0800");
        Map<String, Object> ruleConfig = new LinkedHashMap<>();
        ruleConfig.put("thresholds", thresholds);
        ProjectAiRuleDefDO rule = ProjectAiRuleDefDO.builder()
                .id(100L)
                .ruleCode("cost_amount_over_budget")
                .ruleConfig(ruleConfig)
                .version(1L)
                .build();
        when(projectAiRuleDefMapper.selectById(eq(100L))).thenReturn(rule);
        when(projectAiRuleDefMapper.softDeleteByIdAndVersion(eq(100L), eq(1L))).thenReturn(1);

        projectAiRuleService.deleteRule(100L, 30L, "cleanup");

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(logCaptor.capture());
        thresholds.add("mutated");
        ruleConfig.put("late", true);
        Map<String, Object> snapshotConfig = (Map<String, Object>)
                logCaptor.getValue().getBeforeSnapshot().get("ruleConfig");
        assertEquals(Collections.singletonList("0.0800"), snapshotConfig.get("thresholds"));
        assertFalse(snapshotConfig.containsKey("late"));
    }

    @Test
    void testDeleteRule_cyclicRuleConfigFailsWithoutSuccessLog() {
        Map<String, Object> ruleConfig = new LinkedHashMap<>();
        ruleConfig.put("self", ruleConfig);
        ProjectAiRuleDefDO rule = ProjectAiRuleDefDO.builder()
                .id(100L)
                .ruleCode("cost_amount_over_budget")
                .ruleConfig(ruleConfig)
                .version(1L)
                .build();
        when(projectAiRuleDefMapper.selectById(eq(100L))).thenReturn(rule);
        when(projectAiRuleDefMapper.softDeleteByIdAndVersion(eq(100L), eq(1L))).thenReturn(1);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectAiRuleService.deleteRule(100L, 30L, "cleanup"));

        assertEquals("AI rule snapshot contains a cyclic container", failure.getMessage());
        verify(projectAiRuleDefMapper).softDeleteByIdAndVersion(100L, 1L);
        verify(operationLogService, never()).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testCreateRule_unknownThresholdConfigKeyFailsLoudly() {
        ProjectAiRuleSaveReqVO reqVO = saveReqVO()
                .setRuleConfig(Collections.singletonMap("maxRate", "0.9000"));

        assertServiceException(() -> projectAiRuleService.createRule(reqVO), AI_RULE_CONFIG_INVALID);
        verify(projectAiRuleDefMapper, never()).insert(any(ProjectAiRuleDefDO.class));
    }

    @Test
    void testCreateRule_invalidThresholdValueFailsLoudly() {
        ProjectAiRuleSaveReqVO reqVO = saveReqVO()
                .setRuleConfig(Collections.singletonMap("applyAmountRateMediumThreshold", "abc"));

        assertServiceException(() -> projectAiRuleService.createRule(reqVO), AI_RULE_CONFIG_INVALID);
        verify(projectAiRuleDefMapper, never()).insert(any(ProjectAiRuleDefDO.class));
    }

    @Test
    void testUpdateRule_zeroInventoryCountThresholdFailsLoudly() {
        ProjectAiRuleSaveReqVO reqVO = saveReqVO()
                .setId(100L)
                .setExpectedVersion(1L)
                .setBizObject("inventory")
                .setAnalysisType("inventory_warning")
                .setRuleConfig(Collections.singletonMap("frequentOutboundCountThreshold", "0"));
        when(projectAiRuleDefMapper.selectById(eq(100L))).thenReturn(existingRule(1L));

        assertServiceException(() -> projectAiRuleService.updateRule(reqVO), AI_RULE_CONFIG_INVALID);
        verify(projectAiRuleDefMapper, never()).updateById(any(ProjectAiRuleDefDO.class));
    }

    @Test
    void testCreateRule_fractionalInventoryCountThresholdFailsLoudly() {
        ProjectAiRuleSaveReqVO reqVO = saveReqVO()
                .setBizObject("inventory")
                .setAnalysisType("inventory_warning")
                .setRuleConfig(Collections.singletonMap("frequentOutboundCountThreshold", "2.5"));

        assertServiceException(() -> projectAiRuleService.createRule(reqVO), AI_RULE_CONFIG_INVALID);
        verify(projectAiRuleDefMapper, never()).insert(any(ProjectAiRuleDefDO.class));
    }

    @Test
    void testGetRule_notExists() {
        assertServiceException(() -> projectAiRuleService.getRule(100L), AI_RULE_NOT_EXISTS);
    }

    @Test
    void testGetRulePage_delegatesMapper() {
        ProjectAiRulePageReqVO reqVO = new ProjectAiRulePageReqVO()
                .setBizObject("project")
                .setAnalysisType("operating_risk")
                .setEnabled(true);
        PageResult<ProjectAiRuleDefDO> pageResult = new PageResult<>(
                Collections.singletonList(ProjectAiRuleDefDO.builder().id(100L).build()), 1L);
        when(projectAiRuleDefMapper.selectPage(eq(reqVO))).thenReturn(pageResult);

        PageResult<ProjectAiRuleDefDO> result = projectAiRuleService.getRulePage(reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals(100L, result.getList().get(0).getId());
        verify(projectAiRuleDefMapper).selectPage(eq(reqVO));
    }

    @Test
    void testGetEnabledRules_delegatesMapper() {
        List<ProjectAiRuleDefDO> rules = Collections.singletonList(ProjectAiRuleDefDO.builder()
                .id(100L)
                .enabled(true)
                .sortNo(10)
                .build());
        when(projectAiRuleDefMapper.selectListByBizObjectAndAnalysisType(eq("cost_apply"), eq("cost_apply_risk")))
                .thenReturn(rules);

        List<ProjectAiRuleDefDO> result = projectAiRuleService.getEnabledRules("cost_apply", "cost_apply_risk");

        assertEquals(1, result.size());
        assertEquals(100L, result.get(0).getId());
        verify(projectAiRuleDefMapper).selectListByBizObjectAndAnalysisType(eq("cost_apply"), eq("cost_apply_risk"));
    }

    private ProjectAiRuleSaveReqVO saveReqVO() {
        return new ProjectAiRuleSaveReqVO()
                .setRuleCode("cost_amount_over_budget")
                .setRuleName("Cost amount over budget")
                .setBizObject("cost_apply")
                .setAnalysisType("cost_apply_risk")
                .setRuleType("threshold")
                .setRuleConfig(Collections.singletonMap("applyAmountRateMediumThreshold", "0.0800"))
                .setPromptTemplate("Check amount against remaining budget")
                .setEnabled(true)
                .setSortNo(10);
    }

    private ProjectAiRuleDefDO existingRule(long version) {
        return ProjectAiRuleDefDO.builder()
                .id(100L)
                .ruleCode("old_rule")
                .ruleName("Old rule")
                .bizObject("cost_apply")
                .analysisType("cost_apply_risk")
                .ruleType("threshold")
                .ruleConfig(Collections.singletonMap("applyAmountRateMediumThreshold", "0.0800"))
                .enabled(true)
                .sortNo(10)
                .version(version)
                .build();
    }

    private static Map<String, Object> ruleSnapshot(ProjectAiRuleDefDO rule) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", rule.getId());
        snapshot.put("ruleCode", rule.getRuleCode());
        snapshot.put("ruleName", rule.getRuleName());
        snapshot.put("bizObject", rule.getBizObject());
        snapshot.put("analysisType", rule.getAnalysisType());
        snapshot.put("ruleType", rule.getRuleType());
        snapshot.put("ruleConfig", rule.getRuleConfig());
        snapshot.put("promptTemplate", rule.getPromptTemplate());
        snapshot.put("enabled", rule.getEnabled());
        snapshot.put("sortNo", rule.getSortNo());
        return snapshot;
    }

    private static void assertSnapshotContains(Map<String, Object> expected, Map<String, Object> actual) {
        assertTrue(actual.keySet().containsAll(expected.keySet()));
        expected.forEach((key, value) -> assertEquals(value, actual.get(key), key));
    }

    private static String deleteReason(int codePointCount) {
        return String.join("", Collections.nCopies(codePointCount, "\uD83D\uDEE0"));
    }

}
