-- PH2-087：本机共享库须完整备份并获授权后执行。仅扩三列，不改旧业务值。
-- MySQL 8；DDL隐式提交，失败停止，禁止 --force 或自动降精度回滚。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_087_purchase_precision;
DELIMITER $$
CREATE PROCEDURE ph2_087_purchase_precision()
BEGIN
    DECLARE v_lock INT DEFAULT 0;
    DECLARE v_prepared BOOLEAN DEFAULT FALSE;
    DECLARE v_plan_comment TEXT;
    DECLARE v_price_comment TEXT;
    DECLARE v_amount_comment TEXT;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        IF v_prepared THEN DEALLOCATE PREPARE precision_stmt; END IF;
        IF v_lock=1 THEN DO RELEASE_LOCK('ph2_087_purchase_precision'); END IF;
        RESIGNAL;
    END;
    SELECT GET_LOCK('ph2_087_purchase_precision',0) INTO v_lock;
    IF v_lock IS NULL OR v_lock<>1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='采购精度迁移失败：已有迁移执行中';
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME IN('project_plan_purchase_item','project_purchase_inbound_item')
        AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')<>2 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='采购精度迁移失败：来源表缺失或引擎不符';
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND EXTRA='' AND COLUMN_DEFAULT IS NULL AND (
          (TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='unit_price'
            AND IS_NULLABLE='YES' AND COLUMN_TYPE IN('decimal(18,2)','decimal(24,8)'))
          OR (TABLE_NAME='project_purchase_inbound_item' AND IS_NULLABLE='NO' AND (
            (COLUMN_NAME='unit_price' AND COLUMN_TYPE IN('decimal(18,2)','decimal(24,8)'))
            OR (COLUMN_NAME='amount' AND COLUMN_TYPE IN('decimal(18,2)','decimal(42,12)'))))))<>3 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='采购精度迁移失败：字段属性与预期不符';
    END IF;
    SELECT COLUMN_COMMENT INTO v_plan_comment FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='unit_price';
    SELECT COLUMN_COMMENT INTO v_price_comment FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_purchase_inbound_item' AND COLUMN_NAME='unit_price';
    SELECT COLUMN_COMMENT INTO v_amount_comment FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_purchase_inbound_item' AND COLUMN_NAME='amount';
    IF EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='unit_price' AND COLUMN_TYPE='decimal(18,2)') THEN
        SET @precision_sql=CONCAT('ALTER TABLE project_plan_purchase_item MODIFY unit_price DECIMAL(24,8) NULL DEFAULT NULL COMMENT ',QUOTE(v_plan_comment));
        PREPARE precision_stmt FROM @precision_sql;
        SET v_prepared=TRUE;
        EXECUTE precision_stmt;
        DEALLOCATE PREPARE precision_stmt;
        SET v_prepared=FALSE;
    END IF;
    IF EXISTS(SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_purchase_inbound_item' AND COLUMN_NAME IN('unit_price','amount') AND COLUMN_TYPE='decimal(18,2)') THEN
        SET @precision_sql=CONCAT('ALTER TABLE project_purchase_inbound_item MODIFY unit_price DECIMAL(24,8) NOT NULL COMMENT ',QUOTE(v_price_comment),
            ', MODIFY amount DECIMAL(42,12) NOT NULL COMMENT ',QUOTE(v_amount_comment));
        PREPARE precision_stmt FROM @precision_sql;
        SET v_prepared=TRUE;
        EXECUTE precision_stmt;
        DEALLOCATE PREPARE precision_stmt;
        SET v_prepared=FALSE;
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND (
        (TABLE_NAME IN('project_plan_purchase_item','project_purchase_inbound_item') AND COLUMN_NAME='unit_price' AND COLUMN_TYPE='decimal(24,8)')
        OR (TABLE_NAME='project_purchase_inbound_item' AND COLUMN_NAME='amount' AND COLUMN_TYPE='decimal(42,12)')))<>3 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='采购精度迁移失败：目标精度核验失败';
    END IF;
    DO RELEASE_LOCK('ph2_087_purchase_precision');
END$$
DELIMITER ;
CALL ph2_087_purchase_precision();
DROP PROCEDURE ph2_087_purchase_precision;
SELECT '采购精度迁移完成：单价8位、入库计算金额12位，旧业务值未改写' AS result;
