-- PH2-076：采购独立入口，复用已有计划权限及相同菜单授权范围。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_purchase_page_20261010;
DELIMITER $$
CREATE PROCEDURE project_phase2_purchase_page_20261010()
BEGIN
  DECLARE v_source BIGINT;
  DECLARE v_target BIGINT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE component='project/planApproval/index' AND deleted=0 AND type=2) <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='采购菜单迁移失败：计划入口不唯一';
  END IF;
  SELECT id INTO v_source FROM system_menu WHERE component='project/planApproval/index' AND deleted=0 AND type=2;
  IF EXISTS (SELECT 1 FROM system_menu WHERE path='purchase-approval' AND deleted=0 AND component<>'project/purchaseApproval/index') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='采购菜单迁移失败：路径已被占用';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE component='project/purchaseApproval/index' AND deleted=0) THEN
    INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,status,visible,keep_alive,always_show,creator,updater)
    SELECT '采购审批',permission,2,sort+1,parent_id,'purchase-approval','ep:shopping-cart','project/purchaseApproval/index','ProjectPurchaseApproval',status,visible,keep_alive,always_show,'PH2-076','PH2-076'
    FROM system_menu WHERE id=v_source;
  END IF;
  IF (SELECT COUNT(*) FROM system_menu WHERE component='project/purchaseApproval/index' AND deleted=0) <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='采购菜单迁移失败：采购入口不唯一';
  END IF;
  SELECT id INTO v_target FROM system_menu WHERE component='project/purchaseApproval/index' AND deleted=0;
  INSERT INTO system_role_menu(role_id,menu_id,tenant_id,creator,updater)
  SELECT source.role_id,v_target,source.tenant_id,'PH2-076','PH2-076'
  FROM system_role_menu source WHERE source.menu_id=v_source AND source.deleted=0
    AND NOT EXISTS(SELECT 1 FROM system_role_menu target WHERE target.role_id=source.role_id AND target.menu_id=v_target AND target.tenant_id=source.tenant_id AND target.deleted=0);
  UPDATE system_tenant_package SET menu_ids=JSON_ARRAY_APPEND(menu_ids,'$',v_target),updater='PH2-076'
  WHERE deleted=0 AND JSON_CONTAINS(menu_ids,CAST(v_source AS JSON),'$')
    AND NOT JSON_CONTAINS(menu_ids,CAST(v_target AS JSON),'$');
  -- 普通计划配置故意不创建、不绑定；采购继续沿用project_plan_approval绑定。
  COMMIT;
  SELECT v_source AS source_menu_id,v_target AS purchase_menu_id;
END$$
DELIMITER ;
CALL project_phase2_purchase_page_20261010();
DROP PROCEDURE project_phase2_purchase_page_20261010;
