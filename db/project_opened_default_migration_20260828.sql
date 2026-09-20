-- Projects start from the opened state. Safe to replay.

ALTER TABLE `project_base`
  MODIFY COLUMN `status` VARCHAR(50) NOT NULL DEFAULT 'opened' COMMENT '项目状态';

UPDATE `project_base`
SET `status` = 'opened'
WHERE `status` = 'draft';
