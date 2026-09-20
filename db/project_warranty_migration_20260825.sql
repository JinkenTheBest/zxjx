-- MAT-010: independent warranty and after-sales cases. This file is intentionally
-- standalone; central migration/Compose wiring is a separate deployment checkpoint.
CREATE TABLE IF NOT EXISTS project_warranty_case (
  id BIGINT NOT NULL,
  tenant_id BIGINT NOT NULL,
  signoff_id BIGINT NOT NULL,
  project_id BIGINT NOT NULL,
  warranty_start_date DATE NOT NULL,
  warranty_end_date DATE NOT NULL,
  warranty_status VARCHAR(20) NOT NULL,
  after_sale_status VARCHAR(20) NOT NULL,
  responsible_user_id BIGINT NULL,
  problem VARCHAR(1000) NULL,
  attachment_refs JSON NOT NULL,
  handling_records JSON NOT NULL,
  history JSON NOT NULL,
  version INT NOT NULL DEFAULT 0,
  creator VARCHAR(64) DEFAULT '',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) DEFAULT '',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT NOT NULL DEFAULT b'0',
  PRIMARY KEY (id),
  UNIQUE KEY uk_warranty_tenant_signoff (tenant_id, signoff_id),
  KEY idx_warranty_tenant_project (tenant_id, project_id),
  KEY idx_warranty_tenant_deleted (tenant_id, deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='项目质保与售后记录';

-- Warranty originally occupied 7950/7951, which are the canonical outsourcing
-- parent/vendor menu IDs. Move only the matching warranty actions to their
-- collision-free canonical IDs and keep existing role bindings.
SET @warranty_menu_identity_error = NULL;
DROP PROCEDURE IF EXISTS `project_warranty_menu_identity_migration_20260827`;
DELIMITER $$
CREATE PROCEDURE `project_warranty_menu_identity_migration_20260827`()
BEGIN
  IF EXISTS (
    SELECT 1 FROM `system_menu`
    WHERE (`id` = 7981 AND COALESCE(`permission`, '') <> 'project:warranty:create')
       OR (`id` = 7982 AND COALESCE(`permission`, '') <> 'project:warranty:update')
       OR (`permission` = 'project:warranty:create' AND `id` NOT IN (7950, 7981))
       OR (`permission` = 'project:warranty:update' AND `id` NOT IN (7951, 7982))
  ) THEN
    SET @warranty_menu_identity_error = 'warranty_menu_identity_conflict';
  ELSE
    IF EXISTS (SELECT 1 FROM `system_menu` WHERE `id` = 7950 AND `permission` = 'project:warranty:create') THEN
      IF EXISTS (SELECT 1 FROM `system_menu` WHERE `id` = 7981 AND `permission` = 'project:warranty:create') THEN
        UPDATE `system_role_menu` SET `menu_id` = 7981 WHERE `menu_id` = 7950;
        DELETE FROM `system_menu` WHERE `id` = 7950 AND `permission` = 'project:warranty:create';
      ELSE
        UPDATE `system_menu` SET `id` = 7981 WHERE `id` = 7950 AND `permission` = 'project:warranty:create';
        UPDATE `system_role_menu` SET `menu_id` = 7981 WHERE `menu_id` = 7950;
      END IF;
    END IF;
    IF EXISTS (SELECT 1 FROM `system_menu` WHERE `id` = 7951 AND `permission` = 'project:warranty:update') THEN
      IF EXISTS (SELECT 1 FROM `system_menu` WHERE `id` = 7982 AND `permission` = 'project:warranty:update') THEN
        UPDATE `system_role_menu` SET `menu_id` = 7982 WHERE `menu_id` = 7951;
        DELETE FROM `system_menu` WHERE `id` = 7951 AND `permission` = 'project:warranty:update';
      ELSE
        UPDATE `system_menu` SET `id` = 7982 WHERE `id` = 7951 AND `permission` = 'project:warranty:update';
        UPDATE `system_role_menu` SET `menu_id` = 7982 WHERE `menu_id` = 7951;
      END IF;
    END IF;
  END IF;
END$$
DELIMITER ;
CALL `project_warranty_menu_identity_migration_20260827`();
DROP PROCEDURE IF EXISTS `project_warranty_menu_identity_migration_20260827`;
SET @warranty_menu_identity_failure_sql = IF(
  @warranty_menu_identity_error IS NULL,
  'SELECT 1',
  CONCAT('SELECT 1 FROM `', @warranty_menu_identity_error, '`')
);
PREPARE warranty_menu_identity_failure FROM @warranty_menu_identity_failure_sql;
EXECUTE warranty_menu_identity_failure;
DEALLOCATE PREPARE warranty_menu_identity_failure;
