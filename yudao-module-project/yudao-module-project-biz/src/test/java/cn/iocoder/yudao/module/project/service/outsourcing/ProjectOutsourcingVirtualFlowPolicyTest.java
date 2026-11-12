package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingVirtualFlowPolicy;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProjectOutsourcingVirtualFlowPolicyTest {
    @Test void historicalOrdersRejectWritesEvenWhenTheirTypeIsRepair() {
        for (String type : new String[]{"REPAIR", "PROCESSING"}) {
            ProjectOutsourcingOrderDO order = ProjectOutsourcingOrderDO.builder().id(1L).orderType(type).build();
            ServiceException error = assertThrows(ServiceException.class, () -> ProjectOutsourcingVirtualFlowPolicy.requireWritable(order));
            assertTrue(error.getMessage().contains("历史外协单据只读"));
        }
    }
    @Test void onlyExplicitNewRepairOrdersAllowWrites() {
        assertDoesNotThrow(() -> ProjectOutsourcingVirtualFlowPolicy.requireWritable(
            ProjectOutsourcingOrderDO.builder().id(2L).virtualFlow(true).orderType("REPAIR").build()));
        assertThrows(ServiceException.class, () -> ProjectOutsourcingVirtualFlowPolicy.requireWritable(
            ProjectOutsourcingOrderDO.builder().id(3L).virtualFlow(true).orderType("PROCESSING").build()));
    }
}
