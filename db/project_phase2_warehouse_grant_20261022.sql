-- PH2-035：2026-10-22用户确认租户166的管理员186、库管191、经管负责人193、采购194
-- 及套餐111拥有仓库query/create/update三项权限。仅追加缺项及必要项目父目录，不撤销旧权限。
-- 与035/030联动迁移备份后执行；禁止mysql --force，不授权其他角色或未来仓库动作。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_035_warehouse_grant_20261022;
DELIMITER $$
CREATE PROCEDURE ph2_035_warehouse_grant_20261022()
BEGIN
    DECLARE v_lock INT DEFAULT 0;
    DECLARE v_count INT DEFAULT 0;
    DECLARE v_distinct INT DEFAULT 0;
    DECLARE v_tenant BIGINT DEFAULT NULL;
    DECLARE v_role BIGINT DEFAULT NULL;
    DECLARE v_project BIGINT DEFAULT NULL;
    DECLARE v_query BIGINT DEFAULT NULL;
    DECLARE v_create BIGINT DEFAULT NULL;
    DECLARE v_update BIGINT DEFAULT NULL;
    DECLARE v_menu_ids LONGTEXT DEFAULT NULL;
    DECLARE v_new_menu_ids LONGTEXT DEFAULT NULL;
    DECLARE v_role_added INT DEFAULT 0;
    DECLARE v_parent_role_added INT DEFAULT 0;
    DECLARE v_package_added INT DEFAULT 0;
    DECLARE v_parent_package_added INT DEFAULT 0;
    DECLARE v_message TEXT;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        GET DIAGNOSTICS CONDITION 1 v_message = MESSAGE_TEXT;
        ROLLBACK;
        IF v_lock = 1 THEN
            DO RELEASE_LOCK('ph2_035_warehouse_grant_20261022');
        END IF;
        IF v_message LIKE '仓库授权失败：%' THEN
            RESIGNAL;
        ELSE
            SET v_message = LEFT(CONCAT('仓库授权失败：数据库执行异常：', v_message), 128);
            RESIGNAL SET MESSAGE_TEXT = v_message;
        END IF;
    END;
    IF DATABASE() IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：未选择数据库';
    END IF;
    SELECT GET_LOCK('ph2_035_warehouse_grant_20261022', 0) INTO v_lock;
    IF v_lock IS NULL OR v_lock <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：同名授权正在执行，请稍后重试';
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME IN ('system_tenant','system_tenant_package','system_role','system_role_menu','system_menu')
        AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') <> 5 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：租户角色菜单基础表缺失或非事务引擎';
    END IF;
    START TRANSACTION;
    SELECT id INTO v_tenant FROM system_tenant
    WHERE id=166 AND name='zxjx' AND package_id=111 AND status=0 AND deleted=b'0' FOR UPDATE;
    IF v_tenant IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：租户166名称、套餐或启用状态不符';
    END IF;
    SELECT menu_ids INTO v_menu_ids FROM system_tenant_package
    WHERE id=111 AND status=0 AND deleted=b'0' FOR UPDATE;
    IF v_menu_ids IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：套餐111不存在或未启用';
    END IF;
    SELECT id INTO v_role FROM system_role WHERE id=186 AND tenant_id=166 AND status=0 AND deleted=b'0' FOR UPDATE;
    IF v_role IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：管理员角色186租户或启用状态不符';
    END IF;
    SET v_role=NULL;
    SELECT id INTO v_role FROM system_role WHERE id=191 AND tenant_id=166 AND status=0 AND deleted=b'0' FOR UPDATE;
    IF v_role IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：库管角色191租户或启用状态不符';
    END IF;
    SET v_role=NULL;
    SELECT id INTO v_role FROM system_role WHERE id=193 AND tenant_id=166 AND status=0 AND deleted=b'0' FOR UPDATE;
    IF v_role IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：经管负责人角色193租户或启用状态不符';
    END IF;
    SET v_role=NULL;
    SELECT id INTO v_role FROM system_role WHERE id=194 AND tenant_id=166 AND status=0 AND deleted=b'0' FOR UPDATE;
    IF v_role IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：采购角色194租户或启用状态不符';
    END IF;

    SELECT COUNT(*) INTO v_count FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0';
    IF v_count<>1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：项目目录缺失或不唯一';
    END IF;
    SELECT id INTO v_project FROM system_menu
    WHERE path='/project' AND type=1 AND parent_id=0 AND status=0 AND deleted=b'0' FOR UPDATE;
    IF v_project IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：项目目录未启用或不是根目录';
    END IF;
    SELECT COUNT(*),COUNT(DISTINCT permission) INTO v_count,v_distinct FROM system_menu
    WHERE permission IN ('project:warehouse:query','project:warehouse:create','project:warehouse:update');
    IF v_count<>3 OR v_distinct<>3 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：仓库三项权限缺失或不唯一';
    END IF;
    SELECT id INTO v_query FROM system_menu WHERE permission='project:warehouse:query'
      AND type=2 AND parent_id=v_project AND path='warehouse' AND component='project/warehouse/index'
      AND component_name='ProjectWarehouse' AND status=0 AND deleted=b'0' FOR UPDATE;
    IF v_query IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：仓库查询菜单结构或启用状态不符';
    END IF;
    SELECT id INTO v_create FROM system_menu WHERE permission='project:warehouse:create'
      AND type=3 AND parent_id=v_query AND status=0 AND deleted=b'0' FOR UPDATE;
    SELECT id INTO v_update FROM system_menu WHERE permission='project:warehouse:update'
      AND type=3 AND parent_id=v_query AND status=0 AND deleted=b'0' FOR UPDATE;
    IF v_create IS NULL OR v_update IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：仓库按钮父级、类型或启用状态不符';
    END IF;

    IF JSON_VALID(v_menu_ids)<>1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：套餐111权限列表不是有效JSON';
    END IF;
    IF JSON_TYPE(CAST(v_menu_ids AS JSON))<>'ARRAY' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：套餐111权限列表不是数组';
    END IF;
    SET v_new_menu_ids=v_menu_ids;
    IF JSON_CONTAINS(v_new_menu_ids,CAST(v_project AS JSON),'$')=0 THEN
        SET v_new_menu_ids=JSON_ARRAY_APPEND(v_new_menu_ids,'$',v_project);
        SET v_parent_package_added=1;
    END IF;
    IF JSON_CONTAINS(v_new_menu_ids,CAST(v_query AS JSON),'$')=0 THEN
        SET v_new_menu_ids=JSON_ARRAY_APPEND(v_new_menu_ids,'$',v_query);
        SET v_package_added=v_package_added+1;
    END IF;
    IF JSON_CONTAINS(v_new_menu_ids,CAST(v_create AS JSON),'$')=0 THEN
        SET v_new_menu_ids=JSON_ARRAY_APPEND(v_new_menu_ids,'$',v_create);
        SET v_package_added=v_package_added+1;
    END IF;
    IF JSON_CONTAINS(v_new_menu_ids,CAST(v_update AS JSON),'$')=0 THEN
        SET v_new_menu_ids=JSON_ARRAY_APPEND(v_new_menu_ids,'$',v_update);
        SET v_package_added=v_package_added+1;
    END IF;
    IF CHAR_LENGTH(v_new_menu_ids)>4096 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：套餐111权限列表超出存储长度';
    END IF;
    IF BINARY v_new_menu_ids<>BINARY v_menu_ids THEN
        UPDATE system_tenant_package SET menu_ids=v_new_menu_ids,
            updater='PH2-035-approved',update_time=NOW() WHERE id=111;
    END IF;
    INSERT INTO system_role_menu(role_id,menu_id,tenant_id,creator,updater)
    SELECT r.id,m.id,166,'PH2-035-approved','PH2-035-approved'
    FROM system_role r CROSS JOIN system_menu m
    WHERE r.id IN(186,191,193,194) AND m.id IN(v_query,v_create,v_update)
      AND NOT EXISTS(SELECT 1 FROM system_role_menu rm
          WHERE rm.tenant_id=166 AND rm.role_id=r.id AND rm.menu_id=m.id AND rm.deleted=b'0')
    ORDER BY r.id,m.id;
    SET v_role_added=ROW_COUNT();
    INSERT INTO system_role_menu(role_id,menu_id,tenant_id,creator,updater)
    SELECT r.id,v_project,166,'PH2-035-approved','PH2-035-approved' FROM system_role r
    WHERE r.id IN(186,191,193,194)
      AND NOT EXISTS(SELECT 1 FROM system_role_menu rm
          WHERE rm.tenant_id=166 AND rm.role_id=r.id AND rm.menu_id=v_project AND rm.deleted=b'0')
    ORDER BY r.id;
    SET v_parent_role_added=ROW_COUNT();
    SELECT COUNT(*) INTO v_count FROM system_role_menu
    WHERE tenant_id=166 AND role_id IN(186,191,193,194) AND deleted=b'0'
      AND menu_id IN(v_project,v_query,v_create,v_update);
    IF v_count<>16 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库授权失败：目标角色有效授权存在重复或缺失';
    END IF;
    COMMIT;
    DO RELEASE_LOCK('ph2_035_warehouse_grant_20261022');
    SELECT v_role_added AS added_warehouse_role_menus,
        v_parent_role_added AS added_project_role_menus,
        v_package_added AS added_warehouse_package_menus,
        v_parent_package_added AS added_project_package_menus;
END$$
DELIMITER ;
CALL ph2_035_warehouse_grant_20261022();
DROP PROCEDURE ph2_035_warehouse_grant_20261022;
SELECT 'PH2-035仓库授权完成：仅租户166角色186/191/193/194及套餐111，原权限已保留' AS result;
