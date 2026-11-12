-- PH2-035：只定义独立初始化按钮，不自动授予角色或套餐。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_035_stock_initialization_permission_20261026;
DELIMITER $$
CREATE PROCEDURE ph2_035_stock_initialization_permission_20261026()
BEGIN
    DECLARE v_lock INT DEFAULT 0;
    DECLARE v_parent BIGINT DEFAULT NULL;
    DECLARE v_project BIGINT DEFAULT NULL;
    DECLARE v_added INT DEFAULT 0;
    DECLARE v_message TEXT;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        GET DIAGNOSTICS CONDITION 1 v_message=MESSAGE_TEXT;
        ROLLBACK;
        IF v_lock=1 THEN DO RELEASE_LOCK('ph2_035_stock_initialization_permission_20261026'); END IF;
        IF v_message LIKE '库存初始化权限迁移失败：%' THEN RESIGNAL;
        ELSE
            SET v_message=LEFT(CONCAT('库存初始化权限迁移失败：数据库执行异常：',v_message),128);
            RESIGNAL SET MESSAGE_TEXT=v_message;
        END IF;
    END;
    IF DATABASE() IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：未选择数据库'; END IF;
    SELECT GET_LOCK('ph2_035_stock_initialization_permission_20261026',0) INTO v_lock;
    IF v_lock IS NULL OR v_lock<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：已有迁移正在执行'; END IF;
    IF NOT EXISTS(SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='system_menu' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：菜单基础表不存在或引擎不符';
    END IF;
    START TRANSACTION;
    IF (SELECT COUNT(*) FROM system_menu WHERE path='/project' AND type=1 AND deleted=0)<>1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：项目目录缺失或不唯一';
    END IF;
    SELECT id INTO v_project FROM system_menu WHERE path='/project' AND type=1
        AND parent_id=0 AND status=0 AND deleted=0 FOR UPDATE;
    IF v_project IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：项目目录未启用或层级不符'; END IF;
    IF (SELECT COUNT(*) FROM system_menu WHERE permission='project:warehouse:query')<>1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：仓库查询菜单缺失或不唯一';
    END IF;
    SELECT id INTO v_parent FROM system_menu WHERE permission='project:warehouse:query'
        AND type=2 AND parent_id=v_project AND path='warehouse' AND component='project/warehouse/index'
        AND component_name='ProjectWarehouse' AND status=0 AND deleted=0 FOR UPDATE;
    IF v_parent IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：仓库查询菜单结构或状态不符'; END IF;
    IF (SELECT COUNT(*) FROM system_menu WHERE permission='project:stock-initialization:create')>1
        OR EXISTS(SELECT 1 FROM system_menu WHERE permission='project:stock-initialization:create'
        AND (BINARY permission<>BINARY 'project:stock-initialization:create'
             OR name<>'库存初始化' OR type<>3 OR parent_id<>v_parent OR status<>0 OR deleted<>0
             OR path IS NULL OR path<>'' OR component IS NOT NULL OR component_name IS NOT NULL)) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='库存初始化权限迁移失败：已有初始化权限不兼容';
    END IF;
    INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '库存初始化','project:stock-initialization:create',3,30,v_parent,'','PH2-035-init','PH2-035-init'
        WHERE NOT EXISTS(SELECT 1 FROM system_menu WHERE permission='project:stock-initialization:create');
    SET v_added=ROW_COUNT();
    COMMIT;
    DO RELEASE_LOCK('ph2_035_stock_initialization_permission_20261026');
    SELECT v_added AS added_menu_permissions;
END$$
DELIMITER ;
CALL ph2_035_stock_initialization_permission_20261026();
DROP PROCEDURE ph2_035_stock_initialization_permission_20261026;
SELECT '库存初始化权限定义完成：未修改角色或套餐授权' AS result;
