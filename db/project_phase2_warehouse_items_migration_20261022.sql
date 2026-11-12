-- PH2-030：四类单据逐行真实仓库。执行前完整备份并停止出入库/领料写入。
-- 顺序：035仓库档案DDL -> 035物料库历史迁移 -> 本脚本 -> 030业务代码。
-- 采购/领料旧明细归本租户WH_MATERIAL；成品旧明细按迁后父单实际仓回填。
-- 不改数量、金额、价格、主单仓历史、删除标记和审计时间，不新增批次或库存流水。
-- DDL不能回滚；明细回填在单一事务内，失败显式退出，可修复原因后重跑。禁止mysql --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_warehouse_items_20261022;
DELIMITER $$
CREATE PROCEDURE project_phase2_warehouse_items_20261022()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE v_index INT DEFAULT 1;
  DECLARE v_count INT;
  DECLARE v_table VARCHAR(64);
  DECLARE v_parent VARCHAR(64);
  DECLARE v_fk VARCHAR(32);
  DECLARE v_source VARCHAR(100);
  DECLARE v_phase VARCHAR(40) DEFAULT '前置结构核对';
  DECLARE v_reason TEXT;
  DECLARE v_error VARCHAR(128);
  DECLARE v_total BIGINT DEFAULT 0;
  DECLARE v_planned BIGINT DEFAULT 0;
  DECLARE v_written BIGINT DEFAULT 0;
  DECLARE v_committed BOOLEAN DEFAULT FALSE;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 v_reason = MESSAGE_TEXT;
    ROLLBACK;
    IF DATABASE() IS NOT NULL THEN
      DROP TEMPORARY TABLE IF EXISTS ph2_030_item_warehouse_map;
    END IF;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_warehouse_items_20261022') INTO v_release;
    END IF;
    -- 失败数按整批事务计；收紧DDL失败时回填已提交，另由失败阶段明确结构未完成。
    SELECT v_phase AS failure_phase, v_total AS checked_items, v_planned AS planned_items,
      IF(v_committed, v_total, 0) AS successful_items,
      IF(v_committed, 0, v_total) AS failed_items, v_reason AS failure_reason,
      v_committed AS backfill_committed,
      '未提交的明细回填已回滚；DDL及已提交阶段不会回滚，请核验后重跑' AS recovery;
    SET v_error = LEFT(CONCAT('逐行仓库迁移失败：', v_phase, '；', v_reason), 128);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_error;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_warehouse_items_20261022', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '已有逐行仓库迁移正在执行';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME IN ('project_warehouse','project_purchase_inbound','project_purchase_inbound_item',
        'project_product_inbound','project_product_inbound_item','project_product_outbound',
        'project_product_outbound_item','project_material_requisition','project_material_requisition_item')
      AND ENGINE = 'InnoDB' AND TABLE_TYPE = 'BASE TABLE') <> 9 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库及四类单据基础表缺失或不是InnoDB';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME IN ('project_product_inbound','project_product_outbound')
      AND COLUMN_NAME = 'warehouse_code' AND COLUMN_TYPE = 'varchar(64)' AND COLUMN_DEFAULT IS NULL) <> 2 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '请先完成035物料库迁移，主单仓字段须为无默认值的varchar(64)';
  END IF;

  -- 先核对全部四表，再执行DDL；允许前次失败留下的完整三列，拒绝部分列或不兼容列。
  WHILE v_index <= 4 DO
    SET v_table = ELT(v_index, 'project_purchase_inbound_item','project_product_inbound_item',
      'project_product_outbound_item','project_material_requisition_item');
    SELECT COUNT(*) INTO v_count FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = v_table AND COLUMN_NAME IN ('warehouse_id','warehouse_code','warehouse_name');
    IF v_count NOT IN (0,3) OR (v_count = 3 AND
        (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = v_table AND COLUMN_DEFAULT IS NULL AND EXTRA = '' AND (
            (COLUMN_NAME = 'warehouse_id' AND COLUMN_TYPE = 'bigint') OR
            (COLUMN_NAME = 'warehouse_code' AND COLUMN_TYPE = 'varchar(64)') OR
            (COLUMN_NAME = 'warehouse_name' AND COLUMN_TYPE = 'varchar(200)'))) <> 3) THEN
      SET v_error = CONCAT(v_table, '仓字段不完整或类型/默认值不兼容');
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_error;
    END IF;
    SET v_index = v_index + 1;
  END WHILE;
  SET v_phase = '新增可回填仓字段';
  SET v_index = 1;
  WHILE v_index <= 4 DO
    SET v_table = ELT(v_index, 'project_purchase_inbound_item','project_product_inbound_item',
      'project_product_outbound_item','project_material_requisition_item');
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
        AND TABLE_NAME = v_table AND COLUMN_NAME = 'warehouse_id') THEN
      SET @ph2_030_sql = CONCAT('ALTER TABLE ', v_table,
        ' ADD warehouse_id BIGINT NULL COMMENT ''仓库ID'' AFTER material_id,',
        ' ADD warehouse_code VARCHAR(64) NULL COMMENT ''仓库编码快照'' AFTER warehouse_id,',
        ' ADD warehouse_name VARCHAR(200) NULL COMMENT ''仓库名称快照'' AFTER warehouse_code');
      PREPARE ph2_030_stmt FROM @ph2_030_sql;
      EXECUTE ph2_030_stmt;
      DEALLOCATE PREPARE ph2_030_stmt;
    END IF;
    SET v_index = v_index + 1;
  END WHILE;
  ALTER TABLE project_product_inbound MODIFY warehouse_code VARCHAR(64) NULL COMMENT '历史主单仓库编码，新单按明细选仓';
  ALTER TABLE project_product_outbound MODIFY warehouse_code VARCHAR(64) NULL COMMENT '历史主单仓库编码，新单按明细选仓';

  CREATE TEMPORARY TABLE ph2_030_item_warehouse_map (
    kind INT NOT NULL, item_id BIGINT NOT NULL, tenant_id BIGINT NOT NULL,
    parent_id BIGINT NULL, warehouse_id BIGINT NULL, warehouse_code VARCHAR(64) NULL,
    warehouse_name VARCHAR(200) NULL, source_code VARCHAR(64) NULL,
    target_id BIGINT NULL, target_code VARCHAR(64) NULL, target_name VARCHAR(200) NULL,
    PRIMARY KEY(kind,item_id)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
  SET v_phase = '核对全部历史明细来源';
  START TRANSACTION;
  SET v_index = 1;
  WHILE v_index <= 4 DO
    SET v_parent = ELT(v_index, 'project_purchase_inbound','project_product_inbound',
      'project_product_outbound','project_material_requisition');
    SET v_fk = ELT(v_index, 'inbound_id','inbound_id','outbound_id','requisition_id');
    SET v_source = IF(v_index IN (1,4), '''WH_MATERIAL''', 'p.warehouse_code');
    SET @ph2_030_sql = CONCAT('INSERT INTO ph2_030_item_warehouse_map',
      ' (kind,item_id,tenant_id,parent_id,warehouse_id,warehouse_code,warehouse_name,source_code)',
      ' SELECT ', v_index, ',i.id,i.tenant_id,p.id,i.warehouse_id,i.warehouse_code,i.warehouse_name,',
      v_source, ' FROM ', v_parent, '_item i LEFT JOIN ', v_parent,
      ' p ON p.id=i.', v_fk, ' AND p.tenant_id=i.tenant_id');
    PREPARE ph2_030_stmt FROM @ph2_030_sql;
    EXECUTE ph2_030_stmt;
    DEALLOCATE PREPARE ph2_030_stmt;
    SET v_index = v_index + 1;
  END WHILE;
  SELECT COUNT(*) INTO v_total FROM ph2_030_item_warehouse_map;
  IF EXISTS (SELECT 1 FROM ph2_030_item_warehouse_map WHERE parent_id IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '明细缺少同租户父单，禁止跳过孤儿或跨租户回填';
  END IF;
  IF EXISTS (SELECT 1 FROM ph2_030_item_warehouse_map WHERE
      ((warehouse_id IS NULL) + (warehouse_code IS NULL) + (warehouse_name IS NULL)) IN (1,2)
      OR (warehouse_id IS NOT NULL AND (warehouse_id <= 0 OR TRIM(warehouse_code) = '' OR TRIM(warehouse_name) = ''))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '明细仓字段部分缺失、编号非法或快照为空，禁止猜测覆盖';
  END IF;
  -- 已有完整逐行仓按其自身ID/编码验证，不能用主单仓覆盖新多仓单；名称保留历史快照。
  UPDATE ph2_030_item_warehouse_map m JOIN project_warehouse w ON w.tenant_id = m.tenant_id
      AND w.deleted = b'0' AND w.id > 0 AND (
        (m.warehouse_id IS NULL AND BINARY w.code = BINARY m.source_code) OR
        (w.id = m.warehouse_id AND BINARY w.code = BINARY m.warehouse_code))
    SET m.target_id = w.id, m.target_code = w.code,
      m.target_name = IF(m.warehouse_id IS NULL, w.name, m.warehouse_name);
  IF EXISTS (SELECT 1 FROM ph2_030_item_warehouse_map WHERE target_id IS NULL
      OR TRIM(target_name) = '' OR target_code = 'default' OR target_code LIKE 'outsourcing%') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '真实仓来源缺失或矛盾，请核对035物料库迁移及本租户父单实际仓';
  END IF;
  SELECT COUNT(*) INTO v_planned FROM ph2_030_item_warehouse_map WHERE warehouse_id IS NULL;
  SET v_phase = '事务回填四类明细仓库';
  SET v_index = 1;
  WHILE v_index <= 4 DO
    SET v_table = ELT(v_index, 'project_purchase_inbound_item','project_product_inbound_item',
      'project_product_outbound_item','project_material_requisition_item');
    SET @ph2_030_sql = CONCAT('UPDATE ', v_table, ' i JOIN ph2_030_item_warehouse_map m',
      ' ON m.kind=', v_index, ' AND m.item_id=i.id AND m.tenant_id=i.tenant_id',
      ' SET i.warehouse_id=m.target_id,i.warehouse_code=m.target_code,i.warehouse_name=m.target_name',
      IF(v_index = 1, ',i.update_time=i.update_time', ''),
      ' WHERE m.warehouse_id IS NULL AND i.warehouse_id IS NULL AND i.warehouse_code IS NULL AND i.warehouse_name IS NULL');
    PREPARE ph2_030_stmt FROM @ph2_030_sql;
    EXECUTE ph2_030_stmt;
    SET v_written = v_written + ROW_COUNT();
    DEALLOCATE PREPARE ph2_030_stmt;
    SET @ph2_030_sql = CONCAT('SELECT COUNT(*) INTO @ph2_030_mismatch FROM ', v_table,
      ' i JOIN ph2_030_item_warehouse_map m ON m.kind=', v_index,
      ' AND m.item_id=i.id AND m.tenant_id=i.tenant_id WHERE',
      ' NOT(i.warehouse_id <=> m.target_id) OR NOT(BINARY i.warehouse_code <=> BINARY m.target_code)',
      ' OR NOT(BINARY i.warehouse_name <=> BINARY m.target_name)');
    PREPARE ph2_030_stmt FROM @ph2_030_sql;
    EXECUTE ph2_030_stmt;
    DEALLOCATE PREPARE ph2_030_stmt;
    IF @ph2_030_mismatch <> 0 THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '回填结果与核验来源不一致，整批回滚';
    END IF;
    SET v_index = v_index + 1;
  END WHILE;
  IF v_written <> v_planned THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '明细实际回填数量与计划数量不一致';
  END IF;
  COMMIT;
  SET v_committed = TRUE;
  -- DDL隐式提交，因此必填约束位于回填提交之后；若此阶段失败，已回填数据保留并支持重跑。
  SET v_phase = '回填已提交，收紧必填约束';
  SET v_index = 1;
  WHILE v_index <= 4 DO
    SET v_table = ELT(v_index, 'project_purchase_inbound_item','project_product_inbound_item',
      'project_product_outbound_item','project_material_requisition_item');
    SET @ph2_030_sql = CONCAT('ALTER TABLE ', v_table,
      ' MODIFY warehouse_id BIGINT NOT NULL COMMENT ''仓库ID'',',
      ' MODIFY warehouse_code VARCHAR(64) NOT NULL COMMENT ''仓库编码快照'',',
      ' MODIFY warehouse_name VARCHAR(200) NOT NULL COMMENT ''仓库名称快照''');
    PREPARE ph2_030_stmt FROM @ph2_030_sql;
    EXECUTE ph2_030_stmt;
    DEALLOCATE PREPARE ph2_030_stmt;
    SET v_index = v_index + 1;
  END WHILE;
  DROP TEMPORARY TABLE ph2_030_item_warehouse_map;
  SELECT RELEASE_LOCK('project_phase2_warehouse_items_20261022') INTO v_release;
  SET v_lock = 0;
  SELECT '逐行仓库迁移成功' AS result, v_total AS checked_items, v_written AS filled_items,
    v_total - v_written AS preserved_items, 0 AS failed_items;
END$$
DELIMITER ;
CALL project_phase2_warehouse_items_20261022();
DROP PROCEDURE project_phase2_warehouse_items_20261022;
