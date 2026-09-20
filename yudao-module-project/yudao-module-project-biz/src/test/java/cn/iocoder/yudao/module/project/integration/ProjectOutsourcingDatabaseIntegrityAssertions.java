package cn.iocoder.yudao.module.project.integration;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class ProjectOutsourcingDatabaseIntegrityAssertions {

    private ProjectOutsourcingDatabaseIntegrityAssertions() {
    }

    static void assertDatabaseIntegrity(JdbcTemplate jdbc, Long tenantId) {
        assertNoOrphans(jdbc, tenantId);
    }

    static void assertNoOrphans(JdbcTemplate jdbc, Long tenantId) {
        List<String> queries = Arrays.asList(
                "SELECT COUNT(*) FROM project_outsourcing_order_item i "
                        + "LEFT JOIN project_outsourcing_order h ON h.id=i.order_id AND h.tenant_id=i.tenant_id "
                        + "WHERE i.tenant_id=? AND h.id IS NULL",
                "SELECT COUNT(*) FROM project_outsourcing_order_item i "
                        + "LEFT JOIN project_outsourcing_order_item source ON source.id=i.return_of_item_id "
                        + "AND source.tenant_id=i.tenant_id AND source.order_id=i.order_id "
                        + "WHERE i.tenant_id=? AND i.return_of_item_id IS NOT NULL AND source.id IS NULL",
                "SELECT COUNT(*) FROM project_outsourcing_issue h "
                        + "LEFT JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id "
                        + "WHERE h.tenant_id=? AND o.id IS NULL",
                "SELECT COUNT(*) FROM project_outsourcing_issue_item i "
                        + "LEFT JOIN project_outsourcing_issue h ON h.id=i.issue_id AND h.tenant_id=i.tenant_id "
                        + "LEFT JOIN project_outsourcing_order_item oi ON oi.id=i.order_item_id "
                        + "AND oi.tenant_id=i.tenant_id AND oi.order_id=h.order_id "
                        + "WHERE i.tenant_id=? AND (h.id IS NULL OR oi.id IS NULL)",
                "SELECT COUNT(*) FROM project_outsourcing_issue_item i "
                        + "LEFT JOIN project_stock_ledger source ON source.id=i.source_stock_ledger_id "
                        + "AND source.tenant_id=i.tenant_id AND source.biz_type='OUTSOURCING_ISSUE' "
                        + "AND source.biz_id=i.issue_id AND source.idempotency_key="
                        + "CONCAT('OSI:',i.issue_id,':',i.id,':SRC:P') "
                        + "LEFT JOIN project_stock_ledger target ON target.id=i.target_stock_ledger_id "
                        + "AND target.tenant_id=i.tenant_id AND target.biz_type='OUTSOURCING_ISSUE' "
                        + "AND target.biz_id=i.issue_id AND target.idempotency_key="
                        + "CONCAT('OSI:',i.issue_id,':',i.id,':TGT:P') "
                        + "WHERE i.tenant_id=? AND ((i.source_stock_ledger_id IS NOT NULL AND source.id IS NULL) "
                        + "OR (i.target_stock_ledger_id IS NOT NULL AND target.id IS NULL))",
                "SELECT COUNT(*) FROM project_outsourcing_issue_item i "
                        + "INNER JOIN project_outsourcing_issue h ON h.id=i.issue_id AND h.tenant_id=i.tenant_id "
                        + "WHERE i.tenant_id=? AND h.status IN ('CONFIRMED','REVERSED') "
                        + "AND (i.source_stock_ledger_id IS NULL OR i.target_stock_ledger_id IS NULL)",
                "SELECT COUNT(*) FROM project_outsourcing_receipt h "
                        + "LEFT JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id "
                        + "WHERE h.tenant_id=? AND o.id IS NULL",
                "SELECT COUNT(*) FROM project_outsourcing_receipt_item i "
                        + "LEFT JOIN project_outsourcing_receipt h ON h.id=i.receipt_id AND h.tenant_id=i.tenant_id "
                        + "LEFT JOIN project_outsourcing_order_item oi ON oi.id=i.order_item_id "
                        + "AND oi.tenant_id=i.tenant_id AND oi.order_id=h.order_id "
                        + "WHERE i.tenant_id=? AND (h.id IS NULL OR oi.id IS NULL)",
                "SELECT COUNT(*) FROM project_outsourcing_receipt_item i "
                        + "LEFT JOIN project_stock_ledger source ON source.id=i.source_stock_ledger_id "
                        + "AND source.tenant_id=i.tenant_id AND source.biz_type='OUTSOURCING_RECEIPT' "
                        + "AND source.biz_id=i.receipt_id AND source.idempotency_key="
                        + "CONCAT('OSR:',i.receipt_id,':',i.id,':SRC:P') "
                        + "LEFT JOIN project_stock_ledger target ON target.id=i.target_stock_ledger_id "
                        + "AND target.tenant_id=i.tenant_id AND target.biz_type='OUTSOURCING_RECEIPT' "
                        + "AND target.biz_id=i.receipt_id AND target.idempotency_key="
                        + "CONCAT('OSR:',i.receipt_id,':',i.id,':TGT:P') "
                        + "WHERE i.tenant_id=? AND ((i.source_stock_ledger_id IS NOT NULL AND source.id IS NULL) "
                        + "OR (i.target_stock_ledger_id IS NOT NULL AND target.id IS NULL))",
                "SELECT COUNT(*) FROM project_outsourcing_receipt_item i "
                        + "INNER JOIN project_outsourcing_receipt h ON h.id=i.receipt_id AND h.tenant_id=i.tenant_id "
                        + "WHERE i.tenant_id=? AND h.status IN ('CONFIRMED','REVERSED') AND "
                        + "((i.item_type IN ('INPUT_CONSUMPTION','UNUSED_INPUT_RETURN','REPAIRED_RETURN') "
                        + "AND i.source_stock_ledger_id IS NULL) "
                        + "OR (i.target_warehouse_code IS NOT NULL AND i.target_stock_ledger_id IS NULL))",
                "SELECT COUNT(*) FROM project_outsourcing_receipt_consumption_mapping m "
                        + "LEFT JOIN project_outsourcing_receipt h ON h.id=m.receipt_id AND h.tenant_id=m.tenant_id "
                        + "LEFT JOIN project_outsourcing_receipt_item ri ON ri.id=m.output_receipt_item_id "
                        + "AND ri.tenant_id=m.tenant_id AND ri.receipt_id=m.receipt_id "
                        + "LEFT JOIN project_outsourcing_issue_item ii ON ii.id=m.source_issue_item_id "
                        + "AND ii.tenant_id=m.tenant_id LEFT JOIN project_outsourcing_issue ih "
                        + "ON ih.id=ii.issue_id AND ih.tenant_id=m.tenant_id AND ih.order_id=h.order_id "
                        + "WHERE m.tenant_id=? AND (h.id IS NULL OR ri.id IS NULL OR ii.id IS NULL OR ih.id IS NULL)",
                "SELECT COUNT(*) FROM project_outsourcing_virtual_outflow_allocation a "
                        + "LEFT JOIN project_outsourcing_issue_item ii ON ii.id=a.source_issue_item_id "
                        + "AND ii.tenant_id=a.tenant_id LEFT JOIN project_outsourcing_issue ih "
                        + "ON ih.id=ii.issue_id AND ih.tenant_id=a.tenant_id LEFT JOIN project_stock_ledger sl "
                        + "ON sl.id=a.source_stock_ledger_id AND sl.tenant_id=a.tenant_id "
                        + "AND sl.biz_type='OUTSOURCING_ISSUE' AND sl.biz_id=ii.issue_id "
                        + "AND sl.idempotency_key=CONCAT('OSI:',ii.issue_id,':',ii.id,':TGT:P') "
                        + "LEFT JOIN project_outsourcing_receipt_item ri ON a.outflow_type='OUTSOURCING_RECEIPT' "
                        + "AND ri.id=a.outflow_item_id AND ri.tenant_id=a.tenant_id "
                        + "LEFT JOIN project_outsourcing_receipt rh ON a.outflow_type='OUTSOURCING_RECEIPT' "
                        + "AND rh.id=a.outflow_id AND rh.tenant_id=a.tenant_id AND ri.receipt_id=rh.id "
                        + "AND rh.order_id=ih.order_id "
                        + "LEFT JOIN project_outsourcing_reconciliation_loss rl "
                        + "ON a.outflow_type='OUTSOURCING_RECONCILIATION' AND rl.id=a.outflow_item_id "
                        + "AND rl.tenant_id=a.tenant_id LEFT JOIN project_outsourcing_reconciliation rc "
                        + "ON a.outflow_type='OUTSOURCING_RECONCILIATION' AND rc.id=a.outflow_id "
                        + "AND rc.tenant_id=a.tenant_id AND rl.reconciliation_id=rc.id AND rc.order_id=ih.order_id "
                        + "WHERE a.tenant_id=? AND (ii.id IS NULL OR ih.id IS NULL OR sl.id IS NULL "
                        + "OR (a.outflow_type='OUTSOURCING_RECEIPT' AND (ri.id IS NULL OR rh.id IS NULL)) "
                        + "OR (a.outflow_type='OUTSOURCING_RECONCILIATION' AND (rl.id IS NULL OR rc.id IS NULL)))",
                "SELECT COUNT(*) FROM project_outsourcing_output_cost_allocation a "
                        + "LEFT JOIN project_outsourcing_receipt_item ri ON ri.id=a.output_receipt_item_id "
                        + "AND ri.tenant_id=a.tenant_id LEFT JOIN project_outsourcing_virtual_outflow_allocation va "
                        + "ON va.id=a.consumption_allocation_id AND va.tenant_id=a.tenant_id "
                        + "AND va.outflow_type='OUTSOURCING_RECEIPT' AND va.outflow_id=ri.receipt_id "
                        + "WHERE a.tenant_id=? AND (ri.id IS NULL OR va.id IS NULL)",
                "SELECT COUNT(*) FROM project_outsourcing_reconciliation h "
                        + "LEFT JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id "
                        + "WHERE h.tenant_id=? AND o.id IS NULL",
                "SELECT COUNT(*) FROM project_outsourcing_reconciliation_charge c "
                        + "LEFT JOIN project_outsourcing_reconciliation h "
                        + "ON h.id=c.reconciliation_id AND h.tenant_id=c.tenant_id "
                        + "WHERE c.tenant_id=? AND h.id IS NULL",
                "SELECT COUNT(*) FROM project_outsourcing_reconciliation_loss c "
                        + "LEFT JOIN project_outsourcing_reconciliation h "
                        + "ON h.id=c.reconciliation_id AND h.tenant_id=c.tenant_id "
                        + "WHERE c.tenant_id=? AND h.id IS NULL",
                "SELECT COUNT(*) FROM project_outsourcing_reconciliation_cancel_snapshot c "
                        + "LEFT JOIN project_outsourcing_reconciliation h "
                        + "ON h.id=c.reconciliation_id AND h.tenant_id=c.tenant_id "
                        + "WHERE c.tenant_id=? AND h.id IS NULL",
                "SELECT COUNT(*) FROM project_outsourcing_reconciliation_loss l "
                        + "LEFT JOIN project_outsourcing_reconciliation h ON h.id=l.reconciliation_id "
                        + "AND h.tenant_id=l.tenant_id LEFT JOIN project_outsourcing_order_item oi "
                        + "ON oi.id=l.order_item_id AND oi.tenant_id=l.tenant_id AND oi.order_id=h.order_id "
                        + "WHERE l.tenant_id=? AND oi.id IS NULL",
                "SELECT COUNT(*) FROM project_outsourcing_reconciliation_charge c "
                        + "LEFT JOIN project_outsourcing_reconciliation h ON h.id=c.reconciliation_id "
                        + "AND h.tenant_id=c.tenant_id LEFT JOIN project_outsourcing_order_item oi "
                        + "ON oi.id=c.order_item_id AND oi.tenant_id=c.tenant_id AND oi.order_id=h.order_id "
                        + "LEFT JOIN project_outsourcing_reconciliation_loss l "
                        + "ON l.id=c.loss_id AND l.tenant_id=c.tenant_id "
                        + "AND l.reconciliation_id=c.reconciliation_id "
                        + "WHERE c.tenant_id=? AND "
                        + "((c.order_item_id IS NOT NULL AND oi.id IS NULL) "
                        + "OR (c.loss_id IS NOT NULL AND l.id IS NULL))",
                "SELECT COUNT(*) FROM project_outsourcing_reconciliation_charge c "
                        + "LEFT JOIN project_outsourcing_reconciliation h ON h.id=c.reconciliation_id "
                        + "AND h.tenant_id=c.tenant_id AND h.deleted=b'0' "
                        + "LEFT JOIN project_outsourcing_order_item oi ON oi.id=c.order_item_id "
                        + "AND oi.tenant_id=c.tenant_id AND oi.deleted=b'0' "
                        + "LEFT JOIN project_outsourcing_reconciliation_loss l ON l.id=c.loss_id "
                        + "AND l.tenant_id=c.tenant_id AND l.reconciliation_id=c.reconciliation_id "
                        + "AND l.deleted=b'0' WHERE c.tenant_id=? AND c.deleted=b'0' "
                        + "AND (h.id IS NULL OR (c.order_item_id IS NOT NULL AND oi.id IS NULL) "
                        + "OR (c.loss_id IS NOT NULL AND l.id IS NULL))",
                "SELECT COUNT(*) FROM project_outsourcing_reconciliation_charge c "
                        + "WHERE c.tenant_id=? AND ((c.charge_type='SERVICE_FEE' "
                        + "AND (c.order_item_id IS NULL OR c.loss_id IS NOT NULL)) "
                        + "OR (c.charge_type='LOSS_DEDUCTION' "
                        + "AND (c.order_item_id IS NOT NULL OR c.loss_id IS NULL)) "
                        + "OR (c.charge_type='OTHER_ADJUSTMENT' "
                        + "AND (c.order_item_id IS NOT NULL OR c.loss_id IS NOT NULL)) "
                        + "OR c.charge_type NOT IN ('SERVICE_FEE','LOSS_DEDUCTION','OTHER_ADJUSTMENT'))",
                "SELECT COUNT(*) FROM (SELECT l.id FROM project_outsourcing_reconciliation_loss l "
                        + "INNER JOIN project_outsourcing_reconciliation h ON h.id=l.reconciliation_id "
                        + "AND h.tenant_id=l.tenant_id AND h.deleted=b'0' "
                        + "LEFT JOIN project_outsourcing_reconciliation_charge c ON c.loss_id=l.id "
                        + "AND c.tenant_id=l.tenant_id AND c.reconciliation_id=l.reconciliation_id "
                        + "AND c.charge_type='LOSS_DEDUCTION' AND c.deleted=b'0' WHERE l.tenant_id=? "
                        + "AND l.deleted=b'0' "
                        + "AND h.status IN ('CONFIRMED','REVERSED') AND l.responsibility='VENDOR' "
                        + "GROUP BY l.id,l.amount "
                        + "HAVING COUNT(c.id)<>1 OR NOT (MAX(c.gross_amount)<=>l.amount) "
                        + "OR NOT (MAX(c.net_amount)<=>l.amount) OR NOT (MAX(c.tax_amount)<=>0)) invalid_loss",
                "SELECT COUNT(*) FROM project_outsourcing_reconciliation_charge c "
                        + "INNER JOIN project_outsourcing_reconciliation h ON h.id=c.reconciliation_id "
                        + "AND h.tenant_id=c.tenant_id AND h.deleted=b'0' "
                        + "INNER JOIN project_outsourcing_reconciliation_loss l ON l.id=c.loss_id "
                        + "AND l.tenant_id=c.tenant_id AND l.reconciliation_id=c.reconciliation_id "
                        + "AND l.deleted=b'0' WHERE c.tenant_id=? AND c.deleted=b'0' "
                        + "AND c.charge_type='LOSS_DEDUCTION' "
                        + "AND (h.status NOT IN ('CONFIRMED','REVERSED') OR l.responsibility<>'VENDOR')",
                "SELECT COUNT(*) FROM project_outsourcing_reconciliation_charge c "
                        + "INNER JOIN project_outsourcing_reconciliation h ON h.id=c.reconciliation_id "
                        + "AND h.tenant_id=c.tenant_id INNER JOIN project_outsourcing_order_item oi "
                        + "ON oi.id=c.order_item_id AND oi.tenant_id=c.tenant_id AND oi.order_id=h.order_id "
                        + "WHERE c.tenant_id=? AND c.charge_type='SERVICE_FEE' "
                        + "AND (NOT (c.settlement_basis<=>oi.settlement_basis) "
                        + "OR NOT (c.tax_included_unit_price<=>oi.tax_included_unit_price) "
                        + "OR NOT (c.tax_rate<=>oi.tax_rate))",
                "SELECT COUNT(*) FROM project_outsourcing_reconciliation_cancel_snapshot s "
                        + "LEFT JOIN project_outsourcing_reconciliation h ON h.id=s.reconciliation_id "
                        + "AND h.tenant_id=s.tenant_id LEFT JOIN project_outsourcing_order_item oi "
                        + "ON oi.id=s.order_item_id AND oi.tenant_id=s.tenant_id AND oi.order_id=h.order_id "
                        + "WHERE s.tenant_id=? AND oi.id IS NULL",
                "SELECT COUNT(*) FROM project_stock_ledger r LEFT JOIN project_stock_ledger s "
                        + "ON s.id=r.reverse_source_id AND s.tenant_id=r.tenant_id "
                        + "WHERE r.tenant_id=? AND r.reverse_flag=1 AND (s.id IS NULL OR s.reverse_flag=1)",
                "SELECT COUNT(*) FROM (SELECT reverse_source_id FROM project_stock_ledger "
                        + "WHERE tenant_id=? AND reverse_flag=1 GROUP BY reverse_source_id HAVING COUNT(*)>1) d",
                "SELECT COUNT(*) FROM project_cost_ledger r LEFT JOIN project_cost_ledger s "
                        + "ON s.id=r.reverse_source_id AND s.tenant_id=r.tenant_id "
                        + "WHERE r.tenant_id=? AND r.reverse_flag=1 AND (s.id IS NULL OR s.reverse_flag=1)",
                "SELECT COUNT(*) FROM (SELECT reverse_source_id FROM project_cost_ledger "
                        + "WHERE tenant_id=? AND reverse_flag=1 GROUP BY reverse_source_id HAVING COUNT(*)>1) d",
                "SELECT COUNT(*) FROM project_outsourcing_command_dedup c "
                        + "LEFT JOIN project_outsourcing_vendor v ON c.business_type='OUTSOURCING_VENDOR' "
                        + "AND v.id=c.business_id AND v.tenant_id=c.tenant_id "
                        + "LEFT JOIN project_outsourcing_order o ON c.business_type='OUTSOURCING_ORDER' "
                        + "AND o.id=c.business_id AND o.tenant_id=c.tenant_id "
                        + "LEFT JOIN project_outsourcing_issue i ON c.business_type='OUTSOURCING_ISSUE' "
                        + "AND i.id=c.business_id AND i.tenant_id=c.tenant_id "
                        + "LEFT JOIN project_outsourcing_receipt r ON c.business_type='OUTSOURCING_RECEIPT' "
                        + "AND r.id=c.business_id AND r.tenant_id=c.tenant_id "
                        + "LEFT JOIN project_outsourcing_reconciliation rc "
                        + "ON c.business_type='OUTSOURCING_RECONCILIATION' AND rc.id=c.business_id "
                        + "AND rc.tenant_id=c.tenant_id WHERE c.tenant_id=? AND c.business_id IS NOT NULL AND "
                        + "((c.business_type='OUTSOURCING_VENDOR' AND v.id IS NULL) "
                        + "OR (c.business_type='OUTSOURCING_ORDER' AND o.id IS NULL) "
                        + "OR (c.business_type='OUTSOURCING_ISSUE' AND i.id IS NULL) "
                        + "OR (c.business_type='OUTSOURCING_RECEIPT' AND r.id IS NULL) "
                        + "OR (c.business_type='OUTSOURCING_RECONCILIATION' AND rc.id IS NULL))",
                "SELECT COUNT(*) FROM project_operation_log l "
                        + "LEFT JOIN project_outsourcing_vendor v ON l.object_code='project_outsourcing_vendor' "
                        + "AND v.id=l.biz_id AND v.tenant_id=l.tenant_id "
                        + "LEFT JOIN project_outsourcing_order o ON l.object_code='project_outsourcing_order' "
                        + "AND o.id=l.biz_id AND o.tenant_id=l.tenant_id "
                        + "LEFT JOIN project_outsourcing_issue i ON l.object_code='project_outsourcing_issue' "
                        + "AND i.id=l.biz_id AND i.tenant_id=l.tenant_id "
                        + "LEFT JOIN project_outsourcing_receipt r ON l.object_code='project_outsourcing_receipt' "
                        + "AND r.id=l.biz_id AND r.tenant_id=l.tenant_id "
                        + "LEFT JOIN project_outsourcing_reconciliation rc "
                        + "ON l.object_code='project_outsourcing_reconciliation' AND rc.id=l.biz_id "
                        + "AND rc.tenant_id=l.tenant_id WHERE l.tenant_id=? AND "
                        + "((l.object_code='project_outsourcing_vendor' AND v.id IS NULL) "
                        + "OR (l.object_code='project_outsourcing_order' "
                        + "AND (o.id IS NULL OR NOT (l.project_id <=> o.project_id))) "
                        + "OR (l.object_code='project_outsourcing_issue' "
                        + "AND (i.id IS NULL OR NOT (l.project_id <=> i.project_id))) "
                        + "OR (l.object_code='project_outsourcing_receipt' "
                        + "AND (r.id IS NULL OR NOT (l.project_id <=> r.project_id))) "
                        + "OR (l.object_code='project_outsourcing_reconciliation' "
                        + "AND (rc.id IS NULL OR NOT (l.project_id <=> rc.project_id))))"
        );
        for (String query : queries) {
            assertEquals(0, jdbc.queryForObject(query, Integer.class, tenantId), query);
        }
    }
}
