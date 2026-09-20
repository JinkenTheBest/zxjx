-- MAT-115：先停止后端写入，再执行。本脚本保留旧流水数量，备份六个物料及余额、流水。
-- 系统补正把既有档案库存归入默认公共库存，既有分仓净余额只补入总量一次。
DELIMITER $$
DROP PROCEDURE IF EXISTS mat115_add_columns$$
CREATE PROCEDURE mat115_add_columns()
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_stock_ledger' AND column_name='quantity_scope') THEN
        ALTER TABLE project_stock_ledger ADD COLUMN quantity_scope VARCHAR(20) NULL,
            ADD COLUMN total_before_qty DECIMAL(18,4) NULL,
            ADD COLUMN total_after_qty DECIMAL(18,4) NULL,
            ADD COLUMN total_before_available_qty DECIMAL(18,4) NULL,
            ADD COLUMN total_after_available_qty DECIMAL(18,4) NULL,
            ADD COLUMN scope_changes LONGTEXT NULL;
    END IF;
END$$
CALL mat115_add_columns()$$
DROP PROCEDURE mat115_add_columns$$
DELIMITER ;

-- 原子建立只读快照；重复执行时不往已有快照追加任何新行。
CREATE TABLE IF NOT EXISTS mat115_material_before AS SELECT * FROM project_material;
CREATE TABLE IF NOT EXISTS mat115_balance_before AS SELECT * FROM project_stock_balance;
CREATE TABLE IF NOT EXISTS mat115_ledger_before AS SELECT * FROM project_stock_ledger;

DELIMITER $$
DROP PROCEDURE IF EXISTS mat115_reconcile$$
CREATE PROCEDURE mat115_reconcile()
BEGIN
    DECLARE finished INT DEFAULT 0;
    DECLARE material BIGINT;
    DECLARE tenant BIGINT;
    DECLARE old_qty DECIMAL(18,4);
    DECLARE old_available DECIMAL(18,4);
    DECLARE scoped_qty DECIMAL(18,4);
    DECLARE scoped_available DECIMAL(18,4);
    DECLARE material_unit VARCHAR(32);
    DECLARE already_done INT;
    DECLARE applied INT DEFAULT 0;
    DECLARE skipped INT DEFAULT 0;
    DECLARE materials CURSOR FOR SELECT id,tenant_id,COALESCE(current_stock,0),COALESCE(available_stock,0),unit
        FROM project_material WHERE deleted=0 ORDER BY tenant_id,id;
    DECLARE CONTINUE HANDLER FOR NOT FOUND SET finished=1;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    START TRANSACTION;
    IF (SELECT COUNT(*) FROM project_material WHERE deleted=0) <> 6 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='MAT-115 material baseline changed: expected 6, review before applying';
    END IF;
    IF EXISTS(SELECT 1 FROM project_stock_balance WHERE deleted=0
              AND (current_qty<0 OR available_qty<0 OR available_qty>current_qty)) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='MAT-115 invalid warehouse baseline';
    END IF;
    OPEN materials;
    material_loop: LOOP
        FETCH materials INTO material,tenant,old_qty,old_available,material_unit;
        IF finished=1 THEN LEAVE material_loop; END IF;
        SELECT COUNT(*) INTO already_done FROM project_stock_ledger
            WHERE tenant_id=tenant AND idempotency_key=CONCAT('MAT-115:reconcile:',material) AND deleted=0;
        IF already_done>0 THEN
            SET skipped=skipped+1;
            ITERATE material_loop;
        END IF;
        IF old_qty<0 OR old_available<0 OR old_available>old_qty THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='MAT-115 invalid material baseline';
        END IF;
        IF EXISTS(SELECT 1 FROM project_stock_balance WHERE tenant_id=tenant AND material_id=material
                  AND project_id=0 AND warehouse_code='default' AND deleted=0) THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='MAT-115 common warehouse already exists without reconciliation marker';
        END IF;
        SELECT COALESCE(SUM(current_qty),0),COALESCE(SUM(IF(LOWER(warehouse_code) LIKE 'outsourcing:%',0,available_qty)),0)
            INTO scoped_qty,scoped_available FROM project_stock_balance
            WHERE tenant_id=tenant AND material_id=material AND deleted=0;
        INSERT INTO project_stock_balance(material_id,project_id,warehouse_code,warehouse_name,
            current_qty,available_qty,locked_qty,unit,version,remark,creator,updater,tenant_id)
            VALUES(material,0,'default','默认公共库存',old_qty,old_available,old_qty-old_available,material_unit,1,
                   'MAT-115：保留原档案数量并明确为公共库存；总量另补既有分仓余额',
                   'system:MAT-115','system:MAT-115',tenant);
        UPDATE project_material SET current_stock=old_qty+scoped_qty,available_stock=old_available+scoped_available,
            updater='system:MAT-115',update_time=NOW()
            WHERE id=material AND tenant_id=tenant AND deleted=0
              AND COALESCE(current_stock,0)=old_qty AND COALESCE(available_stock,0)=old_available;
        IF ROW_COUNT()<>1 THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='MAT-115 material changed concurrently';
        END IF;
        INSERT INTO project_stock_ledger(material_id,biz_type,biz_no,biz_id,direction,warehouse_code,
            change_qty,before_qty,after_qty,before_available_qty,after_available_qty,
            quantity_scope,total_before_qty,total_after_qty,total_before_available_qty,total_after_available_qty,
            scope_changes,idempotency_key,reverse_flag,creator,tenant_id)
            VALUES(material,'MATERIAL_RECONCILIATION','MAT-115 库存统一补正',material,
                IF(scoped_qty>0,'in','adjust'),'default',scoped_qty,old_qty,old_qty+scoped_qty,
                old_available,old_available+scoped_available,'material',old_qty,old_qty+scoped_qty,
                old_available,old_available+scoped_available,
                JSON_ARRAY(JSON_OBJECT('projectId','0','warehouseCode','default','beforeQty',0,'afterQty',old_qty,
                    'beforeAvailableQty',0,'afterAvailableQty',old_available)),
                CONCAT('MAT-115:reconcile:',material),0,'system:MAT-115',tenant);
        SET applied=applied+1;
    END LOOP;
    CLOSE materials;
    IF EXISTS(SELECT 1 FROM project_material m LEFT JOIN (
        SELECT tenant_id,material_id,SUM(current_qty) q,
            SUM(IF(LOWER(warehouse_code) LIKE 'outsourcing:%',0,available_qty)) a FROM project_stock_balance
        WHERE deleted=0 GROUP BY tenant_id,material_id
    ) b ON b.tenant_id=m.tenant_id AND b.material_id=m.id WHERE m.deleted=0
        AND (COALESCE(m.current_stock,0)<>COALESCE(b.q,0) OR COALESCE(m.available_stock,0)<>COALESCE(b.a,0))) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='MAT-115 total vs warehouse reconciliation failed';
    END IF;
    COMMIT;
    SELECT applied AS reconciled_materials,skipped AS already_reconciled,0 AS failed;
END$$
CALL mat115_reconcile()$$
DROP PROCEDURE mat115_reconcile$$
DELIMITER ;

SELECT material_name,current_stock,available_stock FROM project_material WHERE deleted=0 ORDER BY tenant_id,id;
SELECT COUNT(*) AS old_ledger_quantity_changes FROM project_stock_ledger l JOIN mat115_ledger_before b ON b.id=l.id
    WHERE NOT(l.change_qty<=>b.change_qty) OR NOT(l.before_qty<=>b.before_qty) OR NOT(l.after_qty<=>b.after_qty);
