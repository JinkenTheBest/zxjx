-- PH2-039：历史单只读，新单由服务端明确写入virtual_flow=1；不迁移库存或成本。
SET NAMES utf8mb4;
DELIMITER $$
DROP PROCEDURE IF EXISTS ph2_039_virtual_flow$$
CREATE PROCEDURE ph2_039_virtual_flow()
BEGIN
  DECLARE lock_ok INT DEFAULT 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    DO RELEASE_LOCK('zxjx_ph2_039_virtual_flow');
    RESIGNAL;
  END;
  SELECT GET_LOCK('zxjx_ph2_039_virtual_flow', 10) INTO lock_ok;
  IF lock_ok <> 1 OR lock_ok IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协虚拟收发迁移失败：未取得迁移锁'; END IF;
  IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN ('project_outsourcing_order','project_outsourcing_issue_item')) <> 2 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协虚拟收发迁移失败：缺少订单或发出明细表';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='virtual_flow' AND (data_type<>'bit' OR column_type<>'bit(1)' OR is_nullable<>'NO' OR column_default IS NULL OR column_default<>"b'0'")) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协虚拟收发迁移失败：virtual_flow结构不兼容';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='source_warehouse_code' AND column_type='varchar(64)') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='外协虚拟收发迁移失败：原仓库字段结构不兼容';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_order' AND column_name='virtual_flow') THEN
    ALTER TABLE project_outsourcing_order ADD COLUMN virtual_flow BIT(1) NOT NULL DEFAULT b'0' COMMENT '新虚拟维修流程；历史单只读';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_outsourcing_issue_item' AND column_name='source_warehouse_code' AND is_nullable='NO') THEN
    ALTER TABLE project_outsourcing_issue_item MODIFY COLUMN source_warehouse_code VARCHAR(64) NULL COMMENT '历史来源仓库；新虚拟发出不填写';
  END IF;
  DO RELEASE_LOCK('zxjx_ph2_039_virtual_flow');
END$$
CALL ph2_039_virtual_flow()$$
DROP PROCEDURE ph2_039_virtual_flow$$
DELIMITER ;
SELECT 'PH2-039 外协虚拟维修字段迁移完成' AS result;
