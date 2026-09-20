package cn.iocoder.yudao.module.project.service.lifecycle;

import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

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
