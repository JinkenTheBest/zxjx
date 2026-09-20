DELIMITER //

CREATE PROCEDURE verify_o13_mysql_schema()
BEGIN
  IF (
    SELECT COUNT(*)
    FROM information_schema.tables
    WHERE table_schema = DATABASE()
      AND table_name IN (
        'system_users',
        'project_base',
        'project_process_task',
        'project_work_report',
        'project_acceptance_record',
        'project_outsourcing_order'
      )
  ) <> 6 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'O13 MySQL schema verification failed: required table missing';
  END IF;

  IF (
    SELECT COUNT(*)
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND (table_name, column_name) IN (
        ('project_base', 'tenant_id'),
        ('project_base', 'owner_user_id'),
        ('project_process_task', 'project_id'),
        ('project_work_report', 'process_task_id'),
        ('project_acceptance_record', 'acceptance_type'),
        ('project_outsourcing_order', 'status')
      )
  ) <> 6 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'O13 MySQL schema verification failed: required column missing';
  END IF;

  IF (
    SELECT COUNT(*)
    FROM infra_file_config
    WHERE deleted = b'0'
      AND master = b'1'
  ) <> 1 OR (
    SELECT COUNT(*)
    FROM infra_file_config
    WHERE id = 4
      AND deleted = b'0'
      AND master = b'1'
      AND storage = 1
      AND JSON_UNQUOTE(JSON_EXTRACT(config, '$.domain')) = 'http://127.0.0.1:49080'
  ) <> 1 OR (
    SELECT COUNT(*)
    FROM infra_file_config
    WHERE id <> 4
      AND master = b'1'
  ) <> 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'O13 MySQL file storage verification failed';
  END IF;
END//

CALL verify_o13_mysql_schema()//
DROP PROCEDURE verify_o13_mysql_schema//

DELIMITER ;
