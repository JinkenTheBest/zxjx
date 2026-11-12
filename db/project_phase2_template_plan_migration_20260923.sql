-- PH2-013：仅新增模板计划列。旧记录保留NULL，禁止虚构工费、数量或日期。
-- 执行前备份；不使用 --force。重复执行验证定义，不重写历史数据。
SET NAMES utf8mb4;
DELIMITER $$
DROP PROCEDURE IF EXISTS ph2_013_template_plan$$
CREATE PROCEDURE ph2_013_template_plan()
BEGIN
  DECLARE lock_ok INT DEFAULT 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    DO RELEASE_LOCK('zxjx_ph2_013_template_plan');
    RESIGNAL;
  END;
  SELECT GET_LOCK('zxjx_ph2_013_template_plan', 10) INTO lock_ok;
  IF lock_ok <> 1 OR lock_ok IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序模板迁移失败：未取得迁移锁'; END IF;
  IF (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='project_process_template_item') <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序模板迁移失败：缺少模板明细表';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='initial_labor_amount' AND (LOWER(column_type)<>'decimal(18,2)' OR is_nullable<>'YES' OR column_default IS NOT NULL)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序模板迁移失败：initial_labor_amount结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='target_qty' AND (LOWER(column_type)<>'decimal(18,4)' OR is_nullable<>'YES' OR column_default IS NOT NULL)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序模板迁移失败：target_qty结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='plan_start_date' AND (LOWER(column_type)<>'date' OR is_nullable<>'YES' OR column_default IS NOT NULL)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序模板迁移失败：plan_start_date结构不兼容';
  END IF;
  IF EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='plan_finish_date' AND (LOWER(column_type)<>'date' OR is_nullable<>'YES' OR column_default IS NOT NULL)) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='工序模板迁移失败：plan_finish_date结构不兼容';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='initial_labor_amount') THEN
    ALTER TABLE project_process_template_item ADD COLUMN initial_labor_amount decimal(18,2) NULL COMMENT '整道工序初始总工费';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='target_qty') THEN
    ALTER TABLE project_process_template_item ADD COLUMN target_qty decimal(18,4) NULL COMMENT '目标产出数量';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='plan_start_date') THEN
    ALTER TABLE project_process_template_item ADD COLUMN plan_start_date date NULL COMMENT '计划开始日期';
  END IF;
  IF NOT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_process_template_item' AND column_name='plan_finish_date') THEN
    ALTER TABLE project_process_template_item ADD COLUMN plan_finish_date date NULL COMMENT '计划结束日期';
  END IF;
  DO RELEASE_LOCK('zxjx_ph2_013_template_plan');
END$$
CALL ph2_013_template_plan()$$
DROP PROCEDURE ph2_013_template_plan$$
DELIMITER ;
SELECT 'PH2-013 模板计划字段迁移完成' AS result;
