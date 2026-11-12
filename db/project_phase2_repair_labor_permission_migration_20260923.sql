-- PH2-009：维修工费录入按钮；不新增路由，不自动赋予角色或租户套餐。
-- 必须指定数据库；mysql 批处理运行，禁止 --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_repair_labor_permission_20260923;
DELIMITER $$
CREATE PROCEDURE project_phase2_repair_labor_permission_20260923()
BEGIN
  DECLARE v_parent BIGINT;
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_repair_labor_permission_20260923') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  SELECT GET_LOCK('project_phase2_repair_labor_permission_20260923', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '维修工费权限迁移失败：已有迁移正在执行';
  END IF;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE permission = 'project:base:query'
      AND type = 2 AND deleted = b'0' AND status = 0) <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '维修工费权限迁移失败：项目档案菜单不存在或不唯一';
  END IF;
  SELECT id INTO v_parent FROM system_menu WHERE permission = 'project:base:query'
    AND type = 2 AND deleted = b'0' AND status = 0;
  IF (SELECT COUNT(*) FROM system_menu WHERE permission = 'project:repair-labor:create') > 1
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission = 'project:repair-labor:create'
      AND (deleted = b'1' OR status <> 0 OR type <> 3 OR parent_id <> v_parent
        OR path <> '' OR COALESCE(component,'') <> '')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '维修工费权限迁移失败：已有权限状态或菜单层级冲突';
  END IF;
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '维修工费录入','project:repair-labor:create',3,90,v_parent,'','PH2-009','PH2-009'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission = 'project:repair-labor:create');
  COMMIT;
  SELECT RELEASE_LOCK('project_phase2_repair_labor_permission_20260923') INTO v_release;
  SET v_lock = 0;
END$$
DELIMITER ;
CALL project_phase2_repair_labor_permission_20260923();
DROP PROCEDURE project_phase2_repair_labor_permission_20260923;
SELECT '维修工费录入权限已核对；未修改角色与租户套餐授权' AS result;
