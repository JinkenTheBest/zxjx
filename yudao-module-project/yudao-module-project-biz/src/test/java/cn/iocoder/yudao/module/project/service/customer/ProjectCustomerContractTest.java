package cn.iocoder.yudao.module.project.service.customer;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class ProjectCustomerContractTest {
    @Test
    void customerArchiveHasDedicatedTenantEntityAndService() {
        assertDoesNotThrow(() -> Class.forName("cn.iocoder.yudao.module.project.dal.dataobject.customer.ProjectCustomerDO"),
                "PH2-004 客户档案必须提供独立实体");
        assertDoesNotThrow(() -> Class.forName("cn.iocoder.yudao.module.project.service.customer.ProjectCustomerServiceImpl"),
                "PH2-004 客户档案必须提供独立服务");
    }
}
