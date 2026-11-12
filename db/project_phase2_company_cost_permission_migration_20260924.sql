-- PH2-046/047：公司成本菜单及操作权限。页面与接口可用后执行，不自动赋予任何角色或租户套餐。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_company_cost_permission_20260924;
DELIMITER $$
CREATE PROCEDURE project_phase2_company_cost_permission_20260924()
BEGIN
  DECLARE v_parent BIGINT;
  DECLARE v_company_cost BIGINT;
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_company_cost_permission_20260924') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  SELECT GET_LOCK('project_phase2_company_cost_permission_20260924',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司成本权限迁移失败：已有迁移正在执行';
  END IF;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司成本权限迁移失败：项目管理目录不存在或不唯一';
  END IF;
  SELECT id INTO v_parent FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0';
  IF EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:company-cost:query','project:company-cost:create')
      GROUP BY permission HAVING COUNT(*) > 1)
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:company-cost:query','project:company-cost:create')
      AND (deleted=b'1' OR status<>0))
    OR EXISTS (SELECT 1 FROM system_menu WHERE parent_id=v_parent AND path='company-cost' AND deleted=b'0'
      AND permission<>'project:company-cost:query') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司成本权限迁移失败：已有权限或路由冲突，请先核对';
  END IF;
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,creator,updater)
    SELECT '公司成本管理','project:company-cost:query',2,80,v_parent,'company-cost','ep:coin','project/companyCost/index','ProjectCompanyCost','PH2-046','PH2-046'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:company-cost:query');
  SELECT id INTO v_company_cost FROM system_menu WHERE permission='project:company-cost:query';
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '公司成本新增','project:company-cost:create',3,10,v_company_cost,'','PH2-046','PH2-046'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:company-cost:create');
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id=v_company_cost AND type=2 AND parent_id=v_parent
      AND path='company-cost' AND component='project/companyCost/index' AND component_name='ProjectCompanyCost')
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:company-cost:create')
      AND (type<>3 OR parent_id<>v_company_cost)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '公司成本权限迁移失败：已有菜单层级或组件不符';
  END IF;
  COMMIT;
  SELECT RELEASE_LOCK('project_phase2_company_cost_permission_20260924') INTO v_release;
END$$
DELIMITER ;
CALL project_phase2_company_cost_permission_20260924();
DROP PROCEDURE project_phase2_company_cost_permission_20260924;
SELECT '公司成本菜单及两项权限已核对；未修改角色与租户套餐授权' AS result;
