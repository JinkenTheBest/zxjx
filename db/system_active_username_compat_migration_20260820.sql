-- Global active-username compatibility migration.
-- Refuses duplicate active usernames before any table DDL and is safe to rerun.
USE `ruoyi-vue-pro`;

SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `system_active_username_compat_migration_20260820`;
DELIMITER $$
CREATE PROCEDURE `system_active_username_compat_migration_20260820`()
BEGIN
  DECLARE lock_acquired INT DEFAULT 0;
  DECLARE lock_release INT DEFAULT 0;
  DECLARE table_count INT DEFAULT 0;
  DECLARE required_column_count INT DEFAULT 0;
  DECLARE duplicate_group_count BIGINT DEFAULT 0;
  DECLARE duplicate_message VARCHAR(128) DEFAULT NULL;
  DECLARE username_data_type VARCHAR(64) DEFAULT NULL;
  DECLARE username_length BIGINT DEFAULT NULL;
  DECLARE username_charset VARCHAR(64) DEFAULT NULL;
  DECLARE username_collation VARCHAR(64) DEFAULT NULL;
  DECLARE active_column_count INT DEFAULT 0;
  DECLARE active_data_type VARCHAR(64) DEFAULT NULL;
  DECLARE active_length BIGINT DEFAULT NULL;
  DECLARE active_charset VARCHAR(64) DEFAULT NULL;
  DECLARE active_collation VARCHAR(64) DEFAULT NULL;
  DECLARE active_nullable VARCHAR(3) DEFAULT NULL;
  DECLARE active_default LONGTEXT DEFAULT NULL;
  DECLARE active_extra VARCHAR(255) DEFAULT NULL;
  DECLARE generation_expression LONGTEXT DEFAULT NULL;
  DECLARE normalized_expression LONGTEXT DEFAULT NULL;
  DECLARE index_part_count BIGINT DEFAULT 0;
  DECLARE index_columns TEXT DEFAULT NULL;
  DECLARE index_non_unique INT DEFAULT NULL;
  DECLARE index_prefix_part_count BIGINT DEFAULT 0;
  DECLARE index_expression_part_count BIGINT DEFAULT 0;
  DECLARE index_visible_part_count BIGINT DEFAULT 0;
  DECLARE other_active_index_count BIGINT DEFAULT 0;
  DECLARE statement_prepared BOOLEAN DEFAULT FALSE;

  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    IF statement_prepared THEN
      DEALLOCATE PREPARE system_active_username_ddl;
    END IF;
    IF lock_acquired = 1 THEN
      SELECT RELEASE_LOCK('system_active_username_compat_migration_20260820') INTO lock_release;
    END IF;
    RESIGNAL;
  END;

  SELECT GET_LOCK('system_active_username_compat_migration_20260820', 0) INTO lock_acquired;
  IF COALESCE(lock_acquired, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'active_username_migration_lock_unavailable';
  END IF;

  SELECT COUNT(*) INTO table_count
  FROM information_schema.tables
  WHERE table_schema = DATABASE()
    AND table_name = 'system_users'
    AND table_type = 'BASE TABLE'
    AND engine = 'InnoDB';
  IF table_count <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'active_username_requires_innodb_system_users';
  END IF;

  SELECT COUNT(*) INTO required_column_count
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'system_users'
    AND column_name IN ('username', 'deleted');
  IF required_column_count <> 2 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'active_username_requires_username_and_deleted';
  END IF;

  SELECT COUNT(*) INTO duplicate_group_count
  FROM (
    SELECT username
    FROM system_users
    WHERE deleted = b'0'
    GROUP BY username
    HAVING COUNT(*) > 1
  ) AS active_username_duplicates;
  IF duplicate_group_count > 0 THEN
    SET duplicate_message = CONCAT('active_username_duplicate_groups=', duplicate_group_count);
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = duplicate_message;
  END IF;

  SELECT data_type, character_maximum_length, character_set_name, collation_name
    INTO username_data_type, username_length, username_charset, username_collation
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'system_users'
    AND column_name = 'username';
  IF username_data_type <> 'varchar'
      OR username_length IS NULL
      OR username_length < 1
      OR username_charset IS NULL
      OR username_collation IS NULL
      OR username_charset NOT REGEXP '^[0-9A-Za-z_]+$'
      OR username_collation NOT REGEXP '^[0-9A-Za-z_]+$' THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'active_username_source_column_shape_invalid';
  END IF;

  SELECT COUNT(*) INTO active_column_count
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'system_users'
    AND column_name = 'active_username';

  IF active_column_count > 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'active_username_column_shape_invalid';
  END IF;

  IF active_column_count = 1 THEN
    SELECT data_type, character_maximum_length, character_set_name, collation_name,
           is_nullable, column_default, extra, generation_expression
      INTO active_data_type, active_length, active_charset, active_collation,
           active_nullable, active_default, active_extra, generation_expression
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'system_users'
      AND column_name = 'active_username';

    SET normalized_expression = LOWER(generation_expression);
    SET normalized_expression = REPLACE(normalized_expression, '`', '');
    SET normalized_expression = REPLACE(normalized_expression, ' ', '');
    SET normalized_expression = REPLACE(normalized_expression, CHAR(9), '');
    SET normalized_expression = REPLACE(normalized_expression, CHAR(10), '');
    SET normalized_expression = REPLACE(normalized_expression, CHAR(13), '');
    SET normalized_expression = REPLACE(normalized_expression, '(', '');
    SET normalized_expression = REPLACE(normalized_expression, ')', '');
    SET normalized_expression = REPLACE(normalized_expression, '_utf8mb4', '');
    SET normalized_expression = REPLACE(normalized_expression, '_binary', '');
    SET normalized_expression = REPLACE(normalized_expression, '0x30', 'b''0''');

    IF active_data_type <> username_data_type
        OR active_length <> username_length
        OR BINARY active_charset <> BINARY username_charset
        OR BINARY active_collation <> BINARY username_collation
        OR active_nullable <> 'YES'
        OR active_default IS NOT NULL
        OR UPPER(active_extra) <> 'STORED GENERATED'
        OR NOT (
          normalized_expression LIKE '%casewhendeleted=b''0''thenusernamelsenullend%'
          OR normalized_expression LIKE '%casewhendeleted=''0''thenusernamelsenullend%'
          OR normalized_expression LIKE '%casewhendeleted=0thenusernamelsenullend%'
          OR normalized_expression LIKE '%ifdeleted=b''0'',username,null%'
          OR normalized_expression LIKE '%ifdeleted=''0'',username,null%'
          OR normalized_expression LIKE '%ifdeleted=0,username,null%'
        ) THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'active_username_column_shape_invalid';
    END IF;
  END IF;

  SELECT COUNT(*),
         GROUP_CONCAT(column_name ORDER BY seq_in_index SEPARATOR ','),
         MIN(non_unique),
         COALESCE(SUM(CASE WHEN sub_part IS NOT NULL THEN 1 ELSE 0 END), 0),
         COALESCE(SUM(CASE WHEN expression IS NOT NULL THEN 1 ELSE 0 END), 0),
         COALESCE(SUM(CASE WHEN is_visible = 'YES' THEN 1 ELSE 0 END), 0)
    INTO index_part_count, index_columns, index_non_unique,
         index_prefix_part_count, index_expression_part_count, index_visible_part_count
  FROM information_schema.statistics
  WHERE table_schema = DATABASE()
    AND table_name = 'system_users'
    AND index_name = 'uk_system_users_active_username';
  IF index_part_count > 0
      AND (index_part_count <> 1
        OR index_columns <> 'active_username'
        OR index_non_unique <> 0
        OR index_prefix_part_count <> 0
        OR index_expression_part_count <> 0
        OR index_visible_part_count <> 1) THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'active_username_index_shape_invalid';
  END IF;

  SELECT COUNT(DISTINCT index_name) INTO other_active_index_count
  FROM information_schema.statistics
  WHERE table_schema = DATABASE()
    AND table_name = 'system_users'
    AND column_name = 'active_username'
    AND index_name <> 'uk_system_users_active_username';
  IF other_active_index_count > 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'active_username_index_shape_invalid';
  END IF;

  IF active_column_count = 0 THEN
    IF index_part_count <> 0 THEN
      SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'active_username_index_shape_invalid';
    END IF;
    SET @system_active_username_ddl = CONCAT(
      'ALTER TABLE `system_users` ADD COLUMN `active_username` VARCHAR(', username_length,
      ') CHARACTER SET ', username_charset, ' COLLATE ', username_collation,
      ' GENERATED ALWAYS AS (CASE WHEN `deleted` = b''0'' THEN `username` ELSE NULL END) STORED'
    );
    PREPARE system_active_username_ddl FROM @system_active_username_ddl;
    SET statement_prepared = TRUE;
    EXECUTE system_active_username_ddl;
    DEALLOCATE PREPARE system_active_username_ddl;
    SET statement_prepared = FALSE;
    SET active_column_count = 1;
  END IF;

  IF index_part_count = 0 THEN
    SET @system_active_username_ddl =
      'ALTER TABLE `system_users` ADD UNIQUE KEY `uk_system_users_active_username` (`active_username`)';
    PREPARE system_active_username_ddl FROM @system_active_username_ddl;
    SET statement_prepared = TRUE;
    EXECUTE system_active_username_ddl;
    DEALLOCATE PREPARE system_active_username_ddl;
    SET statement_prepared = FALSE;
  END IF;

  SELECT RELEASE_LOCK('system_active_username_compat_migration_20260820') INTO lock_release;
  SET lock_acquired = 0;
  IF COALESCE(lock_release, 0) <> 1 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'active_username_migration_lock_release_failed';
  END IF;
END$$
DELIMITER ;

CALL `system_active_username_compat_migration_20260820`();
DROP PROCEDURE IF EXISTS `system_active_username_compat_migration_20260820`;
