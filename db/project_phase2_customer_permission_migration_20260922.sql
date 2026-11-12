-- PH2-004/005：客户菜单及操作权限。页面与接口可用后执行，不自动赋予任何角色或租户套餐。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_customer_permission_20260922;
DELIMITER $$
CREATE PROCEDURE project_phase2_customer_permission_20260922()
BEGIN
  DECLARE v_parent BIGINT;
  DECLARE v_customer BIGINT;
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_customer_permission_20260922') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  SELECT GET_LOCK('project_phase2_customer_permission_20260922',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '客户权限迁移失败：已有迁移正在执行';
  END IF;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '客户权限迁移失败：项目管理目录不存在或不唯一';
  END IF;
  SELECT id INTO v_parent FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0';
  IF EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:customer:query','project:customer:create','project:customer:update')
      GROUP BY permission HAVING COUNT(*) > 1)
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:customer:query','project:customer:create','project:customer:update')
      AND (deleted=b'1' OR status<>0))
    OR EXISTS (SELECT 1 FROM system_menu WHERE parent_id=v_parent AND path='customer' AND deleted=b'0'
      AND permission<>'project:customer:query') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '客户权限迁移失败：已有权限或路由冲突，请先核对';
  END IF;
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,creator,updater)
    SELECT '客户管理','project:customer:query',2,24,v_parent,'customer','ep:user','project/customer/index','ProjectCustomer','PH2-004','PH2-004'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:customer:query');
  SELECT id INTO v_customer FROM system_menu WHERE permission='project:customer:query';
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '客户新增','project:customer:create',3,10,v_customer,'','PH2-004','PH2-004'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:customer:create');
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '客户编辑','project:customer:update',3,20,v_customer,'','PH2-004','PH2-004'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:customer:update');
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id=v_customer AND type=2 AND parent_id=v_parent
      AND path='customer' AND component='project/customer/index' AND component_name='ProjectCustomer')
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:customer:create','project:customer:update')
      AND (type<>3 OR parent_id<>v_customer)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '客户权限迁移失败：已有菜单层级或组件不符';
  END IF;
  COMMIT;
  SELECT RELEASE_LOCK('project_phase2_customer_permission_20260922') INTO v_release;
END$$
DELIMITER ;
CALL project_phase2_customer_permission_20260922();
DROP PROCEDURE project_phase2_customer_permission_20260922;
SELECT '客户菜单及三项权限已核对；未修改角色与租户套餐授权' AS result;
