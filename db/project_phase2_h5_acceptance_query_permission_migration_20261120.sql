-- 历史脚本：保留原独立权限迁移记录。H5 与 PC 已共用原验收查看权限，本次发布不要执行此脚本。
-- PH2-063：新增「H5验收申请查看」的独立勾选项。
-- 生产库先备份、暂停业务和权限配置写入、选中目标数据库，再用 MySQL 8 批处理客户端执行。勿使用 --force。
-- 新装库在标准 seed.sql 后按同一方式执行本增量。已有套餐只追加可选菜单，不写入任何角色授权。
SET NAMES utf8mb4;
SET SESSION lock_wait_timeout = 15;

-- 同库增量锁从公共过程创建前持有至清理完成。
SET @ph2_063_h5_query_lock = 'project_phase2_h5_acceptance_query_permission_20261120';
CREATE TEMPORARY TABLE ph2_063_h5_query_guard (
    acquired TINYINT NOT NULL,
    CONSTRAINT ph2_063_h5_query_lock_required CHECK (acquired = 1)
);
INSERT INTO ph2_063_h5_query_guard VALUES (COALESCE(GET_LOCK(@ph2_063_h5_query_lock, 0), 0));
DROP TEMPORARY TABLE ph2_063_h5_query_guard;

DROP PROCEDURE IF EXISTS project_phase2_h5_acceptance_query_permission_20261120;
DELIMITER $$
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
CALL project_phase2_h5_acceptance_query_permission_20261120();
DROP PROCEDURE project_phase2_h5_acceptance_query_permission_20261120;
DO RELEASE_LOCK(@ph2_063_h5_query_lock);
