-- PH2-095：仅补齐租户 166（zxjx）所需的财务、库管、采购角色。
-- 角色按现有业务编码预置，使用可管理的自定义类型；不分配用户、菜单权限、套餐或流程。
-- 备份并暂停业务写入后选中实际业务库执行；遇错停止，不使用 --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_builtin_roles_20261116;
DELIMITER $$
CREATE PROCEDURE project_phase2_builtin_roles_20261116()
BEGIN
    DECLARE v_tenant BIGINT DEFAULT NULL;
    DECLARE v_inserted INT DEFAULT 0;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    IF (SELECT COUNT(*) FROM information_schema.TABLES
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ('system_tenant', 'system_role')
          AND TABLE_TYPE = 'BASE TABLE' AND ENGINE = 'InnoDB') <> 2 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '初始化业务角色失败：租户或角色事务表缺失';
    END IF;

    START TRANSACTION;
    SELECT id INTO v_tenant FROM system_tenant
    WHERE id = 166 AND CAST(name AS BINARY) = CAST('zxjx' AS BINARY)
      AND status = 0 AND deleted = b'0' FOR UPDATE;
    IF v_tenant IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '初始化业务角色失败：目标租户不是已启用的 166（zxjx）';
    END IF;

    IF EXISTS (
        SELECT 1 FROM system_role
        WHERE tenant_id = v_tenant AND deleted = b'0'
          AND code IN ('财务', '库管', 'project_purchase')
        GROUP BY code HAVING COUNT(*) > 1
    ) OR EXISTS (
        SELECT 1 FROM system_role
        WHERE tenant_id = v_tenant AND deleted = b'0' AND (
            (name IN ('财务', '财务人员') AND code <> '财务')
            OR (name = '库管' AND code <> '库管')
            OR (name IN ('采购员', '采购人员', '采购') AND code <> 'project_purchase')
            OR (code = 'project_purchase' AND CAST(code AS BINARY) <> CAST('project_purchase' AS BINARY))
        )
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '初始化业务角色失败：已有财务、库管或采购角色的名称或编码冲突';
    END IF;

    IF EXISTS (
        SELECT 1 FROM system_role
        WHERE tenant_id = v_tenant AND deleted = b'0' AND status <> 0
          AND code IN ('财务', '库管', 'project_purchase')
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '初始化业务角色失败：目标角色已停用，请先核实现有配置';
    END IF;

    IF EXISTS (
        SELECT 1 FROM system_role old_role
        WHERE old_role.tenant_id = v_tenant AND old_role.deleted = b'1'
          AND old_role.code IN ('财务', '库管', 'project_purchase')
          AND NOT EXISTS (
              SELECT 1 FROM system_role current_role
              WHERE current_role.tenant_id = v_tenant AND current_role.code = old_role.code
                AND current_role.deleted = b'0'
          )
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '初始化业务角色失败：目标角色曾删除且没有现行记录，请先核实现有配置';
    END IF;

    INSERT INTO system_role
        (name, code, sort, data_scope, data_scope_dept_ids, status, type, remark, creator, updater, deleted, tenant_id)
    SELECT wanted.name, wanted.code, 1, 1, '', 0, 2, wanted.remark, 'system', 'system', b'0', v_tenant
    FROM (
        SELECT '财务' AS name, '财务' AS code, '费用与财务审核角色' AS remark
        UNION ALL SELECT '库管', '库管', '仓库核对角色'
        UNION ALL SELECT '采购员', 'project_purchase', '采购确认角色'
    ) wanted
    WHERE NOT EXISTS (
        SELECT 1 FROM system_role current_role
        WHERE current_role.tenant_id = v_tenant AND current_role.code = wanted.code
          AND current_role.deleted = b'0'
    );
    SET v_inserted = ROW_COUNT();
    COMMIT;
    SELECT '业务角色初始化完成' AS result, v_tenant AS tenant_id, v_inserted AS inserted_roles;
END$$
DELIMITER ;
CALL project_phase2_builtin_roles_20261116();
DROP PROCEDURE project_phase2_builtin_roles_20261116;
