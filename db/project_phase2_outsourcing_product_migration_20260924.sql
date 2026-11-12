-- PH2-039/040：产品来自项目；旧物料快照保留，不回写历史库存、成本或产品。
SET NAMES utf8mb4;
DELIMITER $$
DROP PROCEDURE IF EXISTS ph2_039_project_product$$
CREATE PROCEDURE ph2_039_project_product()
BEGIN
  DECLARE lock_ok INT DEFAULT 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    DO RELEASE_LOCK('zxjx_ph2_039_project_product');
    RESIGNAL;
  END;
  SELECT GET_LOCK('zxjx_ph2_039_project_product', 10) INTO lock_ok;
  IF lock_ok <> 1 OR lock_ok IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：未取得迁移锁'; END IF;
  IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN ('project_outsourcing_order','project_outsourcing_order_item','project_outsourcing_issue_item','project_outsourcing_receipt_item')) <> 4 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：缺少订单或收发明细表';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='material_id' AND data_type='bigint' AND column_type NOT LIKE '%unsigned%' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：order_item.material_id结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='material_code_snapshot' AND column_type='varchar(64)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：order_item.material_code_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='material_name_snapshot' AND column_type='varchar(200)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：order_item.material_name_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='unit_snapshot' AND column_type='varchar(32)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：order_item.unit_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='material_id' AND data_type='bigint' AND column_type NOT LIKE '%unsigned%' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：issue_item.material_id结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='material_code_snapshot' AND column_type='varchar(64)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：issue_item.material_code_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='material_name_snapshot' AND column_type='varchar(200)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：issue_item.material_name_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='unit_snapshot' AND column_type='varchar(32)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：issue_item.unit_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='material_id' AND data_type='bigint' AND column_type NOT LIKE '%unsigned%' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：receipt_item.material_id结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='material_code_snapshot' AND column_type='varchar(64)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：receipt_item.material_code_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='material_name_snapshot' AND column_type='varchar(200)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：receipt_item.material_name_snapshot结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='unit_snapshot' AND column_type='varchar(32)' AND extra='') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：receipt_item.unit_snapshot结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='product_name_snapshot' AND (column_type<>'varchar(200)' OR is_nullable<>'YES' OR column_default IS NOT NULL OR extra<>'')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：product_name_snapshot结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='product_qty_snapshot' AND (column_type<>'decimal(18,4)' OR is_nullable<>'YES' OR column_default IS NOT NULL OR extra<>'')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：product_qty_snapshot结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='product_unit_snapshot' AND (column_type<>'varchar(32)' OR is_nullable<>'YES' OR column_default IS NOT NULL OR extra<>'')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协项目产品迁移失败：product_unit_snapshot结构不兼容';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='product_name_snapshot') THEN
    ALTER TABLE project_outsourcing_order ADD COLUMN product_name_snapshot VARCHAR(200) NULL COMMENT '关联项目产品快照；历史单不回填';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='product_qty_snapshot') THEN
    ALTER TABLE project_outsourcing_order ADD COLUMN product_qty_snapshot DECIMAL(18,4) NULL COMMENT '关联项目产品快照；历史单不回填';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='product_unit_snapshot') THEN
    ALTER TABLE project_outsourcing_order ADD COLUMN product_unit_snapshot VARCHAR(32) NULL COMMENT '关联项目产品快照；历史单不回填';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='material_id' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_order_item MODIFY COLUMN material_id BIGINT NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='material_code_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_order_item MODIFY COLUMN material_code_snapshot VARCHAR(64) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='material_name_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_order_item MODIFY COLUMN material_name_snapshot VARCHAR(200) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order_item' AND column_name='unit_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_order_item MODIFY COLUMN unit_snapshot VARCHAR(32) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='material_id' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_issue_item MODIFY COLUMN material_id BIGINT NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='material_code_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_issue_item MODIFY COLUMN material_code_snapshot VARCHAR(64) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='material_name_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_issue_item MODIFY COLUMN material_name_snapshot VARCHAR(200) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='unit_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_issue_item MODIFY COLUMN unit_snapshot VARCHAR(32) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='material_id' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_receipt_item MODIFY COLUMN material_id BIGINT NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='material_code_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_receipt_item MODIFY COLUMN material_code_snapshot VARCHAR(64) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='material_name_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_receipt_item MODIFY COLUMN material_name_snapshot VARCHAR(200) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_receipt_item' AND column_name='unit_snapshot' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_receipt_item MODIFY COLUMN unit_snapshot VARCHAR(32) NULL COMMENT '历史快照保留；项目产品不要求物料档案';
  END IF;
  DO RELEASE_LOCK('zxjx_ph2_039_project_product');
END$$
CALL ph2_039_project_product()$$
DROP PROCEDURE ph2_039_project_product$$
DELIMITER ;
SELECT 'PH2-039/040 外协项目产品迁移完成' AS result;
