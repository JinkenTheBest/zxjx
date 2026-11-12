-- PH2-041：财务月度费用菜单与动作。仅建权限定义，不自动赋予角色或租户套餐。
-- PC组件及真实接口可用后执行；财务分组由现有businessMenu负责。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_monthly_expense_permission_20261021;
DELIMITER $$
CREATE PROCEDURE project_phase2_monthly_expense_permission_20261021()
BEGIN
  DECLARE v_parent BIGINT;
  DECLARE v_menu BIGINT;
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_monthly_expense_permission_20261021') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  SELECT GET_LOCK('project_phase2_monthly_expense_permission_20261021',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用权限迁移失败：已有迁移正在执行';
  END IF;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用权限迁移失败：项目目录不存在或不唯一';
  END IF;
  SELECT id INTO v_parent FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0';
  IF EXISTS (SELECT 1 FROM system_menu WHERE permission IN
      ('project:monthly-expense:query','project:monthly-expense:create','project:monthly-expense:update','project:monthly-expense:confirm')
      GROUP BY permission HAVING COUNT(*) > 1)
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN
      ('project:monthly-expense:query','project:monthly-expense:create','project:monthly-expense:update','project:monthly-expense:confirm')
      AND (deleted=b'1' OR status<>0))
    OR EXISTS (SELECT 1 FROM system_menu WHERE parent_id=v_parent AND path='monthly-expense' AND deleted=b'0'
      AND permission<>'project:monthly-expense:query') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用权限迁移失败：已有权限或路由冲突，请核对';
  END IF;
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,creator,updater)
    SELECT '月度费用','project:monthly-expense:query',2,79,v_parent,'monthly-expense','ep:calendar',
      'project/monthlyExpense/index','ProjectMonthlyExpense','PH2-041','PH2-041'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:monthly-expense:query');
  SELECT id INTO v_menu FROM system_menu WHERE permission='project:monthly-expense:query';
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '月度费用录入','project:monthly-expense:create',3,10,v_menu,'','PH2-041','PH2-041'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:monthly-expense:create');
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '月度费用修改','project:monthly-expense:update',3,20,v_menu,'','PH2-041','PH2-041'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:monthly-expense:update');
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '月度费用确认','project:monthly-expense:confirm',3,30,v_menu,'','PH2-041','PH2-041'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:monthly-expense:confirm');
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id=v_menu AND type=2 AND parent_id=v_parent
      AND path='monthly-expense' AND component='project/monthlyExpense/index' AND component_name='ProjectMonthlyExpense')
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN
      ('project:monthly-expense:create','project:monthly-expense:update','project:monthly-expense:confirm')
      AND (type<>3 OR parent_id<>v_menu)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '月度费用权限迁移失败：已有菜单层级或组件不符';
  END IF;
  COMMIT;
  SELECT RELEASE_LOCK('project_phase2_monthly_expense_permission_20261021') INTO v_release;
END$$
DELIMITER ;
CALL project_phase2_monthly_expense_permission_20261021();
DROP PROCEDURE project_phase2_monthly_expense_permission_20261021;
SELECT '月度费用菜单及四项权限已核对；未修改角色与租户套餐授权' AS result;
