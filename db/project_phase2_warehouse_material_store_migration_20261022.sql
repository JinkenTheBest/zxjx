-- PH2-035：原 default 及已确认 tenant166/123、tenant164/A01 物理仓引用迁至各租户物料库。
-- 执行前：停止全部库存写入并备份相关表；先执行仓库档案迁移，核对 PH2-030 选仓代码及明细回填。
-- 必须显式选择目标数据库，使用 mysql 批处理且禁止 --force；本文件不确认/重放任何业务单据。
-- 只改仓库引用，不改变数量、单价、金额、业务ID、原单关系、deleted或历史操作时间，不创建成本/初始批次。
-- 六表范围：余额、流水、成品出入库主单、历史外协发料物理来源/收货物理目标。
-- 外协 virtual_flow=1、outsourcing:*、相反方向的虚拟仓字段不变。
-- scope_changes 只改非 archived/excludedSupplierBalance 的上述旧仓节点；原操作日志、BPM、
-- 幂等请求快照及归档节点保留当时事实，不得再作为新选仓/记账输入，故不承诺消除全部 default 文本。
-- 用户确认两条指定归档余额原样保留；精确核验身份后排除，不扩大到其他归档行，不恢复或累加数量。
-- MySQL DDL 隐式提交：全部前置校验通过后单独移除四列 default 默认值，再以事务迁业务数据。
-- DML失败完整回滚；已完成的DDL不会回滚，失败输出明确区分。修正原因后可幂等重跑。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_035_material_store_20261022;
DELIMITER $$
CREATE PROCEDURE ph2_035_material_store_20261022()
main: BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE v_ddl INT DEFAULT 0;
  DECLARE v_expected BIGINT DEFAULT 0;
  DECLARE v_done BIGINT DEFAULT 0;
  DECLARE v_created BIGINT DEFAULT 0;
  DECLARE v_error TEXT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 v_error = MESSAGE_TEXT;
    ROLLBACK;
    SELECT '物料库迁移失败：业务事务已回滚；已完成DDL不回滚' AS result,
      v_ddl AS removed_default_columns, v_expected AS planned_references,
      0 AS successful_references, v_expected AS failed_references, v_error AS reason;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('ph2_035_material_store_20261022') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('ph2_035_material_store_20261022', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：已有迁移正在执行';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN ('project_warehouse','project_material','project_stock_balance','project_stock_ledger',
        'project_product_inbound','project_product_outbound','project_outsourcing_order',
        'project_outsourcing_issue','project_outsourcing_issue_item','project_outsourcing_receipt',
        'project_outsourcing_receipt_item') AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') <> 11 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：缺少基础表或表不是InnoDB';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN ('project_warehouse','project_material','project_stock_balance','project_stock_ledger',
        'project_product_inbound','project_product_outbound','project_outsourcing_order',
        'project_outsourcing_issue','project_outsourcing_issue_item','project_outsourcing_receipt',
        'project_outsourcing_receipt_item') AND COLUMN_NAME IN ('id','tenant_id')
      AND DATA_TYPE='bigint' AND IS_NULLABLE='NO') <> 22
    OR (SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN ('project_warehouse','project_material','project_stock_balance','project_stock_ledger',
        'project_product_inbound','project_product_outbound','project_outsourcing_order',
        'project_outsourcing_issue','project_outsourcing_issue_item','project_outsourcing_receipt',
        'project_outsourcing_receipt_item') AND INDEX_NAME='PRIMARY' AND COLUMN_NAME='id'
      AND SEQ_IN_INDEX=1 AND SUB_PART IS NULL) <> 11 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：业务主键或租户字段结构不符';
  END IF;
  -- PH2-030后成品主单只保留历史仓引用，可空；真实余额/流水的仓库仍必须非空。
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN ('project_stock_balance','project_stock_ledger','project_product_inbound','project_product_outbound')
      AND ((COLUMN_NAME='warehouse_code' AND COLUMN_TYPE='varchar(64)'
        AND (IS_NULLABLE='NO' OR (TABLE_NAME IN ('project_product_inbound','project_product_outbound') AND IS_NULLABLE='YES'))
        AND (COLUMN_DEFAULT IS NULL OR BINARY COLUMN_DEFAULT=BINARY 'default'))
        OR (COLUMN_NAME='warehouse_name' AND COLUMN_TYPE='varchar(200)' AND IS_NULLABLE='YES'))) <> 8
    OR (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND ((TABLE_NAME='project_outsourcing_issue_item' AND COLUMN_NAME='source_warehouse_code' AND COLUMN_TYPE='varchar(64)')
        OR (TABLE_NAME='project_outsourcing_issue_item' AND COLUMN_NAME='source_warehouse_name' AND COLUMN_TYPE='varchar(200)')
        OR (TABLE_NAME='project_outsourcing_receipt_item' AND COLUMN_NAME='target_warehouse_code' AND COLUMN_TYPE='varchar(64)')
        OR (TABLE_NAME='project_outsourcing_receipt_item' AND COLUMN_NAME='target_warehouse_name' AND COLUMN_TYPE='varchar(200)'))) <> 4
    OR NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_stock_ledger' AND COLUMN_NAME='scope_changes' AND DATA_TYPE='longtext')
    OR NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_outsourcing_order' AND COLUMN_NAME='virtual_flow' AND COLUMN_TYPE='bit(1)' AND IS_NULLABLE='NO') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：仓库引用、流水JSON或外协虚拟标记结构不符';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='project_warehouse'
      AND ((COLUMN_NAME='code' AND COLUMN_TYPE='varchar(64)' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME='name' AND COLUMN_TYPE='varchar(200)' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME='status' AND DATA_TYPE='tinyint' AND IS_NULLABLE='NO')
        OR (COLUMN_NAME='deleted' AND COLUMN_TYPE='bit(1)' AND IS_NULLABLE='NO'))) <> 4
    OR NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='project_warehouse' AND NON_UNIQUE=0 GROUP BY INDEX_NAME
      HAVING GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX)='tenant_id,code' AND SUM(SUB_PART IS NOT NULL)=0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：仓库档案结构或租户标识唯一键不符';
  END IF;

  -- 两条归档旧仓余额同改WH_MATERIAL会碰撞原唯一键；仅用户确认的这两行保留全部原值。
  -- 无此历史数据的库可正常迁移；任一指定ID存在时，必须完整匹配两行身份及已核验数量。
  IF EXISTS (SELECT 1 FROM project_stock_balance WHERE id IN (2079772178541174790,2079772178541174791))
    AND (SELECT COUNT(*) FROM project_stock_balance WHERE tenant_id=166
      AND material_id=2087123349887102985 AND project_id=2087123349853548563 AND deleted=b'1' AND locked_qty=0
      AND ((id=2079772178541174790 AND BINARY warehouse_code=BINARY '123' AND current_qty=20 AND available_qty=20)
        OR (id=2079772178541174791 AND BINARY warehouse_code=BINARY 'default' AND current_qty=9 AND available_qty=9))) <> 2 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：指定归档余额身份或原数量不符，禁止推断例外';
  END IF;

  -- 前置阶段只建立会话临时计划，不修改任何业务表；其余租户的同名旧编码不作映射。
  DROP TEMPORARY TABLE IF EXISTS ph2035_material_refs;
  CREATE TEMPORARY TABLE ph2035_material_refs (
    source_table VARCHAR(64) NOT NULL, row_id BIGINT NOT NULL, tenant_id BIGINT NOT NULL,
    PRIMARY KEY(source_table,row_id)
  ) ENGINE=InnoDB;
  INSERT INTO ph2035_material_refs
    SELECT 'project_stock_balance',id,tenant_id FROM project_stock_balance
      WHERE (BINARY warehouse_code=BINARY 'default' OR (tenant_id=166 AND BINARY warehouse_code=BINARY '123')
        OR (tenant_id=164 AND BINARY warehouse_code=BINARY 'A01'))
        AND id NOT IN (2079772178541174790,2079772178541174791)
    UNION ALL SELECT 'project_stock_ledger',id,tenant_id FROM project_stock_ledger
      WHERE BINARY warehouse_code=BINARY 'default' OR (tenant_id=166 AND BINARY warehouse_code=BINARY '123')
        OR (tenant_id=164 AND BINARY warehouse_code=BINARY 'A01')
    UNION ALL SELECT 'project_product_inbound',id,tenant_id FROM project_product_inbound
      WHERE BINARY warehouse_code=BINARY 'default' OR (tenant_id=166 AND BINARY warehouse_code=BINARY '123')
        OR (tenant_id=164 AND BINARY warehouse_code=BINARY 'A01')
    UNION ALL SELECT 'project_product_outbound',id,tenant_id FROM project_product_outbound
      WHERE BINARY warehouse_code=BINARY 'default' OR (tenant_id=166 AND BINARY warehouse_code=BINARY '123')
        OR (tenant_id=164 AND BINARY warehouse_code=BINARY 'A01')
    UNION ALL SELECT 'project_outsourcing_issue_item',i.id,i.tenant_id
      FROM project_outsourcing_issue_item i JOIN project_outsourcing_issue h ON h.id=i.issue_id AND h.tenant_id=i.tenant_id
      JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id
      WHERE o.virtual_flow=b'0' AND (BINARY i.source_warehouse_code=BINARY 'default'
        OR (i.tenant_id=166 AND BINARY i.source_warehouse_code=BINARY '123')
        OR (i.tenant_id=164 AND BINARY i.source_warehouse_code=BINARY 'A01'))
    UNION ALL SELECT 'project_outsourcing_receipt_item',i.id,i.tenant_id
      FROM project_outsourcing_receipt_item i JOIN project_outsourcing_receipt h ON h.id=i.receipt_id AND h.tenant_id=i.tenant_id
      JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id
      WHERE o.virtual_flow=b'0' AND (BINARY i.target_warehouse_code=BINARY 'default'
        OR (i.tenant_id=166 AND BINARY i.target_warehouse_code=BINARY '123')
        OR (i.tenant_id=164 AND BINARY i.target_warehouse_code=BINARY 'A01'));
  IF EXISTS (SELECT 1 FROM project_outsourcing_issue_item i
      LEFT JOIN project_outsourcing_issue h ON h.id=i.issue_id AND h.tenant_id=i.tenant_id
      LEFT JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id
      WHERE (BINARY i.source_warehouse_code=BINARY 'default'
        OR (i.tenant_id=166 AND BINARY i.source_warehouse_code=BINARY '123')
        OR (i.tenant_id=164 AND BINARY i.source_warehouse_code=BINARY 'A01')) AND o.id IS NULL)
    OR EXISTS (SELECT 1 FROM project_outsourcing_receipt_item i
      LEFT JOIN project_outsourcing_receipt h ON h.id=i.receipt_id AND h.tenant_id=i.tenant_id
      LEFT JOIN project_outsourcing_order o ON o.id=h.order_id AND o.tenant_id=h.tenant_id
      WHERE (BINARY i.target_warehouse_code=BINARY 'default'
        OR (i.tenant_id=166 AND BINARY i.target_warehouse_code=BINARY '123')
        OR (i.tenant_id=164 AND BINARY i.target_warehouse_code=BINARY 'A01')) AND o.id IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：外协物理引用缺少同租户原单或订单';
  END IF;
  IF EXISTS (SELECT 1 FROM project_stock_ledger WHERE scope_changes IS NOT NULL AND JSON_VALID(scope_changes)=0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：库存流水仓库快照不是合法JSON';
  END IF;
  IF EXISTS (SELECT 1 FROM project_stock_ledger WHERE scope_changes IS NOT NULL AND JSON_TYPE(CAST(scope_changes AS JSON))<>'ARRAY') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：库存流水仓库快照不是数组';
  END IF;
  DROP TEMPORARY TABLE IF EXISTS ph2035_material_scopes;
  CREATE TEMPORARY TABLE ph2035_material_scopes (id BIGINT PRIMARY KEY, tenant_id BIGINT NOT NULL, scope_changes LONGTEXT NOT NULL) ENGINE=InnoDB;
  BEGIN
    DECLARE v_end INT DEFAULT 0;
    DECLARE v_id BIGINT;
    DECLARE v_tenant BIGINT;
    DECLARE v_json JSON;
    DECLARE v_node JSON;
    DECLARE v_text LONGTEXT;
    DECLARE v_token LONGTEXT;
    DECLARE v_key LONGTEXT;
    DECLARE v_replacement TEXT;
    DECLARE v_pos INT;
    DECLARE v_changed INT;
    DECLARE v_scan INT;
    DECLARE v_end_token INT;
    DECLARE v_value_start INT;
    DECLARE v_value_end INT;
    DECLARE v_depth INT;
    DECLARE v_node_index INT;
    DECLARE v_rewrite INT;
    DECLARE v_code_count INT;
    DECLARE v_name_count INT;
    DECLARE v_char CHAR(1);
    DECLARE scopes CURSOR FOR SELECT id,tenant_id,scope_changes FROM project_stock_ledger WHERE scope_changes IS NOT NULL;
    DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_end=1;
    OPEN scopes;
    scope_loop: LOOP
      FETCH scopes INTO v_id,v_tenant,v_text;
      IF v_end=1 THEN LEAVE scope_loop; END IF;
      -- JSON只用于结构/标记读取；禁止将解析后的数字重新序列化回LONGTEXT。
      SET v_json=CAST(v_text AS JSON);
      SET v_pos=0, v_changed=0;
      WHILE v_pos<JSON_LENGTH(v_json) DO
        SET v_node=JSON_EXTRACT(v_json,CONCAT('$[',v_pos,']'));
        IF JSON_TYPE(v_node)<>'OBJECT' OR JSON_TYPE(JSON_EXTRACT(v_node,'$.warehouseCode'))<>'STRING'
          OR JSON_EXTRACT(v_node,'$.warehouseCode') IS NULL THEN
          SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：流水快照节点缺少明确仓库标识';
        END IF;
        IF (BINARY JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.warehouseCode'))=BINARY 'default'
          OR (v_tenant=166 AND BINARY JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.warehouseCode'))=BINARY '123')
          OR (v_tenant=164 AND BINARY JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.warehouseCode'))=BINARY 'A01'))
          AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.archived')),'false') NOT IN ('true','1')
          AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.excludedSupplierBalance')),'false') NOT IN ('true','1') THEN
          IF JSON_CONTAINS_PATH(v_node,'one','$.warehouseName')
            AND JSON_TYPE(JSON_EXTRACT(v_node,'$.warehouseName')) NOT IN ('STRING','NULL') THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：流水快照仓库名称类型不符';
          END IF;
          SET v_changed=1;
        END IF;
        SET v_pos=v_pos+1;
      END WHILE;
      IF v_changed=1 THEN
        -- 仅定位数组直接子对象的两个仓库字符串值；跳过完整JSON字符串及嵌套字段，
        -- 保留原数字、空白、字段顺序及归档节点的每一个字符，不执行全局文本替换。
        SET v_scan=1,v_depth=0,v_node_index=-1,v_rewrite=0;
        WHILE v_scan<=CHAR_LENGTH(v_text) DO
          SET v_char=SUBSTRING(v_text,v_scan,1);
          IF v_char IN ('{','[') THEN
            IF v_char='{' AND v_depth=1 THEN
              SET v_node_index=v_node_index+1,v_code_count=0,v_name_count=0;
              SET v_node=JSON_EXTRACT(v_json,CONCAT('$[',v_node_index,']'));
              SET v_rewrite=((BINARY JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.warehouseCode'))=BINARY 'default'
                OR (v_tenant=166 AND BINARY JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.warehouseCode'))=BINARY '123')
                OR (v_tenant=164 AND BINARY JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.warehouseCode'))=BINARY 'A01'))
                AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.archived')),'false') NOT IN ('true','1')
                AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(v_node,'$.excludedSupplierBalance')),'false') NOT IN ('true','1'));
            END IF;
            SET v_depth=v_depth+1;
          ELSEIF v_char IN ('}',']') THEN
            SET v_depth=v_depth-1;
          ELSEIF v_char='"' THEN
            SET v_end_token=v_scan+1;
            token_end: WHILE v_end_token<=CHAR_LENGTH(v_text) DO
              IF ASCII(SUBSTRING(v_text,v_end_token,1))=92 THEN
                SET v_end_token=v_end_token+2;
              ELSEIF SUBSTRING(v_text,v_end_token,1)='"' THEN
                LEAVE token_end;
              ELSE
                SET v_end_token=v_end_token+1;
              END IF;
            END WHILE;
            SET v_token=SUBSTRING(v_text,v_scan,v_end_token-v_scan+1),v_scan=v_end_token;
            IF v_depth=2 AND v_rewrite=1 THEN
              SET v_key=JSON_UNQUOTE(v_token),v_value_start=v_end_token+1;
              WHILE ASCII(SUBSTRING(v_text,v_value_start,1)) IN (9,10,13,32) DO SET v_value_start=v_value_start+1; END WHILE;
              IF BINARY v_key IN (BINARY 'warehouseCode',BINARY 'warehouseName') AND SUBSTRING(v_text,v_value_start,1)=':' THEN
                IF BINARY v_key=BINARY 'warehouseCode' THEN SET v_code_count=v_code_count+1;
                ELSE SET v_name_count=v_name_count+1; END IF;
                IF v_code_count>1 OR v_name_count>1 THEN
                  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：流水快照仓库字段重复，禁止推断';
                END IF;
                SET v_value_start=v_value_start+1;
                WHILE ASCII(SUBSTRING(v_text,v_value_start,1)) IN (9,10,13,32) DO SET v_value_start=v_value_start+1; END WHILE;
                IF SUBSTRING(v_text,v_value_start,1)='"' THEN
                  SET v_value_end=v_value_start+1;
                  value_end: WHILE v_value_end<=CHAR_LENGTH(v_text) DO
                    IF ASCII(SUBSTRING(v_text,v_value_end,1))=92 THEN SET v_value_end=v_value_end+2;
                    ELSEIF SUBSTRING(v_text,v_value_end,1)='"' THEN LEAVE value_end;
                    ELSE SET v_value_end=v_value_end+1; END IF;
                  END WHILE;
                ELSE
                  -- 前置已限定仓库名称只能是字符串或JSON null。
                  SET v_value_end=v_value_start+3;
                END IF;
                SET v_replacement=JSON_QUOTE(IF(BINARY v_key=BINARY 'warehouseCode','WH_MATERIAL','物料库'));
                SET v_text=INSERT(v_text,v_value_start,v_value_end-v_value_start+1,v_replacement);
                SET v_scan=v_value_start+CHAR_LENGTH(v_replacement)-1;
              END IF;
            END IF;
          END IF;
          SET v_scan=v_scan+1;
        END WHILE;
        IF JSON_VALID(v_text)=0 THEN
          SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：仓库快照精确替换后JSON无效';
        END IF;
        INSERT INTO ph2035_material_scopes VALUES(v_id,v_tenant,v_text);
      END IF;
    END LOOP;
    CLOSE scopes;
  END;
  DROP TEMPORARY TABLE IF EXISTS ph2035_material_tenants;
  CREATE TEMPORARY TABLE ph2035_material_tenants (tenant_id BIGINT PRIMARY KEY) ENGINE=InnoDB;
  INSERT INTO ph2035_material_tenants
    SELECT tenant_id FROM ph2035_material_refs UNION SELECT tenant_id FROM ph2035_material_scopes
    UNION SELECT tenant_id FROM project_warehouse WHERE code='WH_MATERIAL';
  IF EXISTS (SELECT 1 FROM project_warehouse w JOIN ph2035_material_tenants t ON t.tenant_id=w.tenant_id
      WHERE (w.name='物料库' AND BINARY w.code<>BINARY 'WH_MATERIAL')
        OR (w.code='WH_MATERIAL' AND (BINARY w.code<>BINARY 'WH_MATERIAL' OR BINARY w.name<>BINARY '物料库'
          OR w.status<>0 OR w.deleted<>b'0'))
        OR w.code='default' OR w.name='默认仓库') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：物料库标识、名称或可用状态冲突，请人工核对';
  END IF;
  IF EXISTS (SELECT 1 FROM project_stock_balance b JOIN ph2035_material_refs r
      ON r.source_table='project_stock_balance' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
      JOIN project_stock_balance target
      ON target.tenant_id=b.tenant_id AND target.material_id=b.material_id AND target.project_id=b.project_id
        AND target.warehouse_code='WH_MATERIAL') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：目标仓已有同物料范围余额，禁止自动合并';
  END IF;
  -- MySQL同一语句不能重复打开同一临时表，待迁移双源冲突独立核验。
  IF EXISTS (SELECT 1 FROM project_stock_balance b JOIN ph2035_material_refs r
      ON r.source_table='project_stock_balance' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
      GROUP BY b.tenant_id,b.material_id,b.project_id HAVING COUNT(*)>1) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：待迁移余额存在同物料范围冲突，禁止自动合并';
  END IF;
  IF EXISTS (SELECT 1 FROM project_stock_balance b LEFT JOIN project_material m ON m.id=b.material_id AND m.tenant_id=b.tenant_id
      WHERE b.deleted=b'0' AND (m.id IS NULL OR m.deleted<>b'0' OR b.project_id<>0
        OR b.current_qty<0 OR b.available_qty<0 OR b.available_qty>b.current_qty
        OR b.locked_qty<>b.current_qty-b.available_qty))
    OR EXISTS (SELECT 1 FROM project_material m LEFT JOIN (
      SELECT material_id,tenant_id,SUM(current_qty) qty,SUM(available_qty) available
      FROM project_stock_balance WHERE deleted=b'0' GROUP BY material_id,tenant_id
    ) b ON b.material_id=m.id AND b.tenant_id=m.tenant_id WHERE m.deleted=b'0'
      AND (m.current_stock<>COALESCE(b.qty,0) OR m.available_stock<>COALESCE(b.available,0))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：有效余额、租户归属或物料总量不一致';
  END IF;
  SELECT (SELECT COUNT(*) FROM ph2035_material_refs)+(SELECT COUNT(*) FROM ph2035_material_scopes) INTO v_expected;

  -- 所有数据/映射前置核验已通过。DDL不属于后面的业务事务。
  ALTER TABLE project_stock_balance ALTER COLUMN warehouse_code DROP DEFAULT;
  SET v_ddl=v_ddl+1;
  ALTER TABLE project_stock_ledger ALTER COLUMN warehouse_code DROP DEFAULT;
  SET v_ddl=v_ddl+1;
  ALTER TABLE project_product_inbound ALTER COLUMN warehouse_code DROP DEFAULT;
  SET v_ddl=v_ddl+1;
  ALTER TABLE project_product_outbound ALTER COLUMN warehouse_code DROP DEFAULT;
  SET v_ddl=v_ddl+1;
  SELECT '物料库迁移DDL阶段完成：四列已无默认仓默认值；业务事务尚未提交' AS result;
  START TRANSACTION;
  INSERT INTO project_warehouse(code,name,status,creator,updater,tenant_id)
    SELECT 'WH_MATERIAL','物料库',0,'PH2-035','PH2-035',t.tenant_id FROM ph2035_material_tenants t
    LEFT JOIN project_warehouse w ON w.tenant_id=t.tenant_id AND BINARY w.code=BINARY 'WH_MATERIAL' WHERE w.id IS NULL;
  SET v_created=ROW_COUNT();
  UPDATE project_stock_balance b JOIN ph2035_material_refs r ON r.source_table='project_stock_balance' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
    SET b.warehouse_code='WH_MATERIAL',b.warehouse_name='物料库',b.update_time=b.update_time;
  SET v_done=v_done+ROW_COUNT();
  UPDATE project_stock_ledger b JOIN ph2035_material_refs r ON r.source_table='project_stock_ledger' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
    SET b.warehouse_code='WH_MATERIAL',b.warehouse_name='物料库';
  SET v_done=v_done+ROW_COUNT();
  UPDATE project_product_inbound b JOIN ph2035_material_refs r ON r.source_table='project_product_inbound' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
    SET b.warehouse_code='WH_MATERIAL',b.warehouse_name='物料库',b.update_time=b.update_time;
  SET v_done=v_done+ROW_COUNT();
  UPDATE project_product_outbound b JOIN ph2035_material_refs r ON r.source_table='project_product_outbound' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
    SET b.warehouse_code='WH_MATERIAL',b.warehouse_name='物料库',b.update_time=b.update_time;
  SET v_done=v_done+ROW_COUNT();
  UPDATE project_outsourcing_issue_item b JOIN ph2035_material_refs r ON r.source_table='project_outsourcing_issue_item' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
    SET b.source_warehouse_code='WH_MATERIAL',b.source_warehouse_name='物料库',b.update_time=b.update_time;
  SET v_done=v_done+ROW_COUNT();
  UPDATE project_outsourcing_receipt_item b JOIN ph2035_material_refs r ON r.source_table='project_outsourcing_receipt_item' AND r.row_id=b.id AND r.tenant_id=b.tenant_id
    SET b.target_warehouse_code='WH_MATERIAL',b.target_warehouse_name='物料库',b.update_time=b.update_time;
  SET v_done=v_done+ROW_COUNT();
  UPDATE project_stock_ledger b JOIN ph2035_material_scopes s ON s.id=b.id AND s.tenant_id=b.tenant_id SET b.scope_changes=s.scope_changes;
  SET v_done=v_done+ROW_COUNT();
  IF v_done<>v_expected THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '物料库迁移失败：实际更新引用数与迁移计划不符';
  END IF;
  COMMIT;
  SELECT '物料库迁移完成：仓库引用已更新；数量、成本、业务关联及历史审计未重算' AS result,
    v_created AS created_warehouses, v_expected AS processed_references, v_done AS successful_references,
    0 AS failed_references, '原操作日志、BPM及归档/虚拟快照保留原文' AS audit_boundary;
  SELECT w.tenant_id,w.id AS warehouse_id,w.code,w.name FROM project_warehouse w
    JOIN ph2035_material_tenants t ON t.tenant_id=w.tenant_id WHERE BINARY w.code=BINARY 'WH_MATERIAL' ORDER BY w.tenant_id;
  SELECT RELEASE_LOCK('ph2_035_material_store_20261022') INTO v_release;
  SET v_lock=0;
END$$
DELIMITER ;
CALL ph2_035_material_store_20261022();
DROP PROCEDURE ph2_035_material_store_20261022;
