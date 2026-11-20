-- PH2-095：适用于已完成 2026-11-12 二期升级的生产业务库。
-- 备份并暂停业务写入后，选中目标库，用 MySQL 批处理客户端执行。禁止使用 --force。
-- 转换审批意见列，规范财务、库管、采购角色标识和内置类型，缺少的角色补建。
-- 现有角色沿用原 ID 和权限关联。
SET NAMES utf8mb4;
SET SESSION lock_wait_timeout = 15;
-- 首次执行时过程尚不存在，仅在前置清理期间关闭 Note。
SET @ph2_095_original_sql_notes = @@SESSION.sql_notes;
SET SESSION sql_notes = 0;
DROP PROCEDURE IF EXISTS project_phase2_production_increment_20261117;
SET SESSION sql_notes = @ph2_095_original_sql_notes;
DELIMITER $$
CREATE PROCEDURE project_phase2_production_increment_20261117()
BEGIN
    DECLARE v_lock INT DEFAULT 0;
    DECLARE v_tenant BIGINT DEFAULT NULL;
    DECLARE v_comment_charset VARCHAR(16) DEFAULT NULL;
    DECLARE v_inserted INT DEFAULT 0;
    DECLARE v_updated INT DEFAULT 0;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        IF v_lock = 1 THEN
            DO RELEASE_LOCK('project_phase2_production_increment_20261117');
        END IF;
        RESIGNAL;
    END;

    SELECT GET_LOCK('project_phase2_production_increment_20261117', 0) INTO v_lock;
    IF COALESCE(v_lock, 0) <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '生产增量预检失败：同一增量正在执行';
    END IF;

    IF (SELECT COUNT(*) FROM information_schema.TABLES
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ('system_tenant', 'system_role')
          AND TABLE_TYPE = 'BASE TABLE' AND ENGINE = 'InnoDB') <> 2 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '生产增量预检失败：租户或角色表缺失或不是 InnoDB';
    END IF;

    IF (SELECT COUNT(*) FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND (
            (TABLE_NAME = 'system_tenant' AND (
                (COLUMN_NAME = 'id' AND DATA_TYPE = 'bigint' AND COLUMN_KEY = 'PRI')
                OR (COLUMN_NAME = 'name' AND DATA_TYPE = 'varchar')
                OR (COLUMN_NAME = 'status' AND DATA_TYPE = 'tinyint')
                OR (COLUMN_NAME = 'deleted' AND COLUMN_TYPE = 'bit(1)')
            ))
            OR (TABLE_NAME = 'system_role' AND (
                (COLUMN_NAME = 'id' AND DATA_TYPE = 'bigint' AND COLUMN_KEY = 'PRI' AND EXTRA = 'auto_increment')
                OR (COLUMN_NAME = 'tenant_id' AND DATA_TYPE = 'bigint')
                OR (COLUMN_NAME = 'sort' AND DATA_TYPE = 'int')
                OR (COLUMN_NAME IN ('data_scope', 'status', 'type') AND DATA_TYPE = 'tinyint')
                OR (COLUMN_NAME IN ('name', 'code', 'data_scope_dept_ids', 'remark', 'creator', 'updater')
                    AND DATA_TYPE = 'varchar' AND CHARACTER_SET_NAME IN ('utf8', 'utf8mb3', 'utf8mb4'))
                OR (COLUMN_NAME IN ('create_time', 'update_time') AND DATA_TYPE = 'datetime'
                    AND LOWER(COLUMN_DEFAULT) IN ('current_timestamp', 'current_timestamp()'))
                OR (COLUMN_NAME = 'deleted' AND COLUMN_TYPE = 'bit(1)')
            ))
        )) <> 19 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '生产增量预检失败：租户或角色表字段结构不兼容';
    END IF;

    SELECT c.CHARACTER_SET_NAME INTO v_comment_charset
    FROM information_schema.COLUMNS c
    JOIN information_schema.TABLES t ON t.TABLE_SCHEMA = c.TABLE_SCHEMA AND t.TABLE_NAME = c.TABLE_NAME
    WHERE c.TABLE_SCHEMA = DATABASE() AND c.TABLE_NAME = 'ACT_HI_COMMENT' AND c.COLUMN_NAME = 'MESSAGE_'
      AND t.TABLE_TYPE = 'BASE TABLE' AND t.ENGINE = 'InnoDB'
      AND c.COLUMN_TYPE = 'varchar(4000)' AND c.IS_NULLABLE = 'YES' AND c.COLUMN_DEFAULT IS NULL
      AND c.EXTRA = '' AND c.COLUMN_COMMENT = ''
      AND ((c.CHARACTER_SET_NAME = 'utf8mb4' AND c.COLLATION_NAME = 'utf8mb4_bin')
        OR (c.CHARACTER_SET_NAME IN ('utf8', 'utf8mb3') AND c.COLLATION_NAME IN ('utf8_bin', 'utf8mb3_bin')));
    IF v_comment_charset IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '生产增量预检失败：审批意见列缺失或结构不兼容';
    END IF;

    START TRANSACTION;
    SELECT id INTO v_tenant FROM system_tenant
    WHERE id = 166 AND CAST(name AS BINARY) = CAST('zxjx' AS BINARY)
      AND status = 0 AND deleted = b'0' FOR UPDATE;
    IF v_tenant IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '生产增量预检失败：目标租户不是已启用的 166（zxjx）';
    END IF;

    IF EXISTS (
        SELECT 1 FROM system_role
        WHERE tenant_id = v_tenant AND deleted = b'0'
          AND code IN ('财务', '库管', 'project_finance', 'project_warehouse_keeper', 'project_purchase')
        GROUP BY CASE code
            WHEN '财务' THEN 'project_finance'
            WHEN '库管' THEN 'project_warehouse_keeper'
            ELSE code
        END
        HAVING COUNT(*) > 1
    ) OR EXISTS (
        SELECT 1 FROM system_role
        WHERE tenant_id = v_tenant AND deleted = b'0' AND (
            (name IN ('财务', '财务人员') AND code NOT IN ('财务', 'project_finance'))
            OR (name = '库管' AND code NOT IN ('库管', 'project_warehouse_keeper'))
            OR (name IN ('采购员', '采购人员', '采购') AND code <> 'project_purchase')
            OR (code = '财务' AND (
                CAST(code AS BINARY) <> CAST('财务' AS BINARY) OR CAST(name AS BINARY) <> CAST('财务' AS BINARY)
            ))
            OR (code = '库管' AND (
                CAST(code AS BINARY) <> CAST('库管' AS BINARY) OR CAST(name AS BINARY) <> CAST('库管' AS BINARY)
            ))
            OR (code IN ('project_finance', 'project_warehouse_keeper', 'project_purchase')
                AND CAST(code AS BINARY) NOT IN (
                    CAST('project_finance' AS BINARY), CAST('project_warehouse_keeper' AS BINARY),
                    CAST('project_purchase' AS BINARY)
                ))
        )
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '生产增量预检失败：已有财务、库管或采购角色的名称或编码冲突';
    END IF;

    IF EXISTS (
        SELECT 1 FROM system_role
        WHERE tenant_id = v_tenant AND deleted = b'0' AND status <> 0
          AND code IN ('财务', '库管', 'project_finance', 'project_warehouse_keeper', 'project_purchase')
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '生产增量预检失败：目标角色已停用，请先核实配置';
    END IF;

    IF EXISTS (
        SELECT 1 FROM system_role old_role
        WHERE old_role.tenant_id = v_tenant AND old_role.deleted = b'1'
          AND old_role.code IN ('财务', '库管', 'project_finance', 'project_warehouse_keeper', 'project_purchase')
          AND NOT EXISTS (
              SELECT 1 FROM system_role current_role
              WHERE current_role.tenant_id = v_tenant AND current_role.deleted = b'0'
                AND CASE current_role.code
                    WHEN '财务' THEN 'project_finance'
                    WHEN '库管' THEN 'project_warehouse_keeper'
                    ELSE current_role.code
                END = CASE old_role.code
                    WHEN '财务' THEN 'project_finance'
                    WHEN '库管' THEN 'project_warehouse_keeper'
                    ELSE old_role.code
                END
          )
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '生产增量预检失败：目标角色曾删除且没有现行记录，请先核实配置';
    END IF;

    -- MySQL 的 ALTER TABLE 会隐式提交。全部预检通过后再执行，角色补齐另开事务。
    IF v_comment_charset <> 'utf8mb4' THEN
        ALTER TABLE ACT_HI_COMMENT MODIFY COLUMN MESSAGE_
            VARCHAR(4000) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL DEFAULT NULL;
        SELECT '审批意见列已转换为 utf8mb4' AS result;
        START TRANSACTION;
    ELSE
        SELECT '审批意见列已为 utf8mb4' AS result;
    END IF;

    UPDATE system_role
    SET code = CASE code
            WHEN '财务' THEN 'project_finance'
            WHEN '库管' THEN 'project_warehouse_keeper'
            ELSE code
        END,
        type = 1
    WHERE tenant_id = v_tenant AND status = 0 AND deleted = b'0'
      AND code IN ('财务', '库管', 'project_finance', 'project_warehouse_keeper', 'project_purchase')
      AND (code IN ('财务', '库管') OR type <> 1);
    SET v_updated = ROW_COUNT();

    INSERT INTO system_role
        (name, code, sort, data_scope, data_scope_dept_ids, status, type, remark, creator, updater, deleted, tenant_id)
    SELECT wanted.name, wanted.code, 1, 1, '', 0, 1, wanted.remark, 'system', 'system', b'0', v_tenant
    FROM (
        SELECT '财务' AS name, 'project_finance' AS code, '费用与财务审核角色' AS remark
        UNION ALL SELECT '库管', 'project_warehouse_keeper', '仓库核对角色'
        UNION ALL SELECT '采购员', 'project_purchase', '采购确认角色'
    ) wanted
    WHERE NOT EXISTS (
        SELECT 1 FROM system_role current_role
        WHERE current_role.tenant_id = v_tenant AND current_role.code = wanted.code
          AND current_role.deleted = b'0'
    );
    SET v_inserted = ROW_COUNT();
    COMMIT;
    DO RELEASE_LOCK('project_phase2_production_increment_20261117');
    SELECT '业务角色初始化完成' AS result, v_tenant AS tenant_id, v_inserted AS inserted_roles, v_updated AS updated_roles;
END$$
DELIMITER ;
CALL project_phase2_production_increment_20261117();
DROP PROCEDURE project_phase2_production_increment_20261117;
SELECT 'PH2-095 生产增量执行完成' AS result;
