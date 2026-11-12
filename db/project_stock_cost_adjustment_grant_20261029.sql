-- PH2-034：仅租户166的已确认15项业务授权、必要项目目录和套餐111；原权限保留。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_034_stock_cost_grant_20261029;
DELIMITER $$
CREATE PROCEDURE ph2_034_stock_cost_grant_20261029()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_project BIGINT DEFAULT NULL;
  DECLARE v_page BIGINT DEFAULT NULL;
  DECLARE v_id BIGINT DEFAULT NULL;
  DECLARE v_menu BIGINT DEFAULT NULL;
  DECLARE v_index INT DEFAULT 0;
  DECLARE v_permission VARCHAR(100);
  DECLARE v_name VARCHAR(50);
  DECLARE v_menu_ids LONGTEXT DEFAULT NULL;
  DECLARE v_new_ids LONGTEXT DEFAULT NULL;
  DECLARE v_value JSON;
  DECLARE v_business_added INT DEFAULT 0;
  DECLARE v_parent_added INT DEFAULT 0;
  DECLARE v_package_added INT DEFAULT 0;
  DECLARE v_message TEXT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 v_message=MESSAGE_TEXT;
    ROLLBACK;
    IF v_lock=1 THEN DO RELEASE_LOCK('ph2_034_stock_cost_grant_20261029'); END IF;
    SET v_message=LEFT(CONCAT('成本调整授权失败：',v_message),128);
    RESIGNAL SET MESSAGE_TEXT=v_message;
  END;
  IF DATABASE() IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='未选择数据库'; END IF;
  SELECT GET_LOCK('ph2_034_stock_cost_grant_20261029',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='同名授权正在执行'; END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN('system_tenant','system_tenant_package','system_role','system_role_menu','system_menu')
      AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')<>5 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='授权基础表缺失或非事务引擎';
  END IF;
  START TRANSACTION;
  SELECT id INTO v_id FROM system_tenant WHERE id=166 AND BINARY name=BINARY 'zxjx'
    AND package_id=111 AND status=0 AND deleted=0 FOR UPDATE;
  IF v_id IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='租户166名称、套餐或状态不符'; END IF;
  SELECT menu_ids INTO v_menu_ids FROM system_tenant_package WHERE id=111 AND status=0 AND deleted=0 FOR UPDATE;
  IF v_menu_ids IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='套餐111缺失、停用或软删除'; END IF;
  WHILE v_index<5 DO
    SET v_id=NULL;
    SELECT id INTO v_id FROM system_role WHERE id=ELT(v_index+1,186,188,191,193,194)
      AND tenant_id=166 AND status=0 AND deleted=0 FOR UPDATE;
    IF v_id IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='目标角色缺失、跨租户、停用或软删除'; END IF;
    SET v_index=v_index+1;
  END WHILE;
  IF (SELECT COUNT(*) FROM system_menu WHERE path='/project')<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='项目目录缺失、重复或软删除冲突'; END IF;
  SELECT id INTO v_project FROM system_menu WHERE BINARY path=BINARY '/project' AND type=1 AND parent_id=0
    AND permission='' AND (component IS NULL OR component='') AND (component_name IS NULL OR component_name='')
    AND status=0 AND deleted=0 FOR UPDATE;
  IF v_project IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='项目父节点必须为启用的纯导航目录'; END IF;
  SET v_index=0;
  WHILE v_index<6 DO
    SET v_permission=CONCAT('project:stock-cost-adjustment:',ELT(v_index+1,'query','create','update','submit','check','finance'));
    SET v_name=ELT(v_index+1,'成本调整','成本调整新增','成本调整编辑','成本调整提交','成本调整仓库核对','成本调整财务审核');
    IF (SELECT COUNT(*) FROM system_menu WHERE permission=v_permission)<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='成本调整六权限缺失或不唯一'; END IF;
    SET v_menu=NULL;
    SELECT id INTO v_menu FROM system_menu WHERE BINARY permission=BINARY v_permission AND BINARY name=BINARY v_name
      AND type=IF(v_index=0,2,3) AND parent_id=IF(v_index=0,v_project,v_page) AND status=0 AND deleted=0 AND visible=1
      AND BINARY path=BINARY IF(v_index=0,'stock-cost-adjustment','')
      AND (BINARY component<=>BINARY IF(v_index=0,'project/stockCostAdjustment/index',NULL))
      AND (BINARY component_name<=>BINARY IF(v_index=0,'ProjectStockCostAdjustment',NULL)) FOR UPDATE;
    IF v_menu IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='成本调整菜单定义或层级不兼容'; END IF;
    IF v_index=0 THEN SET v_page=v_menu; END IF;
    SET v_index=v_index+1;
  END WHILE;
  IF JSON_VALID(v_menu_ids)<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='套餐菜单不是有效JSON'; END IF;
  IF JSON_TYPE(CAST(v_menu_ids AS JSON))<>'ARRAY' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='套餐菜单必须为数组'; END IF;
  SET v_index=0;
  WHILE v_index<JSON_LENGTH(v_menu_ids) DO
    SET v_value=JSON_EXTRACT(v_menu_ids,CONCAT('$[',v_index,']'));
    IF JSON_TYPE(v_value) NOT IN('INTEGER','UNSIGNED INTEGER') OR CAST(v_value AS DECIMAL(20,0))<=0 OR CAST(v_value AS DECIMAL(20,0))>9223372036854775807 THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='套餐菜单项必须为正整数菜单ID';
    END IF;
    SET v_index=v_index+1;
  END WHILE;
  -- Reject unexpected grants instead of revoking, restoring or silently retaining an over-grant.
  IF EXISTS(SELECT 1 FROM system_role_menu rm JOIN system_menu m ON m.id=rm.menu_id
    WHERE rm.tenant_id=166 AND m.permission IN('project:stock-cost-adjustment:query','project:stock-cost-adjustment:create',
      'project:stock-cost-adjustment:update','project:stock-cost-adjustment:submit','project:stock-cost-adjustment:check','project:stock-cost-adjustment:finance')
    AND (rm.deleted<>0 OR NOT(rm.role_id=186 OR rm.role_id IN(188,191,193,194) AND m.permission='project:stock-cost-adjustment:query'
      OR rm.role_id=194 AND m.permission IN('project:stock-cost-adjustment:create','project:stock-cost-adjustment:update','project:stock-cost-adjustment:submit')
      OR rm.role_id=191 AND m.permission='project:stock-cost-adjustment:check' OR rm.role_id=188 AND m.permission='project:stock-cost-adjustment:finance'))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='已有本域授权超出矩阵或存在软删除冲突';
  END IF;
  INSERT INTO system_role_menu(role_id,menu_id,tenant_id,creator,updater)
    SELECT r.id,m.id,166,'PH2-034-approved','PH2-034-approved' FROM system_role r CROSS JOIN system_menu m
    WHERE r.id IN(186,188,191,193,194) AND m.permission IN('project:stock-cost-adjustment:query','project:stock-cost-adjustment:create',
      'project:stock-cost-adjustment:update','project:stock-cost-adjustment:submit','project:stock-cost-adjustment:check','project:stock-cost-adjustment:finance')
      AND (r.id=186 OR m.permission='project:stock-cost-adjustment:query'
        OR r.id=194 AND m.permission IN('project:stock-cost-adjustment:create','project:stock-cost-adjustment:update','project:stock-cost-adjustment:submit')
        OR r.id=191 AND m.permission='project:stock-cost-adjustment:check' OR r.id=188 AND m.permission='project:stock-cost-adjustment:finance')
      AND NOT EXISTS(SELECT 1 FROM system_role_menu rm WHERE rm.tenant_id=166 AND rm.role_id=r.id AND rm.menu_id=m.id AND rm.deleted=0)
    ORDER BY r.id,m.id;
  SET v_business_added=ROW_COUNT();
  INSERT INTO system_role_menu(role_id,menu_id,tenant_id,creator,updater)
    SELECT r.id,v_project,166,'PH2-034-approved','PH2-034-approved' FROM system_role r WHERE r.id IN(186,188,191,193,194)
      AND NOT EXISTS(SELECT 1 FROM system_role_menu rm WHERE rm.tenant_id=166 AND rm.role_id=r.id AND rm.menu_id=v_project AND rm.deleted=0)
    ORDER BY r.id;
  SET v_parent_added=ROW_COUNT();
  IF (SELECT COUNT(*) FROM system_role_menu rm JOIN system_menu m ON m.id=rm.menu_id WHERE rm.tenant_id=166 AND rm.deleted=0
    AND m.permission IN('project:stock-cost-adjustment:query','project:stock-cost-adjustment:create','project:stock-cost-adjustment:update',
      'project:stock-cost-adjustment:submit','project:stock-cost-adjustment:check','project:stock-cost-adjustment:finance'))<>15
    OR (SELECT COUNT(*) FROM system_role_menu WHERE tenant_id=166 AND role_id IN(186,188,191,193,194) AND menu_id=v_project AND deleted=0)<>5 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='目标有效授权重复或精确数量不符';
  END IF;
  SET v_new_ids=v_menu_ids;
  SET v_index=0;
  WHILE v_index<7 DO
    IF v_index=0 THEN SET v_menu=v_project;
    ELSE
      SET v_permission=CONCAT('project:stock-cost-adjustment:',ELT(v_index,'query','create','update','submit','check','finance'));
      SELECT id INTO v_menu FROM system_menu WHERE permission=v_permission;
    END IF;
    IF JSON_CONTAINS(v_new_ids,CAST(v_menu AS JSON),'$')=0 THEN
      SET v_new_ids=JSON_ARRAY_APPEND(v_new_ids,'$',v_menu);
      SET v_package_added=v_package_added+1;
    END IF;
    SET v_index=v_index+1;
  END WHILE;
  IF CHAR_LENGTH(v_new_ids)>4096 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='套餐菜单列表超出4096字符，整笔停止'; END IF;
  IF BINARY v_new_ids<>BINARY v_menu_ids THEN
    UPDATE system_tenant_package SET menu_ids=v_new_ids,updater='PH2-034-approved',update_time=NOW() WHERE id=111;
  END IF;
  COMMIT;
  DO RELEASE_LOCK('ph2_034_stock_cost_grant_20261029');
  SELECT v_business_added AS added_business_role_menus,v_parent_added AS added_parent_role_menus,v_package_added AS added_package_menus;
END$$
DELIMITER ;
CALL ph2_034_stock_cost_grant_20261029();
DROP PROCEDURE ph2_034_stock_cost_grant_20261029;
SELECT '成本调整授权完成：仅指定15项业务权及必要父目录，原业务权限保留' AS result;
