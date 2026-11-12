package cn.iocoder.yudao.module.project.domain.cost;

/** 统一项目实际成本口径；原始流水仍保留用于追溯。 */
public final class ProjectActualCostPolicy {
    private ProjectActualCostPolicy() { }

    public static boolean includes(String source, String costType) {
        if ("project_purchase_inbound".equals(source) || "project_purchase_inbound_reverse".equals(source)
                || "work_report".equals(source)) return false;
        return !("outsourcing_loss".equals(costType)
                && ("outsourcing_reconciliation".equals(source) || "outsourcing_reconciliation_reverse".equals(source)));
    }

    public static String costType(String source, String costType) {
        return "rework_record".equals(source) && "rework".equals(costType) ? "labor" : costType;
    }
}
