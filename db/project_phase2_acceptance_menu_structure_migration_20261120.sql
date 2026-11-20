-- PH2-063：验收查看和既有动作权限独立勾选，PC 与 H5 共用同一组菜单权限。
-- 执行前备份、暂停权限配置写入并选中目标业务库。使用 MySQL 8 批处理，勿使用 --force。
SET NAMES utf8mb4;
SET SESSION lock_wait_timeout = 15;
SET SESSION innodb_lock_wait_timeout = 15;

-- 持有命名锁直到辅助过程清理完成。
SET @ph2_063_menu_lock = 'zxjx_ph2_063_acceptance_menu_structure_20261120';
SET @ph2_063_menu_acquired = COALESCE(GET_LOCK(@ph2_063_menu_lock, 0), 0);
SELECT '验收菜单结构修复已停止：另一个会话占用迁移锁' AS result
WHERE @ph2_063_menu_acquired <> 1;
CREATE TEMPORARY TABLE ph2_063_menu_guard (
    acquired TINYINT NOT NULL CHECK (acquired = 1)
);
INSERT INTO ph2_063_menu_guard VALUES (@ph2_063_menu_acquired);
DROP TEMPORARY TABLE ph2_063_menu_guard;

DROP PROCEDURE IF EXISTS zxjx_ph2_063_acceptance_menu_structure_20261120;
DELIMITER $$
CREATE PROCEDURE zxjx_ph2_063_acceptance_menu_structure_20261120()
SQL SECURITY INVOKER
BEGIN
    DECLARE v_project BIGINT DEFAULT NULL;
    DECLARE v_query BIGINT DEFAULT NULL;
    DECLARE v_query_status TINYINT DEFAULT NULL;
    DECLARE v_changed INT DEFAULT 0;
    DECLARE v_action_count INT DEFAULT 0;
    DECLARE v_process_count INT DEFAULT 0;
    DECLARE v_legacy_count INT DEFAULT 0;
    DECLARE v_query_key VARCHAR(100) DEFAULT 'project:acceptance-application:query';
    DECLARE v_create_key VARCHAR(100) DEFAULT 'project:acceptance-application:create';
    DECLARE v_process_key VARCHAR(100) DEFAULT 'project:acceptance-application:process';
    DECLARE v_legacy_key VARCHAR(100) DEFAULT 'project:acceptance-application:update';
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        DO RELEASE_LOCK(@ph2_063_menu_lock);
        RESIGNAL;
    END;

    IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'system_menu'
          AND TABLE_TYPE = 'BASE TABLE' AND ENGINE = 'InnoDB') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '验收菜单结构修复失败：目标库缺少 InnoDB 菜单表';
    END IF;

    START TRANSACTION;
    IF (SELECT COUNT(*) FROM system_menu WHERE TRIM(path) = '/project' AND deleted = b'0') <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '验收菜单结构修复失败：项目根目录缺失或不唯一';
    END IF;
    SELECT id INTO v_project FROM system_menu
    WHERE CAST(path AS BINARY) = CAST('/project' AS BINARY)
      AND type = 1 AND parent_id = 0 AND CHAR_LENGTH(permission) = 0
      AND status = 0 AND deleted = b'0'
    FOR UPDATE;
    IF v_project IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '验收菜单结构修复失败：项目根目录停用、带权限或形态不符';
    END IF;

    IF (SELECT COUNT(*) FROM system_menu
        WHERE CAST(LOWER(TRIM(permission)) AS BINARY) = CAST(v_query_key AS BINARY) AND deleted = b'0') <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '验收菜单结构修复失败：原查看菜单缺失或不唯一';
    END IF;
    SELECT id, status INTO v_query, v_query_status FROM system_menu
    WHERE CAST(permission AS BINARY) = CAST(v_query_key AS BINARY)
      AND type = 2 AND parent_id = v_project
      AND CAST(path AS BINARY) = CAST('acceptance-application' AS BINARY) AND deleted = b'0'
    FOR UPDATE;
    IF v_query IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '验收菜单结构修复失败：原查看菜单形态不符';
    END IF;

    IF (SELECT COUNT(*) FROM system_menu
        WHERE CAST(LOWER(TRIM(permission)) AS BINARY) = CAST(v_create_key AS BINARY) AND deleted = b'0') <> 1
        OR EXISTS (SELECT 1 FROM system_menu
            WHERE CAST(LOWER(TRIM(permission)) AS BINARY) IN (CAST(v_process_key AS BINARY), CAST(v_legacy_key AS BINARY))
              AND deleted = b'0'
            GROUP BY CAST(LOWER(TRIM(permission)) AS BINARY) HAVING COUNT(*) > 1) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '验收菜单结构修复失败：原新增按钮缺失或动作权限有重复';
    END IF;
    IF EXISTS (SELECT 1 FROM system_menu
        WHERE CAST(LOWER(TRIM(permission)) AS BINARY) IN (
              CAST(v_create_key AS BINARY), CAST(v_process_key AS BINARY), CAST(v_legacy_key AS BINARY))
          AND deleted = b'0'
          AND (CAST(permission AS BINARY) NOT IN (
                CAST(v_create_key AS BINARY), CAST(v_process_key AS BINARY), CAST(v_legacy_key AS BINARY))
            OR type <> 3 OR parent_id NOT IN (v_query, v_project)
            OR CHAR_LENGTH(COALESCE(path, '')) <> 0 OR CHAR_LENGTH(COALESCE(component, '')) <> 0
            OR CHAR_LENGTH(COALESCE(component_name, '')) <> 0)) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '验收菜单结构修复失败：原新增或处理按钮形态不符';
    END IF;
    IF v_query_status <> 0 AND EXISTS (SELECT 1 FROM system_menu
        WHERE parent_id = v_query AND status = 0 AND deleted = b'0'
          AND CAST(permission AS BINARY) IN (
              CAST(v_create_key AS BINARY), CAST(v_process_key AS BINARY), CAST(v_legacy_key AS BINARY))) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '验收菜单结构修复失败：原查看菜单已停用且下方仍有启用动作';
    END IF;

    SELECT COUNT(*), COALESCE(SUM(CAST(permission AS BINARY) = CAST(v_process_key AS BINARY)), 0),
           COALESCE(SUM(CAST(permission AS BINARY) = CAST(v_legacy_key AS BINARY)), 0)
    INTO v_action_count, v_process_count, v_legacy_count
    FROM system_menu WHERE CAST(permission AS BINARY) IN (
        CAST(v_create_key AS BINARY), CAST(v_process_key AS BINARY), CAST(v_legacy_key AS BINARY)) AND deleted = b'0';

    -- 显式保留原更新时间，避免系统列自动更新。
    UPDATE system_menu SET parent_id = v_project, update_time = update_time
    WHERE CAST(permission AS BINARY) IN (CAST(v_create_key AS BINARY), CAST(v_process_key AS BINARY), CAST(v_legacy_key AS BINARY))
      AND deleted = b'0' AND parent_id = v_query;
    SET v_changed = ROW_COUNT();

    COMMIT;
    SELECT 'PH2-063 验收菜单结构修复完成' AS result, v_project AS project_menu_id, v_query AS query_menu_id,
           v_action_count AS existing_action_menus, v_changed AS changed_parent_rows,
           v_process_count AS existing_process_menus, v_legacy_count AS existing_legacy_update_menus,
           CASE WHEN v_process_count = 0 THEN '库内未登记现行处理权限 process，处理仍按现有接口权限校验'
                ELSE '现行处理权限 process 的菜单已核对' END AS process_permission_note;
END$$
DELIMITER ;
CALL zxjx_ph2_063_acceptance_menu_structure_20261120();
DROP PROCEDURE zxjx_ph2_063_acceptance_menu_structure_20261120;
DO RELEASE_LOCK(@ph2_063_menu_lock);
