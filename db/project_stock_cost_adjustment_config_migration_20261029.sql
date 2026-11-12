-- PH2-034：仅定义六个权限及租户166的独立待配置对象；不授权、不部署流程、不指定人。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_034_stock_cost_config_20261029;
DELIMITER $$
CREATE PROCEDURE ph2_034_stock_cost_config_20261029()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_project BIGINT DEFAULT NULL;
  DECLARE v_page BIGINT DEFAULT NULL;
  DECLARE v_tenant BIGINT DEFAULT NULL;
  DECLARE v_index INT DEFAULT 0;
  DECLARE v_parent BIGINT;
  DECLARE v_type INT;
  DECLARE v_permission VARCHAR(100);
  DECLARE v_name VARCHAR(50);
  DECLARE v_path VARCHAR(200);
  DECLARE v_component VARCHAR(255);
  DECLARE v_component_name VARCHAR(255);
  DECLARE v_added INT DEFAULT 0;
  DECLARE v_object_added INT DEFAULT 0;
  DECLARE v_message TEXT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 v_message=MESSAGE_TEXT;
    ROLLBACK;
    IF v_lock=1 THEN DO RELEASE_LOCK('ph2_034_stock_cost_config_20261029'); END IF;
    SET v_message=LEFT(CONCAT('成本调整配置失败：',v_message),128);
    RESIGNAL SET MESSAGE_TEXT=v_message;
  END;
  IF DATABASE() IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='未选择数据库'; END IF;
  SELECT GET_LOCK('ph2_034_stock_cost_config_20261029',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock<>1 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='同名迁移正在执行'; END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
      AND TABLE_NAME IN('system_menu','system_tenant','project_object_def') AND TABLE_TYPE='BASE TABLE' AND ENGINE='InnoDB')<>3 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='配置基础表缺失或非事务引擎';
  END IF;
  START TRANSACTION;
  SELECT id INTO v_tenant FROM system_tenant WHERE id=166 AND BINARY name=BINARY 'zxjx'
    AND package_id=111 AND status=0 AND deleted=0 FOR UPDATE;
  IF v_tenant IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='租户166名称、套餐或状态不符'; END IF;
  IF (SELECT COUNT(*) FROM system_menu WHERE path='/project')<>1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='项目根目录缺失、重复或软删除冲突';
  END IF;
  SELECT id INTO v_project FROM system_menu WHERE BINARY path=BINARY '/project' AND type=1
    AND parent_id=0 AND status=0 AND deleted=0 AND permission=''
    AND (component IS NULL OR component='') AND (component_name IS NULL OR component_name='') FOR UPDATE;
  IF v_project IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='项目父节点必须为启用的纯导航目录'; END IF;
  IF EXISTS(SELECT 1 FROM system_menu WHERE
      (path='stock-cost-adjustment' AND parent_id=v_project OR component='project/stockCostAdjustment/index'
       OR component_name='ProjectStockCostAdjustment') AND permission<>'project:stock-cost-adjustment:query') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='成本调整路由或组件被其它菜单占用';
  END IF;
  WHILE v_index<6 DO
    SET v_permission=CONCAT('project:stock-cost-adjustment:',ELT(v_index+1,'query','create','update','submit','check','finance'));
    SET v_name=ELT(v_index+1,'成本调整','成本调整新增','成本调整编辑','成本调整提交','成本调整仓库核对','成本调整财务审核');
    SET v_type=IF(v_index=0,2,3);
    SET v_parent=IF(v_index=0,v_project,v_page);
    SET v_path=IF(v_index=0,'stock-cost-adjustment','');
    SET v_component=IF(v_index=0,'project/stockCostAdjustment/index',NULL);
    SET v_component_name=IF(v_index=0,'ProjectStockCostAdjustment',NULL);
    IF (SELECT COUNT(*) FROM system_menu WHERE permission=v_permission)>1 OR EXISTS(
      SELECT 1 FROM system_menu WHERE permission=v_permission AND
      (BINARY permission<>BINARY v_permission OR BINARY name<>BINARY v_name OR type<>v_type OR parent_id<>v_parent
       OR NOT(BINARY path<=>BINARY v_path) OR NOT(BINARY component<=>BINARY v_component)
       OR NOT(BINARY component_name<=>BINARY v_component_name) OR status<>0 OR deleted<>0 OR visible<>1)) THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='同名权限重复、软删除或菜单定义不兼容';
    END IF;
    INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,creator,updater)
      SELECT v_name,v_permission,v_type,IF(v_index=0,76,v_index*10),v_parent,v_path,
             IF(v_index=0,'ep:money','#'),v_component,v_component_name,'PH2-034-config','PH2-034-config'
      WHERE NOT EXISTS(SELECT 1 FROM system_menu WHERE permission=v_permission);
    SET v_added=v_added+ROW_COUNT();
    IF v_index=0 THEN SELECT id INTO v_page FROM system_menu WHERE permission=v_permission FOR UPDATE; END IF;
    SET v_index=v_index+1;
  END WHILE;
  IF (SELECT COUNT(*) FROM project_object_def WHERE tenant_id=166 AND object_code='project_stock_cost_adjustment')>1
    OR EXISTS(SELECT 1 FROM project_object_def WHERE tenant_id=166 AND object_code='project_stock_cost_adjustment'
       AND (BINARY object_code<>BINARY 'project_stock_cost_adjustment' OR NOT(BINARY table_name<=>BINARY 'project_stock_cost_adjustment')
            OR object_type<>1 OR deleted<>0 OR enable_process NOT IN(0,1) OR status NOT IN(0,1))) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='独立对象重复、软删除或物理定义不兼容';
  END IF;
  -- Compatible existing objects retain every value, including a later user binding or disabled status.
  INSERT INTO project_object_def(object_code,object_name,table_name,object_type,enable_process,default_process_key,status,remark,creator,updater,tenant_id)
    SELECT 'project_stock_cost_adjustment','成本调整单','project_stock_cost_adjustment',1,0,NULL,0,
           '待配置独立成本调整流程；不自动绑定流程或办理人','PH2-034-config','PH2-034-config',166
    WHERE NOT EXISTS(SELECT 1 FROM project_object_def WHERE tenant_id=166 AND object_code='project_stock_cost_adjustment');
  SET v_object_added=ROW_COUNT();
  COMMIT;
  DO RELEASE_LOCK('ph2_034_stock_cost_config_20261029');
  SELECT v_added AS added_menu_permissions,v_object_added AS added_pending_objects;
END$$
DELIMITER ;
CALL ph2_034_stock_cost_config_20261029();
DROP PROCEDURE ph2_034_stock_cost_config_20261029;
SELECT '成本调整配置完成：未修改角色套餐，未部署或绑定流程' AS result;
