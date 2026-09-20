package cn.iocoder.yudao.module.project.framework.datapermission.rule;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class ProjectResourceDataPermissionRuleTest {

    @Test
    void testOutsourcingOrderUsesProjectDataPermission() {
        ProjectResourceDataPermissionRule rule = new ProjectResourceDataPermissionRule(
                mock(PermissionCommonApi.class));

        assertTrue(rule.getTableNames().contains("project_outsourcing_order"));
        assertTrue(rule.getTableNames().contains("project_outsourcing_issue"));
        assertTrue(rule.getTableNames().contains("project_outsourcing_receipt"));
        assertTrue(rule.getTableNames().contains("project_outsourcing_reconciliation"));
    }

    @Test
    void testOperationLogUsesProjectDataPermission() {
        ProjectResourceDataPermissionRule rule = new ProjectResourceDataPermissionRule(
                mock(PermissionCommonApi.class));

        assertTrue(rule.getTableNames().contains("project_operation_log"));
    }

    @Test
    void testWarrantyCaseUsesProjectDataPermission() {
        ProjectResourceDataPermissionRule rule = new ProjectResourceDataPermissionRule(
                mock(PermissionCommonApi.class));

        assertTrue(rule.getTableNames().contains("project_warranty_case"));
    }

}
