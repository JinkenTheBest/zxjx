-- PH2-036 D：仅扩验收入库来源价额精度；旧数据不改写，MySQL 8，备份并单独授权后执行。
-- DDL隐式提交；禁止mysql --force。失败先核对，不自动回退或降精度。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_036_product_inbound_precision_20261029;
DELIMITER $$
CREATE PROCEDURE ph2_036_product_inbound_precision_20261029()
BEGIN
    DECLARE v_lock INT DEFAULT 0;
    DECLARE v_changed INT DEFAULT 0;
    DECLARE v_prepared BOOLEAN DEFAULT FALSE;
    DECLARE v_price_comment TEXT;
    DECLARE v_amount_comment TEXT;
    DECLARE v_message TEXT;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        GET DIAGNOSTICS CONDITION 1 v_message = MESSAGE_TEXT;
        IF v_prepared THEN DEALLOCATE PREPARE ph2_inbound_precision; END IF;
        IF v_lock = 1 THEN DO RELEASE_LOCK('ph2_036_product_inbound_precision_20261029'); END IF;
        IF v_message LIKE '验收入库精度迁移失败：%' THEN RESIGNAL;
        ELSE
            SET v_message = LEFT(CONCAT('验收入库精度迁移失败：数据库执行异常：',v_message),128);
            RESIGNAL SET MESSAGE_TEXT = v_message;
        END IF;
    END;
    IF DATABASE() IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='验收入库精度迁移失败：未选择数据库';
    END IF;
    SELECT GET_LOCK('ph2_036_product_inbound_precision_20261029',0) INTO v_lock;
    IF v_lock IS NULL OR v_lock<>1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='验收入库精度迁移失败：已有迁移正在执行';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_product_inbound_item' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='验收入库精度迁移失败：验收入库明细基础表不存在或引擎不符';
    END IF;
    -- 两列全部通过后再一次ALTER；不接受中间任意精度、可空、非零默认或生成列。
    IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_product_inbound_item' AND IS_NULLABLE='NO' AND EXTRA=''
        AND COLUMN_DEFAULT IS NOT NULL AND CAST(COLUMN_DEFAULT AS DECIMAL(42,12))=0
        AND ((COLUMN_NAME='unit_price' AND COLUMN_TYPE IN('decimal(18,2)','decimal(24,8)'))
          OR (COLUMN_NAME='amount' AND COLUMN_TYPE IN('decimal(18,2)','decimal(42,12)'))))<>2 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='验收入库精度迁移失败：字段精度或属性不兼容';
    END IF;
    SELECT COLUMN_COMMENT INTO v_price_comment FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_product_inbound_item' AND COLUMN_NAME='unit_price';
    SELECT COLUMN_COMMENT INTO v_amount_comment FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_product_inbound_item' AND COLUMN_NAME='amount';
    IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_product_inbound_item' AND COLUMN_NAME IN('unit_price','amount') AND COLUMN_TYPE='decimal(18,2)') THEN
        SET @ph2_inbound_precision_sql=CONCAT('ALTER TABLE project_product_inbound_item ',
            'MODIFY unit_price DECIMAL(24,8) NOT NULL DEFAULT 0 COMMENT ',QUOTE(v_price_comment),
            ', MODIFY amount DECIMAL(42,12) NOT NULL DEFAULT 0 COMMENT ',QUOTE(v_amount_comment));
        PREPARE ph2_inbound_precision FROM @ph2_inbound_precision_sql;
        SET v_prepared=TRUE;
        EXECUTE ph2_inbound_precision;
        DEALLOCATE PREPARE ph2_inbound_precision;
        SET v_prepared=FALSE;
        SET @ph2_inbound_precision_sql=NULL;
        SET v_changed=1;
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_product_inbound_item'
        AND ((COLUMN_NAME='unit_price' AND COLUMN_TYPE='decimal(24,8)')
          OR (COLUMN_NAME='amount' AND COLUMN_TYPE='decimal(42,12)')))<>2 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='验收入库精度迁移失败：目标精度核验不通过';
    END IF;
    DO RELEASE_LOCK('ph2_036_product_inbound_precision_20261029');
    SELECT v_changed AS altered_tables, 0 AS rewritten_business_rows;
END$$
DELIMITER ;
CALL ph2_036_product_inbound_precision_20261029();
DROP PROCEDURE ph2_036_product_inbound_precision_20261029;
SELECT '验收入库精度迁移完成：来源单价8位、计算金额12位，未改写旧业务数据' AS result;
