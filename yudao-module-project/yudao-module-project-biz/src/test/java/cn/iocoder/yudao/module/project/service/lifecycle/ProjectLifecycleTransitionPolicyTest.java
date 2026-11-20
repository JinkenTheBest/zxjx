package cn.iocoder.yudao.module.project.service.lifecycle;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectTypeEnum;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProjectLifecycleTransitionPolicyTest {

    private final ProjectLifecycleTransitionPolicy policy = new ProjectLifecycleTransitionPolicy();

    @Test
    void testValidate_allowsFulfillmentReconciliationEdges() {
        assertAllowed(ProjectMainStatusEnum.PENDING_ACCEPTANCE, ProjectMainStatusEnum.PARTIAL_INBOUND);
        assertAllowed(ProjectMainStatusEnum.PENDING_ACCEPTANCE, ProjectMainStatusEnum.PENDING_OUTBOUND);
        assertAllowed(ProjectMainStatusEnum.PARTIAL_INBOUND, ProjectMainStatusEnum.PENDING_INBOUND);
        assertAllowed(ProjectMainStatusEnum.PENDING_OUTBOUND, ProjectMainStatusEnum.PARTIAL_INBOUND);
        assertAllowed(ProjectMainStatusEnum.PENDING_OUTBOUND, ProjectMainStatusEnum.PENDING_INBOUND);
        assertAllowed(ProjectMainStatusEnum.PENDING_OUTBOUND, ProjectMainStatusEnum.DELIVERED);
        assertAllowed(ProjectMainStatusEnum.PARTIAL_OUTBOUND, ProjectMainStatusEnum.PENDING_OUTBOUND);
        assertAllowed(ProjectMainStatusEnum.DELIVERED, ProjectMainStatusEnum.PARTIAL_OUTBOUND);
        assertAllowed(ProjectMainStatusEnum.DELIVERED, ProjectMainStatusEnum.PENDING_OUTBOUND);
    }

    @Test
    void repairCannotEnterTechnicalOrDispatchStages() {
        ProjectBaseDO project = ProjectBaseDO.builder().projectType("REPAIR").status("opened").build();
        org.junit.jupiter.api.Assertions.assertThrows(
                cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> policy.validate(project, ProjectLifecycleTransitionReqDTO.builder()
                        .targetStatus("technical_preparing").build()));
    }

    @Test
    void repairKeepsAcceptanceReworkAndReinspectionEdges() {
        String[] states = {"producing", "pending_acceptance", "reworking", "pending_acceptance"};
        for (int i = 0; i < states.length - 1; i++) {
            ProjectBaseDO project = ProjectBaseDO.builder().projectType("REPAIR").status(states[i]).build();
            ProjectLifecycleTransitionReqDTO request = ProjectLifecycleTransitionReqDTO.builder()
                    .targetStatus(states[i + 1]).build();
            assertDoesNotThrow(() -> policy.validate(project, request));
        }
    }

    @Test
    void repairCanReconcileLastInboundAfterAnEarlierShipment() {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .projectType(ProjectTypeEnum.REPAIR.getType())
                .status(ProjectMainStatusEnum.PARTIAL_INBOUND.getStatus()).build();
        ProjectLifecycleTransitionReqDTO request = ProjectLifecycleTransitionReqDTO.builder()
                .targetStatus(ProjectMainStatusEnum.PARTIAL_OUTBOUND.getStatus())
                .actionType("product_inbound_reconcile").build();

        assertDoesNotThrow(() -> policy.validate(project, request));
        request.setActionType("product_outbound_reconcile");
        assertThrows(ServiceException.class, () -> policy.validate(project, request));

        project.setProjectType(ProjectTypeEnum.PROCESS.getType());
        request.setActionType("product_inbound_reconcile");
        assertThrows(ServiceException.class, () -> policy.validate(project, request));
    }

    @Test
    void repairCanReconcileAnInboundReversalAfterAnEarlierShipment() {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .projectType(ProjectTypeEnum.REPAIR.getType())
                .status(ProjectMainStatusEnum.PARTIAL_OUTBOUND.getStatus()).build();
        ProjectLifecycleTransitionReqDTO request = ProjectLifecycleTransitionReqDTO.builder()
                .targetStatus(ProjectMainStatusEnum.PARTIAL_INBOUND.getStatus())
                .actionType("product_inbound_reconcile").build();

        assertDoesNotThrow(() -> policy.validate(project, request));
        request.setActionType("product_outbound_reconcile");
        assertThrows(ServiceException.class, () -> policy.validate(project, request));

        project.setProjectType(ProjectTypeEnum.PROCESS.getType());
        request.setActionType("product_inbound_reconcile");
        assertThrows(ServiceException.class, () -> policy.validate(project, request));
    }

    private void assertAllowed(ProjectMainStatusEnum current, ProjectMainStatusEnum target) {
        ProjectBaseDO project = ProjectBaseDO.builder().status(current.getStatus()).build();
        ProjectLifecycleTransitionReqDTO request = ProjectLifecycleTransitionReqDTO.builder()
                .targetStatus(target.getStatus())
                .actionType("fulfillment_reconcile")
                .actionName("履约状态回算")
                .reason("履约状态回算")
                .build();
        assertDoesNotThrow(() -> policy.validate(project, request),
                current.getStatus() + " -> " + target.getStatus());
    }

}
