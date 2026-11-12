-- PH2-041：用户明确授权租户166的管理员186、采购194及套餐111使用月度费用四权限。
-- 本脚本独立执行；菜单定义迁移不自动授权。生产执行禁止使用 mysql --force。
-- 只追加缺少的授权，保留原权限、数据范围、其他角色和其他套餐。
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS ph2_041_monthly_expense_grant_20261021;
DELIMITER $$
CREATE PROCEDURE ph2_041_monthly_expense_grant_20261021()
BEGIN
    DECLARE v_lock INT DEFAULT 0;
    DECLARE v_count INT DEFAULT 0;
    DECLARE v_tenant BIGINT DEFAULT NULL;
    DECLARE v_role BIGINT DEFAULT NULL;
    DECLARE v_project BIGINT DEFAULT NULL;
    DECLARE v_query BIGINT DEFAULT NULL;
    DECLARE v_create BIGINT DEFAULT NULL;
    DECLARE v_update BIGINT DEFAULT NULL;
    DECLARE v_confirm BIGINT DEFAULT NULL;
    DECLARE v_menu_ids LONGTEXT DEFAULT NULL;
    DECLARE v_new_menu_ids LONGTEXT DEFAULT NULL;
    DECLARE v_message TEXT;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        GET DIAGNOSTICS CONDITION 1 v_message = MESSAGE_TEXT;
        ROLLBACK;
        IF v_lock = 1 THEN
            DO RELEASE_LOCK('ph2_041_monthly_expense_grant_20261021');
        END IF;
        IF v_message LIKE '月度费用授权失败：%' THEN
            RESIGNAL;
        ELSE
            SET v_message = LEFT(CONCAT('月度费用授权失败：数据库执行异常：', v_message), 128);
            RESIGNAL SET MESSAGE_TEXT = v_message;
        END IF;
    END;

    SELECT GET_LOCK('ph2_041_monthly_expense_grant_20261021', 0) INTO v_lock;
    IF v_lock IS NULL OR v_lock <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用授权失败：同名授权正在执行，请稍后重试';
    END IF;
    START TRANSACTION;

    SELECT id INTO v_tenant FROM system_tenant
    WHERE id = 166 AND name = 'zxjx' AND package_id = 111 AND status = 0 AND deleted = b'0'
    FOR UPDATE;
    IF v_tenant IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用授权失败：租户166名称、套餐或启用状态不符';
    END IF;
    SELECT menu_ids INTO v_menu_ids FROM system_tenant_package
    WHERE id = 111 AND status = 0 AND deleted = b'0' FOR UPDATE;
    IF v_menu_ids IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用授权失败：套餐111不存在或未启用';
    END IF;
    SELECT id INTO v_role FROM system_role
    WHERE id = 186 AND tenant_id = 166 AND code = 'tenant_admin' AND status = 0 AND deleted = b'0'
    FOR UPDATE;
    IF v_role IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用授权失败：管理员角色186租户、编码或启用状态不符';
    END IF;
    SET v_role = NULL;
    SELECT id INTO v_role FROM system_role
    WHERE id = 194 AND tenant_id = 166 AND code = 'project_purchase' AND status = 0 AND deleted = b'0'
    FOR UPDATE;
    IF v_role IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用授权失败：采购角色194租户、编码或启用状态不符';
    END IF;

    SELECT COUNT(*) INTO v_count FROM system_menu WHERE path = '/project' AND type = 1 AND deleted = b'0';
    IF v_count <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用授权失败：项目目录缺失或不唯一';
    END IF;
    SELECT id INTO v_project FROM system_menu
    WHERE path = '/project' AND type = 1 AND status = 0 AND deleted = b'0' FOR UPDATE;
    IF v_project IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用授权失败：项目目录未启用';
    END IF;
    SELECT COUNT(*), COUNT(DISTINCT permission) INTO v_count, v_role FROM system_menu
    WHERE permission IN ('project:monthly-expense:query', 'project:monthly-expense:create',
                         'project:monthly-expense:update', 'project:monthly-expense:confirm');
    IF v_count <> 4 OR v_role <> 4 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用授权失败：月费四项权限缺失或不唯一';
    END IF;
    SELECT id INTO v_query FROM system_menu
    WHERE permission = 'project:monthly-expense:query' AND type = 2 AND parent_id = v_project
      AND path = 'monthly-expense' AND component = 'project/monthlyExpense/index'
      AND component_name = 'ProjectMonthlyExpense' AND status = 0 AND deleted = b'0' FOR UPDATE;
    IF v_query IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用授权失败：月费查询菜单结构或启用状态不符';
    END IF;
    SELECT id INTO v_create FROM system_menu
    WHERE permission = 'project:monthly-expense:create' AND type = 3 AND parent_id = v_query
      AND status = 0 AND deleted = b'0' FOR UPDATE;
    SELECT id INTO v_update FROM system_menu
    WHERE permission = 'project:monthly-expense:update' AND type = 3 AND parent_id = v_query
      AND status = 0 AND deleted = b'0' FOR UPDATE;
    SELECT id INTO v_confirm FROM system_menu
    WHERE permission = 'project:monthly-expense:confirm' AND type = 3 AND parent_id = v_query
      AND status = 0 AND deleted = b'0' FOR UPDATE;
    IF v_create IS NULL OR v_update IS NULL OR v_confirm IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用授权失败：月费按钮父级、类型或启用状态不符';
    END IF;

    IF JSON_VALID(v_menu_ids) <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用授权失败：套餐111权限列表不是有效JSON';
    END IF;
    IF JSON_TYPE(CAST(v_menu_ids AS JSON)) <> 'ARRAY' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用授权失败：套餐111权限列表不是数组';
    END IF;
    SET v_new_menu_ids = v_menu_ids;
    IF JSON_CONTAINS(v_new_menu_ids, CAST(v_query AS JSON), '$') = 0 THEN
        SET v_new_menu_ids = JSON_ARRAY_APPEND(v_new_menu_ids, '$', v_query);
    END IF;
    IF JSON_CONTAINS(v_new_menu_ids, CAST(v_create AS JSON), '$') = 0 THEN
        SET v_new_menu_ids = JSON_ARRAY_APPEND(v_new_menu_ids, '$', v_create);
    END IF;
    IF JSON_CONTAINS(v_new_menu_ids, CAST(v_update AS JSON), '$') = 0 THEN
        SET v_new_menu_ids = JSON_ARRAY_APPEND(v_new_menu_ids, '$', v_update);
    END IF;
    IF JSON_CONTAINS(v_new_menu_ids, CAST(v_confirm AS JSON), '$') = 0 THEN
        SET v_new_menu_ids = JSON_ARRAY_APPEND(v_new_menu_ids, '$', v_confirm);
    END IF;
    IF CHAR_LENGTH(v_new_menu_ids) > 4096 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用授权失败：套餐111权限列表超出存储长度';
    END IF;
    IF BINARY v_new_menu_ids <> BINARY v_menu_ids THEN
        UPDATE system_tenant_package SET menu_ids = v_new_menu_ids,
            updater = 'PH2-041-approved', update_time = NOW() WHERE id = 111;
    END IF;

    INSERT INTO system_role_menu (role_id, menu_id, tenant_id, creator, updater)
    SELECT r.id, m.id, 166, 'PH2-041-approved', 'PH2-041-approved'
    FROM system_role r CROSS JOIN system_menu m
    WHERE r.id IN (186, 194) AND m.id IN (v_query, v_create, v_update, v_confirm)
      AND NOT EXISTS (SELECT 1 FROM system_role_menu rm
                      WHERE rm.tenant_id = 166 AND rm.role_id = r.id AND rm.menu_id = m.id AND rm.deleted = b'0')
    ORDER BY r.id, m.id;

    SELECT COUNT(*) INTO v_count FROM system_role_menu
    WHERE tenant_id = 166 AND role_id IN (186, 194) AND deleted = b'0'
      AND menu_id IN (v_query, v_create, v_update, v_confirm);
    IF v_count <> 8 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用授权失败：目标角色有效授权存在重复或缺失';
    END IF;
    COMMIT;
    DO RELEASE_LOCK('ph2_041_monthly_expense_grant_20261021');
END$$
DELIMITER ;
CALL ph2_041_monthly_expense_grant_20261021();
DROP PROCEDURE ph2_041_monthly_expense_grant_20261021;
SELECT 'PH2-041月度费用授权完成：仅租户166角色186/194及套餐111，原权限已保留' AS result;
