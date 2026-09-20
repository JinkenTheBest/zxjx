-- MAT-186：采购入库不计项目成本（含历史）。先更新后端并暂停业务写入，再正式执行。
-- 只逻辑删除采购来源成本流水，原始金额/来源保留；不改采购单、库存或其它成本流水。
-- 默认仅预览。正式执行：CALL project_purchase_cost_exclusion_20260917(166, TRUE);
-- tenant_id必须显式指定；每个需调整租户分别预览/执行。失败回滚，重复执行无额外扣减。
DELIMITER $$
DROP PROCEDURE IF EXISTS project_purchase_cost_exclusion_20260917$$
CREATE PROCEDURE project_purchase_cost_exclusion_20260917(IN p_tenant_id BIGINT, IN p_apply BOOLEAN)
BEGIN
    DECLARE v_rows BIGINT DEFAULT 0;
    DECLARE v_changed BIGINT DEFAULT 0;
    DECLARE v_projects BIGINT DEFAULT 0;
    DECLARE v_invalid BIGINT DEFAULT 0;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        DROP TEMPORARY TABLE IF EXISTS mat186_projects;
        RESIGNAL;
    END;

    IF p_tenant_id IS NULL OR p_tenant_id < 0 OR p_apply IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'MAT-186 requires explicit tenant_id and apply flag';
    END IF;

    START TRANSACTION;
    DROP TEMPORARY TABLE IF EXISTS mat186_projects;
    CREATE TEMPORARY TABLE mat186_projects (
        tenant_id BIGINT NOT NULL, project_id BIGINT NOT NULL,
        PRIMARY KEY (tenant_id, project_id)
    ) ENGINE=InnoDB;
    INSERT INTO mat186_projects
    SELECT DISTINCT tenant_id, project_id FROM project_cost_ledger
    WHERE tenant_id = p_tenant_id AND deleted = b'0'
      AND source_type IN ('project_purchase_inbound', 'project_purchase_inbound_reverse');
    SELECT COUNT(*) INTO v_projects FROM mat186_projects;

    SELECT COUNT(*) INTO v_invalid FROM project_cost_ledger l
    LEFT JOIN project_base p ON p.id = l.project_id AND p.tenant_id = l.tenant_id
    WHERE l.tenant_id = p_tenant_id AND l.deleted = b'0'
      AND l.source_type IN ('project_purchase_inbound', 'project_purchase_inbound_reverse')
      AND (p.id IS NULL OR l.cost_type <> 'purchase');
    IF v_invalid <> 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'MAT-186 found missing projects or unexpected cost type';
    END IF;

    -- 锁住受影响项目；与正常成本/回款更新共用项目行锁。
    SELECT p.id AS locked_project_id FROM project_base p
    INNER JOIN mat186_projects a ON a.project_id = p.id AND a.tenant_id = p.tenant_id
    ORDER BY p.id FOR UPDATE;

    SELECT COUNT(*) INTO v_rows FROM project_cost_ledger
    WHERE tenant_id = p_tenant_id AND deleted = b'0'
      AND source_type IN ('project_purchase_inbound', 'project_purchase_inbound_reverse');
    SELECT p.tenant_id, p.id AS project_id, p.project_name, p.total_cost_amount AS old_total_cost,
           COALESCE(SUM(l.amount), 0) AS excluded_purchase_amount
    FROM project_base p INNER JOIN mat186_projects a ON a.project_id = p.id AND a.tenant_id = p.tenant_id
    LEFT JOIN project_cost_ledger l ON l.project_id = p.id AND l.tenant_id = p.tenant_id AND l.deleted = b'0'
      AND l.source_type IN ('project_purchase_inbound', 'project_purchase_inbound_reverse')
    GROUP BY p.tenant_id, p.id, p.project_name, p.total_cost_amount;

    IF p_apply THEN
        UPDATE project_cost_ledger l
        INNER JOIN mat186_projects a ON a.project_id = l.project_id AND a.tenant_id = l.tenant_id
        SET l.deleted = b'1', l.updater = 'MAT-186', l.update_time = CURRENT_TIMESTAMP
        WHERE l.deleted = b'0'
          AND l.source_type IN ('project_purchase_inbound', 'project_purchase_inbound_reverse');
        SET v_changed = ROW_COUNT();
        IF v_changed <> v_rows THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'MAT-186 affected ledger count changed; rollback';
        END IF;

        UPDATE project_base p
        INNER JOIN mat186_projects a ON a.project_id = p.id AND a.tenant_id = p.tenant_id
        SET p.total_cost_amount = (SELECT COALESCE(SUM(l.amount), 0) FROM project_cost_ledger l
                                  WHERE l.project_id = p.id AND l.tenant_id = p.tenant_id AND l.deleted = b'0'),
            p.updater = 'MAT-186', p.update_time = CURRENT_TIMESTAMP;
        UPDATE project_base p
        INNER JOIN mat186_projects a ON a.project_id = p.id AND a.tenant_id = p.tenant_id
        SET p.profit_amount = COALESCE(p.received_amount, 0) - p.total_cost_amount,
            p.profit_rate = CASE WHEN COALESCE(p.received_amount, 0) <= 0 THEN 0
                           ELSE ROUND((p.received_amount - p.total_cost_amount) / p.received_amount, 4) END;
        COMMIT;
    ELSE
        ROLLBACK;
    END IF;
    SELECT p_tenant_id AS tenant_id, p_apply AS applied, v_rows AS matched_ledger_rows,
           v_changed AS changed_ledger_rows, v_projects AS affected_projects;
    DROP TEMPORARY TABLE mat186_projects;
END$$
DELIMITER ;

-- 先执行只读预览，核对本租户范围；改为TRUE前应备份并暂停业务写入。
CALL project_purchase_cost_exclusion_20260917(166, FALSE);
