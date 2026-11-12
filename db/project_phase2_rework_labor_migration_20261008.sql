-- PH2-023：仅增加返工工费日期及修订日期审计，不回填历史业务值。
-- 指定数据库运行；禁止 --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_rework_labor_20261008;
DELIMITER $$
CREATE PROCEDURE project_phase2_rework_labor_20261008()
BEGIN
  DECLARE v_lock INT DEFAULT 0;
  DECLARE v_release INT;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF v_lock = 1 THEN
      SELECT RELEASE_LOCK('project_phase2_rework_labor_20261008') INTO v_release;
    END IF;
    RESIGNAL;
  END;
  IF DATABASE() IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '返工工费迁移失败：未选择数据库';
  END IF;
  SELECT GET_LOCK('project_phase2_rework_labor_20261008', 0) INTO v_lock;
  IF v_lock IS NULL OR v_lock <> 1 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '返工工费迁移失败：已有迁移正在执行';
  END IF;
  IF (SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME IN ('project_rework_record', 'project_cost_revision')
      AND TABLE_TYPE = 'BASE TABLE' AND ENGINE = 'InnoDB') <> 2 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '返工工费迁移失败：返工或成本修订前置表缺失';
  END IF;
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND ((TABLE_NAME = 'project_rework_record' AND COLUMN_NAME = 'fee_date')
        OR (TABLE_NAME = 'project_cost_revision' AND COLUMN_NAME IN ('before_occur_date','after_occur_date')))
      AND (COLUMN_TYPE <> 'date' OR IS_NULLABLE <> 'YES' OR COLUMN_DEFAULT IS NOT NULL OR EXTRA <> '')) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '返工工费迁移失败：已有日期列结构不符合约定';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_rework_record' AND COLUMN_NAME = 'fee_date') THEN
    ALTER TABLE project_rework_record ADD COLUMN fee_date DATE NULL COMMENT '返工工费日期，历史记录不回填';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_cost_revision' AND COLUMN_NAME = 'before_occur_date') THEN
    ALTER TABLE project_cost_revision ADD COLUMN before_occur_date DATE NULL COMMENT '更正前工费日期';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_cost_revision' AND COLUMN_NAME = 'after_occur_date') THEN
    ALTER TABLE project_cost_revision ADD COLUMN after_occur_date DATE NULL COMMENT '更正后工费日期';
  END IF;
  SELECT RELEASE_LOCK('project_phase2_rework_labor_20261008') INTO v_release;
  SET v_lock = 0;
END$$
DELIMITER ;
CALL project_phase2_rework_labor_20261008();
DROP PROCEDURE project_phase2_rework_labor_20261008;
SELECT '返工工费日期结构核对完成；未回填历史数据' AS result;
