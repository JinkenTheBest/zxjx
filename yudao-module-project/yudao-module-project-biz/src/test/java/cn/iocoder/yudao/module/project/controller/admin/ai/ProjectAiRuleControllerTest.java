package cn.iocoder.yudao.module.project.controller.admin.ai;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiRulePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiRuleRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiRuleSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiRuleDefDO;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiRuleService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectAiRuleControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAiRuleController projectAiRuleController;

    @Mock
    private ProjectAiRuleService projectAiRuleService;

    @Test
    void testCreateRule() {
        ProjectAiRuleSaveReqVO reqVO = saveReqVO();
        when(projectAiRuleService.createRule(eq(reqVO))).thenReturn(100L);

        CommonResult<Long> result = projectAiRuleController.createRule(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
        verify(projectAiRuleService).createRule(eq(reqVO));
    }

    @Test
    void testUpdateRule() {
        ProjectAiRuleSaveReqVO reqVO = saveReqVO().setId(100L);

        CommonResult<Boolean> result = projectAiRuleController.updateRule(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectAiRuleService).updateRule(eq(reqVO));
    }

    @Test
    void testDeleteRule_usesLoginUser() {
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);

            CommonResult<Boolean> result = projectAiRuleController.deleteRule(100L, "cleanup duplicate rule");

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectAiRuleService).deleteRule(eq(100L), eq(30L), eq("cleanup duplicate rule"));
        }
    }

    @Test
    void testGetRule() {
        ProjectAiRuleDefDO rule = ruleDO(100L);
        when(projectAiRuleService.getRule(eq(100L))).thenReturn(rule);

        CommonResult<ProjectAiRuleRespVO> result = projectAiRuleController.getRule(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("cost_amount_over_budget", result.getData().getRuleCode());
        assertEquals(90, result.getData().getRuleConfig().get("maxRate"));
        verify(projectAiRuleService).getRule(eq(100L));
    }

    @Test
    void testGetRulePage() {
        ProjectAiRulePageReqVO reqVO = new ProjectAiRulePageReqVO().setBizObject("cost_apply");
        when(projectAiRuleService.getRulePage(eq(reqVO)))
                .thenReturn(new PageResult<>(Collections.singletonList(ruleDO(100L)), 1L));

        CommonResult<PageResult<ProjectAiRuleRespVO>> result = projectAiRuleController.getRulePage(reqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("cost_apply", result.getData().getList().get(0).getBizObject());
        verify(projectAiRuleService).getRulePage(eq(reqVO));
    }

    @Test
    void testGetEnabledRuleList() {
        when(projectAiRuleService.getEnabledRules(eq("cost_apply"), eq("cost_apply_risk")))
                .thenReturn(Collections.singletonList(ruleDO(100L)));

        CommonResult<List<ProjectAiRuleRespVO>> result =
                projectAiRuleController.getEnabledRuleList("cost_apply", "cost_apply_risk");

        assertTrue(result.isSuccess());
        assertEquals(1, result.getData().size());
        assertEquals(100L, result.getData().get(0).getId());
        verify(projectAiRuleService).getEnabledRules(eq("cost_apply"), eq("cost_apply_risk"));
    }

    private ProjectAiRuleSaveReqVO saveReqVO() {
        return new ProjectAiRuleSaveReqVO()
                .setRuleCode("cost_amount_over_budget")
                .setRuleName("Cost amount over budget")
                .setBizObject("cost_apply")
                .setAnalysisType("cost_apply_risk")
                .setRuleType("threshold")
                .setRuleConfig(Collections.singletonMap("maxRate", 90))
                .setPromptTemplate("Check amount against remaining budget")
                .setEnabled(true)
                .setSortNo(10);
    }

    private ProjectAiRuleDefDO ruleDO(Long id) {
        ProjectAiRuleDefDO rule = ProjectAiRuleDefDO.builder()
                .id(id)
                .ruleCode("cost_amount_over_budget")
                .ruleName("Cost amount over budget")
                .bizObject("cost_apply")
                .analysisType("cost_apply_risk")
                .ruleType("threshold")
                .ruleConfig(Collections.singletonMap("maxRate", 90))
                .promptTemplate("Check amount against remaining budget")
                .enabled(true)
                .sortNo(10)
                .build();
        rule.setCreateTime(LocalDateTime.of(2026, 7, 2, 10, 0));
        return rule;
    }

}
