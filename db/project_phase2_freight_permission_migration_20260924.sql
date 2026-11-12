-- PH2-049/050：运费菜单及操作权限。页面与接口可用后执行，不自动赋予任何角色或租户套餐。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_freight_permission_20260924;
DELIMITER $$
CREATE PROCEDURE project_phase2_freight_permission_20260924()
BEGIN
  DECLARE v_parent BIGINT;
  DECLARE v_freight BIGINT;
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_freight_permission_20260924') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  SELECT GET_LOCK('project_phase2_freight_permission_20260924',0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '运费权限迁移失败：已有迁移正在执行';
  END IF;
  START TRANSACTION;
  IF (SELECT COUNT(*) FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '运费权限迁移失败：项目管理目录不存在或不唯一';
  END IF;
  SELECT id INTO v_parent FROM system_menu WHERE path='/project' AND type=1 AND deleted=b'0';
  IF EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:freight:query','project:freight:create')
      GROUP BY permission HAVING COUNT(*) > 1)
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:freight:query','project:freight:create')
      AND (deleted=b'1' OR status<>0))
    OR EXISTS (SELECT 1 FROM system_menu WHERE parent_id=v_parent AND path='freight' AND deleted=b'0'
      AND permission<>'project:freight:query') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '运费权限迁移失败：已有权限或路由冲突，请先核对';
  END IF;
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,icon,component,component_name,creator,updater)
    SELECT '运费管理','project:freight:query',2,80,v_parent,'freight','ep:van','project/freight/index','ProjectFreight','PH2-049','PH2-049'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:freight:query');
  SELECT id INTO v_freight FROM system_menu WHERE permission='project:freight:query';
  INSERT INTO system_menu(name,permission,type,sort,parent_id,path,creator,updater)
    SELECT '运费新增','project:freight:create',3,10,v_freight,'','PH2-049','PH2-049'
    WHERE NOT EXISTS (SELECT 1 FROM system_menu WHERE permission='project:freight:create');
  IF NOT EXISTS (SELECT 1 FROM system_menu WHERE id=v_freight AND type=2 AND parent_id=v_parent
      AND path='freight' AND component='project/freight/index' AND component_name='ProjectFreight')
    OR EXISTS (SELECT 1 FROM system_menu WHERE permission IN ('project:freight:create')
      AND (type<>3 OR parent_id<>v_freight)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '运费权限迁移失败：已有菜单层级或组件不符';
  END IF;
  COMMIT;
  SELECT RELEASE_LOCK('project_phase2_freight_permission_20260924') INTO v_release;
END$$
DELIMITER ;
CALL project_phase2_freight_permission_20260924();
DROP PROCEDURE project_phase2_freight_permission_20260924;
SELECT '运费菜单及两项权限已核对；未修改角色与租户套餐授权' AS result;
