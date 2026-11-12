-- PH2-074：项目选填回厂日期；指定数据库执行，禁止 --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS project_phase2_return_date_20261010;
DELIMITER $$
CREATE PROCEDURE project_phase2_return_date_20261010()
BEGIN
  IF DATABASE() IS NULL OR NOT EXISTS (SELECT 1 FROM information_schema.TABLES
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'project_base' AND TABLE_TYPE = 'BASE TABLE') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '回厂日期迁移失败：未选择数据库或项目表不存在';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_base' AND COLUMN_NAME = 'return_to_factory_date') THEN
    ALTER TABLE project_base ADD COLUMN return_to_factory_date DATE NULL COMMENT '回厂日期';
  ELSEIF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'project_base' AND COLUMN_NAME = 'return_to_factory_date'
      AND DATA_TYPE = 'date' AND IS_NULLABLE = 'YES' AND COLUMN_DEFAULT IS NULL AND EXTRA = '') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '回厂日期迁移失败：已有字段结构不符合可空日期要求';
  END IF;
END$$
DELIMITER ;
CALL project_phase2_return_date_20261010();
DROP PROCEDURE project_phase2_return_date_20261010;
