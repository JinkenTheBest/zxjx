-- PH2-002/030/035: 线上一期仓库引用核对（MySQL 8.4，只读）。
-- 在客户端选中线上业务库，导出全部四组结果。仅汇总租户、旧仓编码、来源和计数，
-- 不输出单据/物料编号、客户/供应商名、库存数量或金额。不得据此自动改写或合并余额。
-- 已确认的一期结构：project_warehouse、逐行仓和外协 virtual_flow 尚未添加。

-- 1. 六类旧物理仓引用；一期外协只取发出来源和返回目标，不取其虚拟方向。
-- 以精确字节聚合编码，以便区分大小写、尾部空格；HEX 用于核对这些差异。
WITH warehouse_refs AS (
    SELECT tenant_id, 'stock_balance' AS ref_source, CAST(warehouse_code AS BINARY) AS code, deleted
    FROM project_stock_balance
    UNION ALL
    SELECT tenant_id, 'stock_ledger', CAST(warehouse_code AS BINARY), deleted
    FROM project_stock_ledger
    UNION ALL
    SELECT tenant_id, 'product_inbound_head', CAST(warehouse_code AS BINARY), deleted
    FROM project_product_inbound
    UNION ALL
    SELECT tenant_id, 'product_outbound_head', CAST(warehouse_code AS BINARY), deleted
    FROM project_product_outbound
    UNION ALL
    SELECT tenant_id, 'outsourcing_issue_source', CAST(source_warehouse_code AS BINARY), deleted
    FROM project_outsourcing_issue_item
    UNION ALL
    SELECT tenant_id, 'outsourcing_receipt_target', CAST(target_warehouse_code AS BINARY), deleted
    FROM project_outsourcing_receipt_item
)
SELECT tenant_id, ref_source, CONVERT(code USING utf8mb4) AS legacy_code, HEX(code) AS legacy_code_hex,
       COUNT(*) AS total_rows, SUM(CASE WHEN deleted = b'0' THEN 1 ELSE 0 END) AS live_rows
FROM warehouse_refs
GROUP BY tenant_id, ref_source, code
ORDER BY tenant_id, ref_source, code;

-- 2. 逐行仓的来源需求；历史明细含已删除记录，父单按同一租户查找。
WITH item_refs AS (
    SELECT i.tenant_id, 'purchase_inbound_item' AS ref_source, p.id AS parent_id, i.deleted
    FROM project_purchase_inbound_item i
    LEFT JOIN project_purchase_inbound p ON p.id = i.inbound_id AND p.tenant_id = i.tenant_id
    UNION ALL
    SELECT i.tenant_id, 'material_requisition_item', p.id, i.deleted
    FROM project_material_requisition_item i
    LEFT JOIN project_material_requisition p ON p.id = i.requisition_id AND p.tenant_id = i.tenant_id
    UNION ALL
    SELECT i.tenant_id, 'product_inbound_item', p.id, i.deleted
    FROM project_product_inbound_item i
    LEFT JOIN project_product_inbound p ON p.id = i.inbound_id AND p.tenant_id = i.tenant_id
    UNION ALL
    SELECT i.tenant_id, 'product_outbound_item', p.id, i.deleted
    FROM project_product_outbound_item i
    LEFT JOIN project_product_outbound p ON p.id = i.outbound_id AND p.tenant_id = i.tenant_id
)
SELECT tenant_id, ref_source, COUNT(*) AS total_items,
       SUM(CASE WHEN deleted = b'0' THEN 1 ELSE 0 END) AS live_items,
       SUM(parent_id IS NULL) AS orphan_or_cross_tenant_items
FROM item_refs
GROUP BY tenant_id, ref_source
ORDER BY tenant_id, ref_source;

-- 3. 库存流水快照编码；不输出 JSON 原文。归档/排除供应商余额节点须单独保留。
WITH snapshot_nodes AS (
    SELECT l.tenant_id,
           CASE WHEN JSON_TYPE(JSON_EXTRACT(j.node, '$.warehouseCode')) = 'STRING'
                AND CHAR_LENGTH(JSON_UNQUOTE(JSON_EXTRACT(j.node, '$.warehouseCode'))) <= 64
                THEN CAST(JSON_UNQUOTE(JSON_EXTRACT(j.node, '$.warehouseCode')) AS BINARY)
           END AS code,
           CASE WHEN COALESCE(JSON_UNQUOTE(JSON_EXTRACT(j.node, '$.archived')), '') IN ('true', '1')
                  OR COALESCE(JSON_UNQUOTE(JSON_EXTRACT(j.node, '$.excludedSupplierBalance')), '') IN ('true', '1')
                THEN 1 ELSE 0 END AS archive_or_excluded,
           CASE WHEN JSON_CONTAINS_PATH(j.node, 'one', '$.warehouseName') = 1
                  AND JSON_TYPE(JSON_EXTRACT(j.node, '$.warehouseName')) NOT IN ('STRING', 'NULL')
                THEN 1 ELSE 0 END AS invalid_name_type
    FROM project_stock_ledger l
    JOIN JSON_TABLE(
        CASE WHEN JSON_VALID(l.scope_changes) THEN
             CASE WHEN JSON_TYPE(l.scope_changes) = 'ARRAY' THEN l.scope_changes ELSE '[]' END
             ELSE '[]' END,
        '$[*]' COLUMNS (node JSON PATH '$')
    ) j ON TRUE
    WHERE l.scope_changes IS NOT NULL
)
SELECT tenant_id, CONVERT(code USING utf8mb4) AS snapshot_code, HEX(code) AS snapshot_code_hex,
       archive_or_excluded, COUNT(*) AS node_count, SUM(invalid_name_type) AS invalid_name_type_nodes
FROM snapshot_nodes
GROUP BY tenant_id, code, archive_or_excluded
ORDER BY tenant_id, code, archive_or_excluded;

-- 4. 必须人工核对的计数（无记录代表该类未发现问题）。
-- 碰撞仅模拟把精确的 default 映射到 WH_MATERIAL，包含已删除余额；
-- 如拟迁其它编码，须针对实际映射重新核对唯一键，不得据此自动合并。
WITH candidate_key_collisions AS (
    SELECT tenant_id
    FROM project_stock_balance
    GROUP BY tenant_id, material_id, project_id,
             CASE WHEN CAST(warehouse_code AS BINARY) = CAST('default' AS BINARY)
                  THEN 'WH_MATERIAL' ELSE warehouse_code END
    HAVING COUNT(*) > 1
       AND SUM(CAST(warehouse_code AS BINARY) = CAST('default' AS BINARY)) > 0
),
balance_totals AS (
    SELECT tenant_id, material_id, SUM(current_qty) AS total_qty, SUM(available_qty) AS total_available
    FROM project_stock_balance
    WHERE deleted = b'0'
    GROUP BY tenant_id, material_id
),
blockers AS (
    SELECT tenant_id, 'default_to_material_balance_key_collision' AS check_name
    FROM candidate_key_collisions
    UNION ALL
    SELECT b.tenant_id, 'live_balance_bad_material_scope_or_quantity'
    FROM project_stock_balance b
    LEFT JOIN project_material m ON m.id = b.material_id AND m.tenant_id = b.tenant_id
    WHERE b.deleted = b'0' AND (m.id IS NULL OR m.deleted <> b'0' OR b.project_id <> 0
      OR b.current_qty < 0 OR b.available_qty < 0 OR b.available_qty > b.current_qty
      OR b.locked_qty <> b.current_qty - b.available_qty)
    UNION ALL
    SELECT m.tenant_id, 'live_material_total_differs_from_balances'
    FROM project_material m
    LEFT JOIN balance_totals b ON b.material_id = m.id AND b.tenant_id = m.tenant_id
    WHERE m.deleted = b'0' AND (m.current_stock <> COALESCE(b.total_qty, 0)
      OR m.available_stock <> COALESCE(b.total_available, 0))
    UNION ALL
    SELECT tenant_id, 'stock_ledger_snapshot_invalid_or_not_array'
    FROM project_stock_ledger
    WHERE scope_changes IS NOT NULL
      AND CASE WHEN JSON_VALID(scope_changes) THEN JSON_TYPE(scope_changes) <> 'ARRAY' ELSE TRUE END
    UNION ALL
    SELECT i.tenant_id, 'outsourcing_issue_without_same_tenant_order'
    FROM project_outsourcing_issue_item i
    LEFT JOIN project_outsourcing_issue h ON h.id = i.issue_id AND h.tenant_id = i.tenant_id
    LEFT JOIN project_outsourcing_order o ON o.id = h.order_id AND o.tenant_id = h.tenant_id
    WHERE o.id IS NULL AND NULLIF(TRIM(i.source_warehouse_code), '') IS NOT NULL
    UNION ALL
    SELECT i.tenant_id, 'outsourcing_receipt_without_same_tenant_order'
    FROM project_outsourcing_receipt_item i
    LEFT JOIN project_outsourcing_receipt h ON h.id = i.receipt_id AND h.tenant_id = i.tenant_id
    LEFT JOIN project_outsourcing_order o ON o.id = h.order_id AND o.tenant_id = h.tenant_id
    WHERE o.id IS NULL AND NULLIF(TRIM(i.target_warehouse_code), '') IS NOT NULL
    UNION ALL
    SELECT tenant_id, 'outsourcing_receipt_missing_target_warehouse_with_stock_ledger'
    FROM project_outsourcing_receipt_item
    WHERE NULLIF(TRIM(target_warehouse_code), '') IS NULL AND target_stock_ledger_id IS NOT NULL
)
SELECT tenant_id, check_name, COUNT(*) AS blocker_count
FROM blockers
GROUP BY tenant_id, check_name
ORDER BY tenant_id, check_name;
