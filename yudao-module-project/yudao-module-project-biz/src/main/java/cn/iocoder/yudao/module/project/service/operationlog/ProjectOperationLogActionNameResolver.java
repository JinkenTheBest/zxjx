package cn.iocoder.yudao.module.project.service.operationlog;

/** 已有外协服务受控动作的只读中文展示，不修改持久化日志或未知动作名称。 */
public final class ProjectOperationLogActionNameResolver {

    private ProjectOperationLogActionNameResolver() {
    }

    public static String resolve(String actionType, String originalActionName) {
        if (actionType == null) return originalActionName;
        switch (actionType) {
            case "outsourcing_order_create": return "创建外协订单";
            case "outsourcing_order_update": return "更新外协订单";
            case "outsourcing_order_delete": return "删除外协订单";
            case "outsourcing_order_release": return "发布外协订单";
            case "outsourcing_order_cancel": return "取消外协订单";
            case "outsourcing_issue_create": return "创建外协发料单";
            case "outsourcing_issue_update": return "更新外协发料单";
            case "outsourcing_issue_delete": return "删除外协发料单";
            case "outsourcing_issue_confirm": return "确认外协发料单";
            case "outsourcing_issue_reverse": return "冲销外协发料单";
            case "outsourcing_receipt_create": return "创建外协收货单";
            case "outsourcing_receipt_update": return "更新外协收货单";
            case "outsourcing_receipt_delete": return "删除外协收货单";
            case "outsourcing_receipt_confirm": return "确认外协收货单";
            case "outsourcing_receipt_reverse": return "冲销外协收货单";
            case "outsourcing_reconciliation_create": return "创建外协对账单";
            case "outsourcing_reconciliation_update": return "更新外协对账单";
            case "outsourcing_reconciliation_delete": return "删除外协对账单";
            case "outsourcing_reconciliation_confirm": return "确认外协对账单";
            case "outsourcing_reconciliation_reverse": return "冲销外协对账单";
            default: return originalActionName;
        }
    }
}
