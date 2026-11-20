-- PH2-097 / PH2-098 / PH2-099：供已完成二期结构升级的 MySQL 8.4 业务库使用。
-- 先备份、暂停业务写入并选中目标业务库，再通过 MySQL 批处理客户端执行。勿使用 --force。
-- 仅修改所列结构。批准启用的新字段由应用写入，历史业务数据保持原值。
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

DROP PROCEDURE IF EXISTS project_phase2_production_increment_20261120;
DELIMITER $$
CREATE PROCEDURE project_phase2_production_increment_20261120()
BEGIN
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
DELIMITER ;
CALL project_phase2_production_increment_20261120();
DROP PROCEDURE project_phase2_production_increment_20261120;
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
