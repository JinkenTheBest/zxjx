-- PH2-075：原维修工费录入按钮升级为独立页面，保留菜单ID、权限和全部授权关系。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_repair_labor_page_20261010;
DELIMITER $$
CREATE PROCEDURE project_phase2_repair_labor_page_20261010()
BEGIN
  DECLARE v_parent BIGINT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE permission='project:base:query' AND deleted=0 AND type=2) <> 1
      OR (SELECT COUNT(*) FROM system_menu WHERE permission='project:repair-labor:create' AND deleted=0 AND status=0) <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='维修工费菜单迁移失败：前置菜单不唯一或未启用';
  END IF;
  SELECT parent_id INTO v_parent FROM system_menu WHERE permission='project:base:query' AND deleted=0 AND type=2;
  IF EXISTS (SELECT 1 FROM system_menu WHERE parent_id=v_parent AND path='repair-labor'
      AND permission<>'project:repair-labor:create' AND deleted=0) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='维修工费菜单迁移失败：目标路径已被其它菜单占用';
  END IF;
  UPDATE system_menu SET name='维修工费',type=2,parent_id=v_parent,path='repair-labor',
      component='project/repairLabor/index',component_name='ProjectRepairLaborPage',
      icon='ep:money',visible=b'1',sort=95,updater='PH2-075'
    WHERE permission='project:repair-labor:create' AND deleted=0;
  COMMIT;
END$$
DELIMITER ;
CALL project_phase2_repair_labor_page_20261010();
DROP PROCEDURE project_phase2_repair_labor_page_20261010;
-- 已运行服务执行SQL后需刷新菜单缓存；本地优先使用/system/menu/update更新同一菜单。
