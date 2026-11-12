-- PH2-035仓库档案菜单与操作。仅定义权限，不自动赋予角色或租户套餐。
-- PC组件及真实接口可用后执行；不提供停用、删除或初始化动作。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_warehouse_permission_20261022;
DELIMITER $$
CREATE PROCEDURE project_phase2_warehouse_permission_20261022()
BEGIN
  DECLARE v_parent BIGINT;
  DECLARE v_menu BIGINT;
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_warehouse_permission_20261022') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库权限迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_warehouse_permission_20261022',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库权限迁移失败：已有迁移正在执行';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME='system_menu' AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库权限迁移失败：菜单基础表不存在或引擎不符';
  END IF;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库权限迁移失败：项目目录不存在或不唯一';
  END IF;
  SELECT id INTO v_parent FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0';
  IF EXISTS (SELECT 1 FROM system_menu WHERE permission IN
      ('project:warehouse:query','project:warehouse:create','project:warehouse:update')
      GROUP BY permission HAVING COUNT(*) > 1)
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN
      ('project:warehouse:query','project:warehouse:create','project:warehouse:update')
      AND (deleted=b'1' OR status<>0))
    OR EXISTS (SELECT 1 FROM system_menu WHERE parent_id=v_parent AND path='warehouse' AND deleted=b'0'
      AND permission<>'project:warehouse:query') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库权限迁移失败：已有权限或路由冲突，请核对';
  END IF;
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,creator,updater)
    SELECT '仓库管理','project:warehouse:query',2,75,v_parent,'warehouse','ep:house',
      'project/warehouse/index','ProjectWarehouse','PH2-035','PH2-035'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:warehouse:query');
  SELECT id INTO v_menu FROM system_menu WHERE permission='project:warehouse:query';
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '仓库新增','project:warehouse:create',3,10,v_menu,'','PH2-035','PH2-035'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:warehouse:create');
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '仓库编辑','project:warehouse:update',3,20,v_menu,'','PH2-035','PH2-035'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:warehouse:update');
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id=v_menu AND type=2 AND parent_id=v_parent
      AND path='warehouse' AND component='project/warehouse/index' AND component_name='ProjectWarehouse')
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:warehouse:create','project:warehouse:update')
      AND (type<>3 OR parent_id<>v_menu)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '仓库权限迁移失败：已有菜单层级或组件不符';
  END IF;
  COMMIT;
  SELECT RELEASE_LOCK('project_phase2_warehouse_permission_20261022') INTO v_release;
END$$
DELIMITER ;
CALL project_phase2_warehouse_permission_20261022();
DROP PROCEDURE project_phase2_warehouse_permission_20261022;
SELECT '仓库菜单及三项权限已核对；未修改角色与租户套餐授权' AS result;
