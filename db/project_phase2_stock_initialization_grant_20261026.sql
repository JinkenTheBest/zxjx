-- PH2-035：用户已确认租户166角色186/191/193/194及套餐111具有独立初始化权限。
-- 只追加该按钮，既有父菜单权限作为前置；不自动补授任何其他权限，不撤销历史关联。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_035_stock_initialization_grant_20261026;
DELIMITER $$
CREATE PROCEDURE ph2_035_stock_initialization_grant_20261026()
BEGIN
    DECLARE v_lock INT DEFAULT 0;
    DECLARE v_tenant BIGINT DEFAULT NULL;
    DECLARE v_role BIGINT DEFAULT NULL;
    DECLARE v_project BIGINT DEFAULT NULL;
    DECLARE v_warehouse BIGINT DEFAULT NULL;
    DECLARE v_permission BIGINT DEFAULT NULL;
    DECLARE v_menu_ids LONGTEXT DEFAULT NULL;
    DECLARE v_new_menu_ids LONGTEXT DEFAULT NULL;
    DECLARE v_added INT DEFAULT 0;
    DECLARE v_package_added INT DEFAULT 0;
    DECLARE v_message TEXT;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        GET DIAGNOSTICS CONDITION 1 v_message=MESSAGE_TEXT;
        ROLLBACK;
        IF v_lock=1 THEN DO RELEASE_LOCK('ph2_035_stock_initialization_grant_20261026'); END IF;
        IF v_message LIKE '库存初始化授权失败：%' THEN RESIGNAL;
        ELSE
            SET v_message=LEFT(CONCAT('库存初始化授权失败：数据库执行异常：',v_message),128);
            RESIGNAL SET MESSAGE_TEXT=v_message;
        END IF;
    END;
    IF DATABASE() IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：未选择数据库'; END IF;
    SELECT GET_LOCK('ph2_035_stock_initialization_grant_20261026',0) INTO v_lock;
    IF v_lock IS NULL OR v_lock<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：已有授权正在执行'; END IF;
    IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME IN('system_tenant','system_tenant_package','system_role','system_role_menu','system_menu')
        AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')<>5 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：租户角色菜单基础表缺失或引擎不符';
    END IF;
    START TRANSACTION;
    SELECT id INTO v_tenant FROM system_tenant WHERE id=166 AND name='zxjx' AND package_id=111
        AND status=0 AND deleted=0 FOR UPDATE;
    IF v_tenant IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：租户166名称、套餐或启用状态不符'; END IF;
    SELECT menu_ids INTO v_menu_ids FROM system_tenant_package WHERE id=111 AND status=0 AND deleted=0 FOR UPDATE;
    IF v_menu_ids IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：套餐111不存在或未启用'; END IF;
    SELECT id INTO v_role FROM system_role WHERE id=186 AND tenant_id=166 AND status=0 AND deleted=0 FOR UPDATE;
    IF v_role IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：目标角色租户或启用状态不符'; END IF;
    SET v_role=NULL;
    SELECT id INTO v_role FROM system_role WHERE id=191 AND tenant_id=166 AND status=0 AND deleted=0 FOR UPDATE;
    IF v_role IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：目标角色租户或启用状态不符'; END IF;
    SET v_role=NULL;
    SELECT id INTO v_role FROM system_role WHERE id=193 AND tenant_id=166 AND status=0 AND deleted=0 FOR UPDATE;
    IF v_role IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：目标角色租户或启用状态不符'; END IF;
    SET v_role=NULL;
    SELECT id INTO v_role FROM system_role WHERE id=194 AND tenant_id=166 AND status=0 AND deleted=0 FOR UPDATE;
    IF v_role IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：目标角色租户或启用状态不符'; END IF;
    IF (SELECT COUNT(*) FROM system_menu WHERE path='/project' AND type=1 AND deleted=0)<>1
        OR (SELECT COUNT(*) FROM system_menu WHERE permission='project:warehouse:query')<>1
        OR (SELECT COUNT(*) FROM system_menu WHERE permission='project:stock-initialization:create')<>1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：项目仓库目录或初始化权限缺失或不唯一';
    END IF;
    -- 先用原排序规则发现冲突，再核对原码；不能用BINARY排除冲突后另建/授予重复权限。
    IF EXISTS(SELECT 1 FROM system_menu WHERE permission='project:stock-initialization:create'
        AND BINARY permission<>BINARY 'project:stock-initialization:create') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：初始化权限标识不一致';
    END IF;
    SELECT id INTO v_project FROM system_menu WHERE path='/project' AND type=1 AND parent_id=0 AND status=0 AND deleted=0 FOR UPDATE;
    SELECT id INTO v_warehouse FROM system_menu WHERE permission='project:warehouse:query' AND type=2
        AND parent_id=v_project AND path='warehouse' AND component='project/warehouse/index'
        AND component_name='ProjectWarehouse' AND status=0 AND deleted=0 FOR UPDATE;
    SELECT id INTO v_permission FROM system_menu WHERE permission='project:stock-initialization:create' AND type=3
        AND parent_id=v_warehouse AND status=0 AND deleted=0 AND path='' FOR UPDATE;
    IF v_project IS NULL OR v_warehouse IS NULL OR v_permission IS NULL THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：项目仓库目录或初始化权限结构不符';
    END IF;
    -- 不用总数代替逐角色检查：任意角色缺一条或重复都拒绝。
    IF EXISTS(SELECT 1 FROM system_role r WHERE r.id IN(186,191,193,194)
        AND ((SELECT COUNT(*) FROM system_role_menu rm WHERE rm.tenant_id=166 AND rm.role_id=r.id AND rm.menu_id=v_project AND rm.deleted=0)<>1
          OR (SELECT COUNT(*) FROM system_role_menu rm WHERE rm.tenant_id=166 AND rm.role_id=r.id AND rm.menu_id=v_warehouse AND rm.deleted=0)<>1)) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：目标角色原仓库入口授权缺失或重复';
    END IF;
    IF EXISTS(SELECT 1 FROM system_role_menu WHERE menu_id=v_permission AND deleted=0
        AND (tenant_id<>166 OR role_id NOT IN(186,191,193,194)))
        OR EXISTS(SELECT 1 FROM system_role_menu WHERE menu_id=v_permission AND deleted=0
            GROUP BY tenant_id,role_id HAVING COUNT(*)>1) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：初始化角色授权存在重复或范围冲突';
    END IF;
    IF JSON_VALID(v_menu_ids)<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：套餐111权限列表不是有效数组'; END IF;
    IF JSON_TYPE(CAST(v_menu_ids AS JSON))<>'ARRAY' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：套餐111权限列表不是有效数组'; END IF;
    IF JSON_CONTAINS(v_menu_ids,CAST(v_project AS JSON),'$')=0 OR JSON_CONTAINS(v_menu_ids,CAST(v_warehouse AS JSON),'$')=0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：套餐111原仓库入口权限缺失';
    END IF;
    SET v_new_menu_ids=v_menu_ids;
    IF JSON_CONTAINS(v_new_menu_ids,CAST(v_permission AS JSON),'$')=0 THEN
        SET v_new_menu_ids=JSON_ARRAY_APPEND(v_new_menu_ids,'$',v_permission);
        SET v_package_added=1;
    END IF;
    IF CHAR_LENGTH(v_new_menu_ids)>4096 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：套餐111权限列表超出存储长度'; END IF;
    IF BINARY v_new_menu_ids<>BINARY v_menu_ids THEN
        UPDATE system_tenant_package SET menu_ids=v_new_menu_ids,updater='PH2-035-init',update_time=NOW() WHERE id=111;
    END IF;
    INSERT INTO system_role_menu(role_id,menu_id,tenant_id,creator,updater)
    SELECT r.id,v_permission,166,'PH2-035-init','PH2-035-init' FROM system_role r
    WHERE r.id IN(186,191,193,194) AND NOT EXISTS(SELECT 1 FROM system_role_menu rm
        WHERE rm.role_id=r.id AND rm.menu_id=v_permission AND rm.tenant_id=166 AND rm.deleted=0)
    ORDER BY r.id;
    SET v_added=ROW_COUNT();
    IF EXISTS(SELECT 1 FROM system_role r WHERE r.id IN(186,191,193,194)
        AND (SELECT COUNT(*) FROM system_role_menu rm WHERE rm.tenant_id=166 AND rm.role_id=r.id
            AND rm.menu_id=v_permission AND rm.deleted=0)<>1) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化授权失败：目标角色初始化授权核验不通过';
    END IF;
    COMMIT;
    DO RELEASE_LOCK('ph2_035_stock_initialization_grant_20261026');
    SELECT v_added AS added_role_permissions,v_package_added AS added_package_permissions;
END$$
DELIMITER ;
CALL ph2_035_stock_initialization_grant_20261026();
DROP PROCEDURE ph2_035_stock_initialization_grant_20261026;
SELECT '库存初始化授权完成：仅租户166角色186/191/193/194与套餐111，原权限保持' AS result;
