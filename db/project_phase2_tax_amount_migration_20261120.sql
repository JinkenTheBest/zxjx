-- PH2-100 项目金额价税与有效金额精度。须在二期基线和 2026-11-20 增量之后执行。
-- 变更金额结构并隐藏供应商旧税率配置。源金额、既有价格版本和历史分录不回填。
DELIMITER $$
DROP PROCEDURE IF EXISTS project_phase2_tax_amount_migration_20261120$$
CREATE PROCEDURE project_phase2_tax_amount_migration_20261120()
BEGIN
    DECLARE v_lock INT DEFAULT 0;
    DECLARE v_old_limit BIGINT UNSIGNED;
    DECLARE v_error VARCHAR(128);
    DECLARE v_table VARCHAR(64) DEFAULT '';
    DECLARE v_clauses LONGTEXT;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        DROP TEMPORARY TABLE IF EXISTS tmp_ph2_100_tax_amount_schema;
        IF v_old_limit IS NOT NULL THEN
            SET SESSION group_concat_max_len = v_old_limit;
        END IF;
        IF v_lock = 1 THEN
            DO RELEASE_LOCK('project_phase2_tax_amount_migration_20261120');
        END IF;
        RESIGNAL;
    END;

    IF DATABASE() IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'PH2-100：请先选择目标业务库';
    END IF;
    SELECT GET_LOCK('project_phase2_tax_amount_migration_20261120', 0) INTO v_lock;
    IF COALESCE(v_lock, 0) <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'PH2-100：价税结构增量正在执行';
    END IF;

    SET v_old_limit = @@session.group_concat_max_len;
    IF v_old_limit < 16384 THEN
        SET SESSION group_concat_max_len = 16384;
    END IF;

    CREATE TEMPORARY TABLE tmp_ph2_100_tax_amount_schema (
        table_name VARCHAR(64) NOT NULL,
        column_name VARCHAR(64) NOT NULL,
        previous_type VARCHAR(32) NULL,
        column_ddl VARCHAR(120) NOT NULL,
        PRIMARY KEY (table_name, column_name)
    );
    INSERT INTO tmp_ph2_100_tax_amount_schema
        (table_name, column_name, previous_type, column_ddl)
    VALUES
    ('project_base', 'tax_rate', NULL, 'DECIMAL(11,8) NOT NULL DEFAULT 0'),
    ('project_base', 'net_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_base', 'total_cost_amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL DEFAULT 0'),
    ('project_base', 'profit_amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL DEFAULT 0'),
    ('project_company_cost', 'tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_company_cost', 'net_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_company_cost', 'amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL'),
    ('project_cost_apply', 'tax_rate', NULL, 'DECIMAL(11,8) NOT NULL DEFAULT 0'),
    ('project_cost_apply', 'net_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_cost_ledger', 'amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL'),
    ('project_cost_revision', 'before_original_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_cost_revision', 'after_original_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_cost_revision', 'before_net_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_cost_revision', 'after_net_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_cost_revision', 'before_tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_cost_revision', 'after_tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_cost_revision', 'before_amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL'),
    ('project_cost_revision', 'after_amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL'),
    ('project_freight', 'effective_total_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_freight_allocation', 'tax_rate', NULL, 'DECIMAL(11,8) NOT NULL DEFAULT 0'),
    ('project_freight_allocation', 'net_allocated_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_material', 'tax_rate', NULL, 'DECIMAL(11,8) NOT NULL DEFAULT 0'),
    ('project_material', 'net_reference_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_monthly_expense', 'tax_rate', NULL, 'DECIMAL(11,8) NOT NULL DEFAULT 0'),
    ('project_monthly_expense', 'net_total_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_monthly_expense_allocation', 'basis', 'decimal(38,2)', 'DECIMAL(44,8) NOT NULL'),
    ('project_monthly_expense_allocation', 'rounded_amount', 'decimal(38,2)', 'DECIMAL(44,8) NOT NULL'),
    ('project_monthly_expense_allocation', 'tail_adjustment', 'decimal(38,2)', 'DECIMAL(44,8) NOT NULL'),
    ('project_monthly_expense_allocation', 'amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL'),
    ('project_monthly_expense_group', 'confirmed_total_amount', 'decimal(38,2)', 'DECIMAL(44,8) NOT NULL DEFAULT 0'),
    ('project_monthly_expense_group', 'total_basis', 'decimal(38,2)', 'DECIMAL(44,8) NOT NULL DEFAULT 0'),
    ('project_monthly_expense_group', 'project_amount', 'decimal(38,2)', 'DECIMAL(44,8) NOT NULL DEFAULT 0'),
    ('project_monthly_expense_group', 'company_amount', 'decimal(38,2)', 'DECIMAL(44,8) NOT NULL DEFAULT 0'),
    ('project_outsourcing_order_item', 'net_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_outsourcing_order_item', 'tax_rate', 'decimal(8,4)', 'DECIMAL(11,8) NOT NULL'),
    ('project_outsourcing_reconciliation', 'final_tax_rate', NULL, 'DECIMAL(11,8) NOT NULL DEFAULT 0'),
    ('project_outsourcing_reconciliation', 'final_net_payable_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_outsourcing_reconciliation', 'service_gross_amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL'),
    ('project_outsourcing_reconciliation', 'service_net_amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL'),
    ('project_outsourcing_reconciliation', 'service_tax_amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL'),
    ('project_outsourcing_reconciliation', 'payable_amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL'),
    ('project_outsourcing_reconciliation_charge', 'tax_rate', 'decimal(8,4)', 'DECIMAL(11,8) NULL'),
    ('project_outsourcing_reconciliation_charge', 'gross_amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL'),
    ('project_outsourcing_reconciliation_charge', 'net_amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL'),
    ('project_outsourcing_reconciliation_charge', 'tax_amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL'),
    ('project_plan_approval', 'tax_rate', NULL, 'DECIMAL(11,8) NOT NULL DEFAULT 0'),
    ('project_plan_approval', 'net_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_plan_approval', 'budget_tax_rate', NULL, 'DECIMAL(11,8) NOT NULL DEFAULT 0'),
    ('project_plan_approval', 'net_budget', NULL, 'DECIMAL(24,8) NULL'),
    ('project_process_labor', 'tax_rate', NULL, 'DECIMAL(11,8) NOT NULL DEFAULT 0'),
    ('project_process_labor', 'net_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_process_labor', 'total_labor_amount', 'decimal(20,2)', 'DECIMAL(26,8) NULL DEFAULT NULL'),
    ('project_process_task', 'tax_rate', NULL, 'DECIMAL(11,8) NOT NULL DEFAULT 0'),
    ('project_process_task', 'net_initial_labor_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_process_template_item', 'tax_rate', NULL, 'DECIMAL(11,8) NOT NULL DEFAULT 0'),
    ('project_process_template_item', 'net_initial_labor_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_product_inbound_item', 'tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_product_inbound_item', 'net_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_product_inbound_item', 'net_amount', NULL, 'DECIMAL(38,8) NULL'),
    ('project_product_outbound_item', 'tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_product_outbound_item', 'net_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_product_outbound_item', 'net_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_repair_labor', 'tax_rate', NULL, 'DECIMAL(11,8) NOT NULL DEFAULT 0'),
    ('project_repair_labor', 'net_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_rework_labor', 'tax_rate', NULL, 'DECIMAL(11,8) NOT NULL DEFAULT 0'),
    ('project_rework_labor', 'net_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_rework_record', 'tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_rework_record', 'net_cost_amount', NULL, 'DECIMAL(24,8) NULL'),
    ('project_rework_record', 'cost_amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL DEFAULT 0'),
    ('project_stock_batch', 'original_tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_stock_batch', 'original_net_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_batch', 'effective_tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_stock_batch', 'effective_net_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_batch', 'effective_gross_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_batch', 'effective_adjustment_id', NULL, 'BIGINT NULL'),
    ('project_stock_batch_consumption', 'tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_stock_batch_consumption', 'net_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_batch_consumption', 'net_amount', NULL, 'DECIMAL(42,12) NULL'),
    ('project_stock_batch_price_revision', 'before_tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_stock_batch_price_revision', 'before_net_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_batch_price_revision', 'before_gross_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_batch_price_revision', 'after_tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_stock_batch_price_revision', 'after_net_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_batch_price_revision', 'after_gross_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_cost_adjustment', 'tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_stock_cost_adjustment', 'net_target_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_cost_adjustment', 'checked_tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_stock_cost_adjustment', 'checked_net_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_cost_adjustment', 'checked_gross_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_cost_adjustment', 'before_tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_stock_cost_adjustment', 'before_net_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_cost_adjustment', 'before_gross_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_cost_impact', 'before_amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL'),
    ('project_stock_cost_impact', 'after_amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL'),
    ('project_stock_cost_impact', 'difference_amount', 'decimal(18,2)', 'DECIMAL(24,8) NOT NULL'),
    ('project_stock_cost_voucher', 'tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_stock_cost_voucher', 'net_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_cost_voucher', 'net_amount', NULL, 'DECIMAL(42,12) NULL'),
    ('project_stock_cost_voucher', 'gross_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_ledger', 'tax_rate', NULL, 'DECIMAL(11,8) NULL'),
    ('project_stock_ledger', 'net_unit_price', NULL, 'DECIMAL(24,8) NULL'),
    ('project_stock_ledger', 'net_amount', NULL, 'DECIMAL(42,12) NULL');

    SELECT MIN(CONCAT('PH2-100：表结构不兼容 ', wanted.table_name, '.', wanted.column_name))
        INTO v_error
    FROM tmp_ph2_100_tax_amount_schema AS wanted
    LEFT JOIN information_schema.TABLES AS tables
        ON tables.TABLE_SCHEMA = DATABASE() AND tables.TABLE_NAME = wanted.table_name
    LEFT JOIN information_schema.COLUMNS AS columns_now
        ON columns_now.TABLE_SCHEMA = DATABASE() AND columns_now.TABLE_NAME = wanted.table_name
        AND columns_now.COLUMN_NAME = wanted.column_name
    WHERE tables.TABLE_NAME IS NULL OR tables.TABLE_TYPE <> 'BASE TABLE' OR tables.ENGINE <> 'InnoDB'
       OR (wanted.previous_type IS NOT NULL AND columns_now.COLUMN_NAME IS NULL)
       OR (columns_now.COLUMN_NAME IS NOT NULL AND (
          (LOWER(columns_now.COLUMN_TYPE) <> LOWER(SUBSTRING_INDEX(wanted.column_ddl, ' ', 1))
           AND (wanted.previous_type IS NULL OR LOWER(columns_now.COLUMN_TYPE) <> wanted.previous_type))
          OR columns_now.IS_NULLABLE <> IF(LOCATE(' NOT NULL', wanted.column_ddl) > 0, 'NO', 'YES')
          OR columns_now.EXTRA <> ''
          OR CASE WHEN LOCATE(' DEFAULT 0', wanted.column_ddl) > 0
                 THEN columns_now.COLUMN_DEFAULT IS NULL OR NOT REGEXP_LIKE(columns_now.COLUMN_DEFAULT, '^0([.]0+)?$')
                 ELSE columns_now.COLUMN_DEFAULT IS NOT NULL END
       ));
    IF v_error IS NOT NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_error;
    END IF;

    change_tables: LOOP
        SELECT MIN(table_name) INTO v_table FROM tmp_ph2_100_tax_amount_schema
        WHERE table_name > v_table;
        IF v_table IS NULL THEN
            LEAVE change_tables;
        END IF;

        SELECT GROUP_CONCAT(CONCAT(
                IF(columns_now.COLUMN_NAME IS NULL, 'ADD COLUMN ', 'MODIFY COLUMN '),
                '`', wanted.column_name, '` ', wanted.column_ddl,
                IF(columns_now.COLUMN_COMMENT IS NULL OR columns_now.COLUMN_COMMENT = '', '',
                   CONCAT(' COMMENT ', CHAR(39),
                          REPLACE(columns_now.COLUMN_COMMENT, CHAR(39), CONCAT(CHAR(39), CHAR(39))), CHAR(39)))
            ) ORDER BY wanted.column_name SEPARATOR ', ')
        INTO v_clauses
        FROM tmp_ph2_100_tax_amount_schema AS wanted
        LEFT JOIN information_schema.COLUMNS AS columns_now
            ON columns_now.TABLE_SCHEMA = DATABASE() AND columns_now.TABLE_NAME = wanted.table_name
            AND columns_now.COLUMN_NAME = wanted.column_name
        WHERE wanted.table_name = v_table
          AND (columns_now.COLUMN_NAME IS NULL OR LOWER(columns_now.COLUMN_TYPE) <>
              LOWER(SUBSTRING_INDEX(wanted.column_ddl, ' ', 1)));

        IF v_clauses IS NOT NULL THEN
            SET @ph2_100_ddl = CONCAT('ALTER TABLE `', v_table, '` ', v_clauses);
            PREPARE ph2_100_stmt FROM @ph2_100_ddl;
            EXECUTE ph2_100_stmt;
            DEALLOCATE PREPARE ph2_100_stmt;
        END IF;
    END LOOP;

    UPDATE project_form_field_def AS field_def
    JOIN project_form_def AS form_def
        ON form_def.id = field_def.form_id AND form_def.tenant_id = field_def.tenant_id
    SET field_def.hidden = 1, field_def.required = 0
    WHERE form_def.form_code = 'project_outsourcing_vendor_create'
      AND field_def.field_code = 'default_tax_rate'
      AND form_def.deleted = b'0' AND field_def.deleted = b'0'
      AND (field_def.hidden <> 1 OR field_def.required <> 0);

    UPDATE project_list_column_def AS column_def
    JOIN project_list_view_def AS view_def
        ON view_def.id = column_def.view_id AND view_def.tenant_id = column_def.tenant_id
    SET column_def.visible = 0
    WHERE view_def.view_code = 'project_outsourcing_vendor_list'
      AND column_def.field_code = 'default_tax_rate'
      AND view_def.deleted = b'0' AND column_def.deleted = b'0'
      AND column_def.visible <> 0;

    DROP TEMPORARY TABLE tmp_ph2_100_tax_amount_schema;
    SET SESSION group_concat_max_len = v_old_limit;
    DO RELEASE_LOCK('project_phase2_tax_amount_migration_20261120');
    SELECT 'PH2-100 项目价税结构增量执行完成' AS result;
END$$
CALL project_phase2_tax_amount_migration_20261120()$$
DROP PROCEDURE project_phase2_tax_amount_migration_20261120$$
DELIMITER ;
