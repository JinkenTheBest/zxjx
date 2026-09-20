package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.module.bpm.framework.flowable.core.enums.BpmTaskCandidateStrategyEnum;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.util.BpmnModelUtils;
import org.flowable.bpmn.model.BpmnModel;
import org.flowable.bpmn.model.ExclusiveGateway;
import org.flowable.bpmn.model.FlowElement;
import org.flowable.bpmn.model.SequenceFlow;
import org.flowable.bpmn.model.UserTask;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;

import static java.util.stream.Collectors.toMap;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectApprovalBpmnResourceTest {

    private static final String PROD_ADMIN_ROLE = "__PROJECT_ROLE_PROJECT_PROD_ADMIN__";
    private static final String PURCHASE_ROLE = "__PROJECT_ROLE_PROJECT_PURCHASE__";
    private static final String FINANCE_ROLE = "__PROJECT_ROLE_PROJECT_FINANCE__";

    private final Path repoRoot = findRepoRoot();

    @Test
    void shouldDefineCostApplyApprovalRoute() {
        BpmnModel model = readBpmn("project_cost_apply.bpmn20.xml");

        assertEquals("project_cost_apply", model.getMainProcess().getId());
        assertDeptLeaderTask(model, "cost_dept_manager");
        assertRoleTask(model, "cost_prod_admin", PROD_ADMIN_ROLE);
        assertRoleTask(model, "cost_finance", FINANCE_ROLE);
        assertSequence(model, "cost_dept_manager", "cost_prod_admin");
        assertSequence(model, "cost_prod_admin", "cost_finance");
    }

    @Test
    void shouldDefineMaterialRequisitionApprovalRoute() {
        BpmnModel model = readBpmn("project_material_requisition.bpmn20.xml");

        assertEquals("project_material_requisition", model.getMainProcess().getId());
        assertDeptLeaderTask(model, "material_dept_manager");
        assertRoleTask(model, "material_prod_admin", PROD_ADMIN_ROLE);
        assertRoleTask(model, "material_purchase", PURCHASE_ROLE);
        assertSequence(model, "material_dept_manager", "material_prod_admin");
        assertSequence(model, "material_prod_admin", "material_purchase");
    }

    @Test
    void shouldDefinePlanTypeBranches() {
        BpmnModel model = readBpmn("project_plan_approval.bpmn20.xml");

        assertEquals("project_plan_approval", model.getMainProcess().getId());
        ExclusiveGateway gateway = element(model, "plan_type_gateway", ExclusiveGateway.class);
        Map<String, SequenceFlow> branches = gateway.getOutgoingFlows().stream()
                .collect(toMap(SequenceFlow::getTargetRef, Function.identity()));
        assertEquals(4, branches.size());
        assertEquals("${planType == 'material'}", branches.get("plan_purchase").getConditionExpression());
        assertEquals("${planType == 'outsourcing'}", branches.get("plan_outsourcing").getConditionExpression());
        assertEquals("${planType == 'finance' || planType == 'expense'}",
                branches.get("plan_finance").getConditionExpression());
        assertEquals(branches.get("plan_responsible").getId(), gateway.getDefaultFlow());
        assertRoleTask(model, "plan_purchase", PURCHASE_ROLE);
        assertRoleTask(model, "plan_outsourcing", PURCHASE_ROLE);
        assertRoleTask(model, "plan_finance", FINANCE_ROLE);
        assertRoleTask(model, "plan_responsible", PROD_ADMIN_ROLE);
    }

    private void assertDeptLeaderTask(BpmnModel model, String taskId) {
        UserTask task = element(model, taskId, UserTask.class);
        assertEquals(BpmTaskCandidateStrategyEnum.START_USER_DEPT_LEADER.getStrategy(),
                BpmnModelUtils.parseCandidateStrategy(task));
        assertEquals("1", BpmnModelUtils.parseCandidateParam(task));
    }

    private void assertRoleTask(BpmnModel model, String taskId, String roleToken) {
        UserTask task = element(model, taskId, UserTask.class);
        assertEquals(BpmTaskCandidateStrategyEnum.ROLE.getStrategy(),
                BpmnModelUtils.parseCandidateStrategy(task));
        assertEquals(roleToken, BpmnModelUtils.parseCandidateParam(task));
    }

    private void assertSequence(BpmnModel model, String sourceId, String targetId) {
        UserTask source = element(model, sourceId, UserTask.class);
        assertTrue(source.getOutgoingFlows().stream().anyMatch(flow -> targetId.equals(flow.getTargetRef())),
                () -> "Missing sequence " + sourceId + " -> " + targetId);
    }

    private <T extends FlowElement> T element(BpmnModel model, String id, Class<T> type) {
        FlowElement element = model.getMainProcess().getFlowElement(id, true);
        assertNotNull(element, () -> "Missing BPMN element " + id);
        assertTrue(type.isInstance(element), () -> "Unexpected type for BPMN element " + id);
        return type.cast(element);
    }

    private BpmnModel readBpmn(String fileName) {
        Path path = repoRoot.resolve("docs/bpmn").resolve(fileName);
        assertTrue(Files.isRegularFile(path), () -> "Missing BPMN resource " + path);
        try {
            BpmnModel model = BpmnModelUtils.getBpmnModel(Files.readAllBytes(path));
            assertNotNull(model, () -> "Invalid BPMN resource " + path);
            return model;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read " + path, ex);
        }
    }

    private static Path findRepoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (Path path : Arrays.asList(current, current.getParent(), current.getParent().getParent())) {
            if (path != null && Files.exists(path.resolve("db/seed.sql"))) {
                return path;
            }
        }
        throw new IllegalStateException("Cannot locate repository root from " + current);
    }

}
