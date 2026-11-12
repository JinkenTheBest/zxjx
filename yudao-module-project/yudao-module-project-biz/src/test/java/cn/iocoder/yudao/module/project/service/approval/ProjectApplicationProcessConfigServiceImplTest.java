package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_CONFIG_DISABLED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_CONFIG_KEY_EMPTY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class ProjectApplicationProcessConfigServiceImplTest extends BaseMockitoUnitTest {

    @Test
    void generalPlanMustBeConfiguredSeparatelyFromPurchase() {
        when(objectDefMapper.selectByObjectCode("project_plan_approval")).thenReturn(ProjectObjectDefDO.builder()
                .enableProcess(true).defaultProcessKey("purchase_flow").build());
        assertEquals("purchase_flow", projectApplicationProcessConfigService.getPlanApprovalProcessKey());
        assertFalse(projectApplicationProcessConfigService.isGeneralPlanConfigured());
        assertServiceException(() -> projectApplicationProcessConfigService.getGeneralPlanApprovalProcessKey(),
                PROCESS_CONFIG_KEY_EMPTY);
        when(objectDefMapper.selectByObjectCode("project_general_plan_approval")).thenReturn(ProjectObjectDefDO.builder()
                .enableProcess(true).defaultProcessKey("general_flow").build());
        assertTrue(projectApplicationProcessConfigService.isGeneralPlanConfigured());
        assertEquals("general_flow", projectApplicationProcessConfigService.getGeneralPlanApprovalProcessKey());
        assertTrue(projectApplicationProcessConfigService.matchesPlanApprovalProcessKey("general_flow"));
        assertTrue(projectApplicationProcessConfigService.matchesPlanApprovalProcessKey("purchase_flow"));
        assertEquals(java.util.Arrays.asList("purchase_flow", "general_flow"),
                projectApplicationProcessConfigService.getPlanApprovalProcessKeys());
    }

    @Test
    void disabledGeneralPlanCannotSubmitOrFallBackToPurchase() {
        when(objectDefMapper.selectByObjectCode("project_general_plan_approval")).thenReturn(ProjectObjectDefDO.builder()
                .enableProcess(false).defaultProcessKey("general_flow").build());
        assertFalse(projectApplicationProcessConfigService.isGeneralPlanConfigured());
        assertServiceException(() -> projectApplicationProcessConfigService.getGeneralPlanApprovalProcessKey(),
                PROCESS_CONFIG_DISABLED);
    }

    @InjectMocks
    private ProjectApplicationProcessConfigServiceImpl projectApplicationProcessConfigService;

    @Mock
    private ProjectObjectDefMapper objectDefMapper;

    @Test
    void testGetCostApplyProcessKey_objectNotConfiguredUsesDefaultKey() {
        String result = projectApplicationProcessConfigService.getCostApplyProcessKey();

        assertEquals("project_cost_apply", result);
    }

    @Test
    void testGetCostApplyProcessKey_configuredKeyOverridesDefaultKey() {
        when(objectDefMapper.selectByObjectCode(eq("project_cost_apply"))).thenReturn(ProjectObjectDefDO.builder()
                .objectCode("project_cost_apply")
                .enableProcess(true)
                .defaultProcessKey("custom_cost_flow")
                .build());

        String result = projectApplicationProcessConfigService.getCostApplyProcessKey();

        assertEquals("custom_cost_flow", result);
    }

    @Test
    void testMatchesCostApplyProcessKey_defaultKeyMatchesWithoutConfig() {
        boolean result = projectApplicationProcessConfigService.matchesCostApplyProcessKey("project_cost_apply");

        assertTrue(result);
    }

    @Test
    void testMatchesCostApplyProcessKey_configuredKeyMatches() {
        when(objectDefMapper.selectByObjectCode(eq("project_cost_apply"))).thenReturn(ProjectObjectDefDO.builder()
                .objectCode("project_cost_apply")
                .enableProcess(true)
                .defaultProcessKey("custom_cost_flow")
                .build());

        boolean result = projectApplicationProcessConfigService.matchesCostApplyProcessKey("custom_cost_flow");

        assertTrue(result);
    }

    @Test
    void testMatchesCostApplyProcessKey_disabledConfigDoesNotMatchCustomKey() {
        when(objectDefMapper.selectByObjectCode(eq("project_cost_apply"))).thenReturn(ProjectObjectDefDO.builder()
                .objectCode("project_cost_apply")
                .enableProcess(false)
                .defaultProcessKey("custom_cost_flow")
                .build());

        boolean result = projectApplicationProcessConfigService.matchesCostApplyProcessKey("custom_cost_flow");

        assertFalse(result);
    }

    @Test
    void testGetMaterialRequisitionProcessKey_objectNotConfiguredUsesDefaultKey() {
        String result = projectApplicationProcessConfigService.getMaterialRequisitionProcessKey();

        assertEquals("project_material_requisition", result);
    }

    @Test
    void testGetPlanApprovalProcessKey_objectNotConfiguredUsesDefaultKey() {
        String result = projectApplicationProcessConfigService.getPlanApprovalProcessKey();

        assertEquals("project_plan_approval", result);
    }

    @Test
    void testGetPlanApprovalProcessKey_configuredKeyOverridesDefaultKey() {
        when(objectDefMapper.selectByObjectCode(eq("project_plan_approval"))).thenReturn(ProjectObjectDefDO.builder()
                .objectCode("project_plan_approval")
                .enableProcess(true)
                .defaultProcessKey("custom_plan_flow")
                .build());

        String result = projectApplicationProcessConfigService.getPlanApprovalProcessKey();

        assertEquals("custom_plan_flow", result);
    }

    @Test
    void testMatchesPlanApprovalProcessKey_configuredKeyMatches() {
        when(objectDefMapper.selectByObjectCode(eq("project_plan_approval"))).thenReturn(ProjectObjectDefDO.builder()
                .objectCode("project_plan_approval")
                .enableProcess(true)
                .defaultProcessKey("custom_plan_flow")
                .build());

        boolean result = projectApplicationProcessConfigService.matchesPlanApprovalProcessKey("custom_plan_flow");

        assertTrue(result);
    }

    @Test
    void testGetMaterialRequisitionProcessKey_configuredKeyOverridesDefaultKey() {
        when(objectDefMapper.selectByObjectCode(eq("project_material_requisition")))
                .thenReturn(ProjectObjectDefDO.builder()
                        .objectCode("project_material_requisition")
                        .enableProcess(true)
                        .defaultProcessKey("custom_material_flow")
                        .build());

        String result = projectApplicationProcessConfigService.getMaterialRequisitionProcessKey();

        assertEquals("custom_material_flow", result);
    }

    @Test
    void testMatchesMaterialRequisitionProcessKey_configuredKeyMatches() {
        when(objectDefMapper.selectByObjectCode(eq("project_material_requisition")))
                .thenReturn(ProjectObjectDefDO.builder()
                        .objectCode("project_material_requisition")
                        .enableProcess(true)
                        .defaultProcessKey("custom_material_flow")
                        .build());

        boolean result = projectApplicationProcessConfigService
                .matchesMaterialRequisitionProcessKey("custom_material_flow");

        assertTrue(result);
    }

    @Test
    void testResolveProcessKey_disabled() {
        when(objectDefMapper.selectByObjectCode(eq("project_cost_apply"))).thenReturn(ProjectObjectDefDO.builder()
                .objectCode("project_cost_apply")
                .enableProcess(false)
                .defaultProcessKey("custom_cost_flow")
                .build());

        assertServiceException(() -> projectApplicationProcessConfigService.getCostApplyProcessKey(),
                PROCESS_CONFIG_DISABLED);
    }

    @Test
    void testResolveProcessKey_enabledButKeyEmpty() {
        when(objectDefMapper.selectByObjectCode(eq("project_cost_apply"))).thenReturn(ProjectObjectDefDO.builder()
                .objectCode("project_cost_apply")
                .enableProcess(true)
                .defaultProcessKey(" ")
                .build());

        assertServiceException(() -> projectApplicationProcessConfigService.getCostApplyProcessKey(),
                PROCESS_CONFIG_KEY_EMPTY);
    }

}
