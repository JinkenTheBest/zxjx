-- PH2-063 / PH2-097 / PH2-098 / PH2-099：供已完成二期结构升级的 MySQL 8.4 业务库使用。
-- 若已执行 11-17 增量，只执行本文件。11-17 审批意见及内置角色仍按原发布说明独立处理。
-- 先备份、暂停业务与权限配置写入并选中目标业务库，再通过 MySQL 批处理客户端执行。勿使用 --force。
-- 仅修改所列结构和 H5 验收查看菜单选项。保留历史业务数据和各角色授权。
SET NAMES utf8mb4;
SET SESSION lock_wait_timeout = 15;

-- 会话锁必须先于公共过程创建获取，直到过程清理后再释放。
SET @ph2_20261120_lock_name = SHA2(CONCAT('project_phase2_production_increment_20261120:', DATABASE()), 256);
CREATE TEMPORARY TABLE ph2_20261120_lock_guard (
    acquired TINYINT NOT NULL,
    CONSTRAINT ph2_20261120_migration_already_running CHECK (acquired = 1)
);
INSERT INTO ph2_20261120_lock_guard VALUES (COALESCE(GET_LOCK(@ph2_20261120_lock_name, 0), 0));
DROP TEMPORARY TABLE ph2_20261120_lock_guard;

-- 沿用独立权限增量的锁名，避免两种执行入口同时变更同一菜单。
SET @ph2_063_h5_query_lock = 'project_phase2_h5_acceptance_query_permission_20261120';
CREATE TEMPORARY TABLE ph2_063_h5_query_guard (
    acquired TINYINT NOT NULL,
    CONSTRAINT ph2_063_h5_query_lock_required CHECK (acquired = 1)
);
INSERT INTO ph2_063_h5_query_guard VALUES (COALESCE(GET_LOCK(@ph2_063_h5_query_lock, 0), 0));
DROP TEMPORARY TABLE ph2_063_h5_query_guard;

DROP PROCEDURE IF EXISTS project_phase2_production_increment_20261120;
DROP PROCEDURE IF EXISTS project_phase2_h5_acceptance_query_permission_20261120;
DELIMITER $$
CREATE PROCEDURE project_phase2_production_increment_20261120(IN p_preflight_only BOOLEAN)
migration: BEGIN
    DECLARE v_profit_rate_comment TEXT;

    IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_TYPE = 'BASE TABLE' AND ENGINE = 'InnoDB'
        AND TABLE_NAME IN ('project_plan_approval', 'project_plan_purchase_item', 'project_purchase_inbound_item',
                           'project_base', 'project_outsourcing_reconciliation')) <> 5 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '生产增量预检失败：目标库缺少二期业务表或表引擎不匹配';
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND COLUMN_DEFAULT IS NULL AND EXTRA = '' AND (
            (TABLE_NAME = 'project_plan_purchase_item' AND IS_NULLABLE = 'YES'
                AND ((COLUMN_NAME = 'owner_type' AND COLUMN_TYPE = 'varchar(16)')
                    OR (COLUMN_NAME = 'unit_price' AND COLUMN_TYPE = 'decimal(24,8)')))
            OR (TABLE_NAME = 'project_purchase_inbound_item' AND IS_NULLABLE = 'NO'
                AND ((COLUMN_NAME = 'unit_price' AND COLUMN_TYPE = 'decimal(24,8)')
                    OR (COLUMN_NAME = 'amount' AND COLUMN_TYPE = 'decimal(42,12)')))
        )) <> 4 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '生产增量预检失败：缺少二期采购归属或八位单价结构';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'project_material' AND NON_UNIQUE = 0
        GROUP BY INDEX_NAME HAVING COUNT(*) = 2
        AND SUM(CASE WHEN COLUMN_NAME IN ('material_code', 'tenant_id') AND SUB_PART IS NULL THEN 1 ELSE 0 END) = 2) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '生产增量预检失败：缺少物料编码和租户的唯一键';
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME IN ('project_plan_purchase_item', 'project_purchase_inbound_item')
        AND COLUMN_NAME = 'material_id' AND COLUMN_TYPE = 'bigint'
        AND COLUMN_KEY <> 'PRI' AND COLUMN_DEFAULT IS NULL AND EXTRA = '' AND COLUMN_COMMENT = '') <> 2 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '生产增量预检失败：采购或入库物料列定义不匹配';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'project_base' AND COLUMN_NAME = 'profit_rate'
        AND COLUMN_TYPE IN ('decimal(8,4)', 'decimal(22,4)')
        AND IS_NULLABLE = 'NO' AND COLUMN_DEFAULT = '0.0000' AND EXTRA = '') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '生产增量预检失败：项目毛利率列定义不匹配';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'project_outsourcing_reconciliation' AND COLUMN_NAME = 'payable_amount'
        AND COLUMN_TYPE = 'decimal(18,2)' AND IS_NULLABLE = 'NO') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '生产增量预检失败：外协应付金额列定义不匹配';
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND (
            (TABLE_NAME = 'project_plan_approval' AND COLUMN_NAME = 'manual_material_purchase'
                AND COLUMN_TYPE <> 'bit(1)')
            OR (TABLE_NAME = 'project_plan_purchase_item' AND COLUMN_NAME = 'manual_material'
                AND COLUMN_TYPE <> 'bit(1)')
            OR (TABLE_NAME IN ('project_plan_purchase_item', 'project_purchase_inbound_item')
                AND COLUMN_NAME = 'spec_model' AND COLUMN_TYPE <> 'varchar(200)')
            OR (TABLE_NAME = 'project_outsourcing_reconciliation' AND COLUMN_NAME = 'final_payable_amount'
                AND COLUMN_TYPE <> 'decimal(18,2)')
            OR (TABLE_NAME = 'project_outsourcing_reconciliation' AND COLUMN_NAME = 'receipt_snapshot_json'
                AND DATA_TYPE <> 'json')
        ))
       OR EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND (
            (TABLE_NAME = 'project_plan_approval' AND COLUMN_NAME = 'manual_material_purchase')
            OR (TABLE_NAME = 'project_plan_purchase_item' AND COLUMN_NAME IN ('manual_material', 'spec_model'))
            OR (TABLE_NAME = 'project_purchase_inbound_item' AND COLUMN_NAME = 'spec_model')
            OR (TABLE_NAME = 'project_outsourcing_reconciliation'
                AND COLUMN_NAME IN ('final_payable_amount', 'receipt_snapshot_json'))
        ) AND (IS_NULLABLE <> 'YES' OR COLUMN_DEFAULT IS NOT NULL OR EXTRA <> '')) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '生产增量预检失败：已有新增列与目标定义冲突';
    END IF;

    IF p_preflight_only THEN
        LEAVE migration;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'project_plan_approval' AND COLUMN_NAME = 'manual_material_purchase') THEN
        ALTER TABLE project_plan_approval
            ADD COLUMN manual_material_purchase BIT(1) NULL DEFAULT NULL COMMENT '采购手填模式；旧单为空';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'project_plan_purchase_item' AND COLUMN_NAME = 'manual_material') THEN
        ALTER TABLE project_plan_purchase_item
            ADD COLUMN manual_material BIT(1) NULL DEFAULT NULL COMMENT '采购手填明细；旧行为空';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'project_plan_purchase_item' AND COLUMN_NAME = 'spec_model') THEN
        ALTER TABLE project_plan_purchase_item
            ADD COLUMN spec_model VARCHAR(200) NULL DEFAULT NULL COMMENT '手填采购规格快照';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'project_purchase_inbound_item' AND COLUMN_NAME = 'spec_model') THEN
        ALTER TABLE project_purchase_inbound_item
            ADD COLUMN spec_model VARCHAR(200) NULL DEFAULT NULL COMMENT '入库确认前的手填规格快照';
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'project_plan_purchase_item' AND COLUMN_NAME = 'material_id' AND IS_NULLABLE = 'NO') THEN
        ALTER TABLE project_plan_purchase_item MODIFY COLUMN material_id BIGINT NULL DEFAULT NULL;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'project_purchase_inbound_item' AND COLUMN_NAME = 'material_id' AND IS_NULLABLE = 'NO') THEN
        ALTER TABLE project_purchase_inbound_item MODIFY COLUMN material_id BIGINT NULL DEFAULT NULL;
    END IF;

    IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'project_base' AND COLUMN_NAME = 'profit_rate' AND COLUMN_TYPE = 'decimal(8,4)') THEN
        SELECT COLUMN_COMMENT INTO v_profit_rate_comment FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'project_base' AND COLUMN_NAME = 'profit_rate';
        SET @ph2_20261120_profit_rate_ddl = CONCAT(
            'ALTER TABLE project_base MODIFY COLUMN profit_rate DECIMAL(22,4) NOT NULL DEFAULT 0 COMMENT ',
            IF(FIND_IN_SET('NO_BACKSLASH_ESCAPES', @@SESSION.sql_mode) > 0,
               CONCAT('''', REPLACE(v_profit_rate_comment, '''', ''''''), ''''),
               QUOTE(v_profit_rate_comment))
        );
        PREPARE ph2_20261120_alter_rate FROM @ph2_20261120_profit_rate_ddl;
        EXECUTE ph2_20261120_alter_rate;
        DEALLOCATE PREPARE ph2_20261120_alter_rate;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'project_outsourcing_reconciliation' AND COLUMN_NAME = 'final_payable_amount') THEN
        ALTER TABLE project_outsourcing_reconciliation
            ADD COLUMN final_payable_amount DECIMAL(18,2) NULL COMMENT '新单最终含税应付金额，旧单为空'
            AFTER payable_amount;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = 'project_outsourcing_reconciliation' AND COLUMN_NAME = 'receipt_snapshot_json') THEN
        ALTER TABLE project_outsourcing_reconciliation
            ADD COLUMN receipt_snapshot_json JSON NULL COMMENT '确认时冻结的外协收货及返回明细'
            AFTER final_payable_amount;
    END IF;

END$$

-- 先完成权限段的冲突校验与事务，再执行会逐条提交的业务结构变更。
CREATE PROCEDURE project_phase2_h5_acceptance_query_permission_20261120()
BEGIN
    DECLARE v_project BIGINT DEFAULT NULL;
    DECLARE v_old_query BIGINT DEFAULT NULL;
    DECLARE v_new_menu BIGINT DEFAULT NULL;
    DECLARE v_project_text VARCHAR(20);
    DECLARE v_old_query_text VARCHAR(20);
    DECLARE v_new_menu_text VARCHAR(20);
    DECLARE v_menu_added INT DEFAULT 0;
    DECLARE v_packages_updated INT DEFAULT 0;
    DECLARE v_package_column_type VARCHAR(32) DEFAULT NULL;
    DECLARE v_package_column_limit BIGINT DEFAULT NULL;
    DECLARE v_old_permission VARCHAR(100) DEFAULT 'project:acceptance-application:query';
    DECLARE v_new_permission VARCHAR(100) DEFAULT 'project:acceptance-application:h5-query';
    DECLARE v_new_name VARCHAR(50) DEFAULT 'H5验收申请查看';
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        DO RELEASE_LOCK(@ph2_063_h5_query_lock);
        RESIGNAL;
    END;

    IF (SELECT COUNT(*) FROM information_schema.TABLES
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ('system_menu', 'system_tenant_package')
          AND TABLE_TYPE = 'BASE TABLE' AND ENGINE = 'InnoDB') <> 2
        OR NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
            WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'system_menu' AND COLUMN_NAME = 'id'
              AND DATA_TYPE = 'bigint' AND COLUMN_KEY = 'PRI' AND EXTRA = 'auto_increment') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'H5验收申请权限增量失败：菜单或套餐基础表不兼容';
    END IF;
    SELECT DATA_TYPE, CHARACTER_MAXIMUM_LENGTH INTO v_package_column_type, v_package_column_limit
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'system_tenant_package' AND COLUMN_NAME = 'menu_ids';
    IF v_package_column_type IS NULL
        OR v_package_column_type NOT IN ('varchar', 'text', 'mediumtext', 'longtext', 'json') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'H5验收申请权限增量失败：套餐菜单列结构不兼容';
    END IF;

    START TRANSACTION;
    IF (SELECT COUNT(*) FROM system_menu WHERE path = '/project' AND deleted = b'0') <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'H5验收申请权限增量失败：项目根目录缺失或不唯一';
    END IF;
    SELECT id INTO v_project FROM system_menu
    WHERE CAST(path AS BINARY) = CAST('/project' AS BINARY)
      AND type = 1 AND parent_id = 0 AND CAST(permission AS BINARY) = CAST('' AS BINARY)
      AND status = 0 AND deleted = b'0'
    FOR UPDATE;
    IF v_project IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'H5验收申请权限增量失败：项目根目录停用或含权限，不能挂接';
    END IF;

    IF (SELECT COUNT(*) FROM system_menu
        WHERE CAST(LOWER(TRIM(permission)) AS BINARY) = CAST(v_old_permission AS BINARY)) <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'H5验收申请权限增量失败：原验收申请查询菜单缺失或不唯一';
    END IF;
    SELECT id INTO v_old_query FROM system_menu
    WHERE CAST(permission AS BINARY) = CAST(v_old_permission AS BINARY)
      AND type = 2 AND status = 0 AND deleted = b'0'
    FOR UPDATE;
    IF v_old_query IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'H5验收申请权限增量失败：原验收申请查询菜单状态或类型不符';
    END IF;

    IF (SELECT COUNT(*) FROM system_menu
        WHERE CAST(LOWER(TRIM(permission)) AS BINARY) = CAST(v_new_permission AS BINARY)
           OR CAST(LOWER(TRIM(name)) AS BINARY) = CAST(LOWER(v_new_name) AS BINARY)) > 1
        OR EXISTS (SELECT 1 FROM system_menu
            WHERE (CAST(LOWER(TRIM(permission)) AS BINARY) = CAST(v_new_permission AS BINARY)
                OR CAST(LOWER(TRIM(name)) AS BINARY) = CAST(LOWER(v_new_name) AS BINARY))
              AND (CAST(permission AS BINARY) <> CAST(v_new_permission AS BINARY)
                OR CAST(name AS BINARY) <> CAST(v_new_name AS BINARY)
                OR type <> 3 OR parent_id <> v_project OR status <> 0 OR deleted <> b'0'
                OR COALESCE(path, '') <> '' OR COALESCE(component, '') <> ''
                OR COALESCE(component_name, '') <> '')) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'H5验收申请权限增量失败：已有 H5 权限名称、编码或菜单结构冲突';
    END IF;

    IF EXISTS (SELECT 1 FROM system_tenant_package WHERE status = 0 AND deleted = b'0'
        AND (menu_ids IS NULL OR JSON_VALID(menu_ids) <> 1)) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'H5验收申请权限增量失败：启用套餐的菜单不是有效 JSON';
    END IF;
    IF EXISTS (SELECT 1 FROM system_tenant_package WHERE status = 0 AND deleted = b'0'
        AND JSON_TYPE(menu_ids) <> 'ARRAY') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'H5验收申请权限增量失败：启用套餐的菜单不是 JSON 数组';
    END IF;

    SELECT id INTO v_new_menu FROM system_menu
    WHERE CAST(permission AS BINARY) = CAST(v_new_permission AS BINARY) FOR UPDATE;
    IF v_new_menu IS NULL THEN
        INSERT INTO system_menu
            (name, permission, type, sort, parent_id, path, icon, component, component_name, status,
             visible, keep_alive, always_show, creator, updater, deleted)
        VALUES
            (v_new_name, v_new_permission, 3, 88, v_project, '', '', NULL, NULL, 0,
             b'1', b'1', b'1', 'PH2-063', 'PH2-063', b'0');
        SET v_menu_added = ROW_COUNT();
        SET v_new_menu = LAST_INSERT_ID();
    END IF;

    -- 框架也会把超出 JavaScript 安全范围的 Long 菜单编号保存为 JSON 字符串。
    SET v_project_text = CAST(v_project AS CHAR), v_old_query_text = CAST(v_old_query AS CHAR),
        v_new_menu_text = CAST(v_new_menu AS CHAR);

    -- menu_ids 在现有库为 VARCHAR。按追加后的实际字符数校验，避免非严格模式截断。
    IF v_package_column_type <> 'json' AND EXISTS (
        SELECT 1 FROM system_tenant_package p
        WHERE p.status = 0 AND p.deleted = b'0'
          AND (v_project MEMBER OF (p.menu_ids) OR v_project_text MEMBER OF (p.menu_ids))
          AND (v_old_query MEMBER OF (p.menu_ids) OR v_old_query_text MEMBER OF (p.menu_ids))
          AND NOT (v_new_menu MEMBER OF (p.menu_ids) OR v_new_menu_text MEMBER OF (p.menu_ids))
          AND CHAR_LENGTH(CAST(JSON_ARRAY_APPEND(p.menu_ids, '$', v_new_menu) AS CHAR)) > v_package_column_limit
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'H5验收申请权限增量失败：目标套餐的菜单列容量不足';
    END IF;

    UPDATE system_tenant_package
    SET menu_ids = JSON_ARRAY_APPEND(menu_ids, '$', v_new_menu), updater = 'PH2-063'
    WHERE status = 0 AND deleted = b'0'
      AND (v_project MEMBER OF (menu_ids) OR v_project_text MEMBER OF (menu_ids))
      AND (v_old_query MEMBER OF (menu_ids) OR v_old_query_text MEMBER OF (menu_ids))
      AND NOT (v_new_menu MEMBER OF (menu_ids) OR v_new_menu_text MEMBER OF (menu_ids));
    SET v_packages_updated = ROW_COUNT();

    COMMIT;
    SELECT 'PH2-063 H5验收申请查看权限增量完成' AS result,
           v_new_menu AS menu_id, v_menu_added AS added_menu_permissions, v_packages_updated AS updated_packages;
END$$
DELIMITER ;
CALL project_phase2_production_increment_20261120(TRUE);
CALL project_phase2_h5_acceptance_query_permission_20261120();
CALL project_phase2_production_increment_20261120(FALSE);
DROP PROCEDURE project_phase2_h5_acceptance_query_permission_20261120;
DROP PROCEDURE project_phase2_production_increment_20261120;
DO RELEASE_LOCK(@ph2_063_h5_query_lock);
DO RELEASE_LOCK(@ph2_20261120_lock_name);

SELECT TABLE_NAME, COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE() AND (
    (TABLE_NAME = 'project_plan_approval' AND COLUMN_NAME = 'manual_material_purchase')
    OR (TABLE_NAME = 'project_plan_purchase_item' AND COLUMN_NAME IN ('manual_material', 'spec_model', 'material_id'))
    OR (TABLE_NAME = 'project_purchase_inbound_item' AND COLUMN_NAME IN ('spec_model', 'material_id'))
    OR (TABLE_NAME = 'project_base' AND COLUMN_NAME = 'profit_rate')
    OR (TABLE_NAME = 'project_outsourcing_reconciliation'
        AND COLUMN_NAME IN ('final_payable_amount', 'receipt_snapshot_json'))
)
ORDER BY TABLE_NAME, COLUMN_NAME;
SELECT 'PH2-097/098/099 生产结构增量执行完成' AS result;
SELECT 'PH2-063/097/098/099 生产增量执行完成' AS result;
