-- PH2-099：仅添加新单最终含税应付金额和收货冻结快照，存量单据两列保持 NULL。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_099_outsourcing_final_settlement;
DELIMITER $$
CREATE PROCEDURE ph2_099_outsourcing_final_settlement()
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_outsourcing_reconciliation' AND ENGINE='InnoDB') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协对账迁移失败：缺少外协对账表';
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_outsourcing_reconciliation'
        AND COLUMN_NAME='final_payable_amount'
        AND (COLUMN_TYPE<>'decimal(18,2)' OR IS_NULLABLE<>'YES' OR COLUMN_DEFAULT IS NOT NULL))
       OR EXISTS (SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_outsourcing_reconciliation'
        AND COLUMN_NAME='receipt_snapshot_json'
        AND (DATA_TYPE<>'json' OR IS_NULLABLE<>'YES' OR COLUMN_DEFAULT IS NOT NULL)) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协对账迁移失败：现有最终金额或收货快照列定义冲突';
    END IF;

    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_outsourcing_reconciliation'
        AND COLUMN_NAME='final_payable_amount') THEN
        ALTER TABLE project_outsourcing_reconciliation
            ADD COLUMN final_payable_amount DECIMAL(18,2) NULL COMMENT '新单最终含税应付金额，旧单为空'
            AFTER payable_amount;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_outsourcing_reconciliation'
        AND COLUMN_NAME='receipt_snapshot_json') THEN
        ALTER TABLE project_outsourcing_reconciliation
            ADD COLUMN receipt_snapshot_json JSON NULL COMMENT '确认时冻结的外协收货及返回明细'
            AFTER final_payable_amount;
    END IF;
END$$
DELIMITER ;
CALL ph2_099_outsourcing_final_settlement();
DROP PROCEDURE ph2_099_outsourcing_final_settlement;
