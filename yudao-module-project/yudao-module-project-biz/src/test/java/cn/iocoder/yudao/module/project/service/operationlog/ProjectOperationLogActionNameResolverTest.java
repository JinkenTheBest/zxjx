package cn.iocoder.yudao.module.project.service.operationlog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ProjectOperationLogActionNameResolverTest {

    @ParameterizedTest
    @CsvSource({
            "outsourcing_order_create, 创建外协订单",
            "outsourcing_order_update, 更新外协订单",
            "outsourcing_order_delete, 删除外协订单",
            "outsourcing_order_release, 发布外协订单",
            "outsourcing_order_cancel, 取消外协订单",
            "outsourcing_issue_create, 创建外协发料单",
            "outsourcing_issue_update, 更新外协发料单",
            "outsourcing_issue_delete, 删除外协发料单",
            "outsourcing_issue_confirm, 确认外协发料单",
            "outsourcing_issue_reverse, 冲销外协发料单",
            "outsourcing_receipt_create, 创建外协收货单",
            "outsourcing_receipt_update, 更新外协收货单",
            "outsourcing_receipt_delete, 删除外协收货单",
            "outsourcing_receipt_confirm, 确认外协收货单",
            "outsourcing_receipt_reverse, 冲销外协收货单",
            "outsourcing_reconciliation_create, 创建外协对账单",
            "outsourcing_reconciliation_update, 更新外协对账单",
            "outsourcing_reconciliation_delete, 删除外协对账单",
            "outsourcing_reconciliation_confirm, 确认外协对账单",
            "outsourcing_reconciliation_reverse, 冲销外协对账单"
    })
    void translatesExactGeneratedActionTypes(String actionType, String expected) {
        assertEquals(expected, ProjectOperationLogActionNameResolver.resolve(actionType, "Generated action name"));
    }

    @Test
    void unknownAndNullActionTypesPreserveRealNamesWithoutGuessing() {
        assertEquals("Manual review", ProjectOperationLogActionNameResolver.resolve("outsourcing_issue_review", "Manual review"));
        assertEquals("原始动作", ProjectOperationLogActionNameResolver.resolve(null, "原始动作"));
        assertNull(ProjectOperationLogActionNameResolver.resolve("unknown", null));
    }
}
