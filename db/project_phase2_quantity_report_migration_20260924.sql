-- PH2-016：新报工只要求数量；允许工时及补充工作内容为空，历史值保持原样。
SET NAMES utf8mb4;
DELIMITER $$
DROP PROCEDURE IF EXISTS ph2_016_quantity_report$$
CREATE PROCEDURE ph2_016_quantity_report()
BEGIN
  DECLARE lock_ok INT DEFAULT 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    DO RELEASE_LOCK('zxjx_ph2_016_quantity_report');
    RESIGNAL;
  END;
  SELECT GET_LOCK('zxjx_ph2_016_quantity_report', 10) INTO lock_ok;
  IF lock_ok <> 1 OR lock_ok IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='数量报工迁移失败：未取得迁移锁'; END IF;
  IF (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE()
      AND table_name='project_work_report' AND ((column_name='work_hours' AND LOWER(column_type)='decimal(10,4)')
      OR (column_name='report_content' AND LOWER(column_type)='varchar(1000)')) AND column_default IS NULL) <> 2 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='数量报工迁移失败：工时或工作内容列缺失或结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_work_report'
      AND column_name IN ('work_hours','report_content') AND is_nullable='NO') THEN
    ALTER TABLE project_work_report
      MODIFY COLUMN work_hours DECIMAL(10,4) NULL COMMENT '工时',
      MODIFY COLUMN report_content VARCHAR(1000) NULL COMMENT '工作内容';
  END IF;
  DO RELEASE_LOCK('zxjx_ph2_016_quantity_report');
END$$
CALL ph2_016_quantity_report()$$
DROP PROCEDURE ph2_016_quantity_report$$
DELIMITER ;
SELECT 'PH2-016 数量报工迁移完成，历史值未改写' AS result;
