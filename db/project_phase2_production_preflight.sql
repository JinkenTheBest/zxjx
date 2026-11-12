-- 二期线上升级基线核对（MySQL，只读）。
-- 在客户端选择实际线上业务库后运行；本文件不切库，也不写库。
-- 请导出所有结果集（CSV、TSV 或 JSON 均可），不需要导出任何业务数据。
-- 若第一组 current_database 为 NULL，或后续结果为空，请先核对选库和元数据查看权限。

SELECT DATABASE() AS current_database,
       VERSION() AS mysql_version,
       @@version_comment AS server_flavor,
       @@lower_case_table_names AS lower_case_table_names,
       @@sql_mode AS sql_mode,
       s.DEFAULT_CHARACTER_SET_NAME AS database_charset,
       s.DEFAULT_COLLATION_NAME AS database_collation
FROM (SELECT 1 AS probe) AS p
LEFT JOIN information_schema.SCHEMATA AS s ON s.SCHEMA_NAME = DATABASE();

-- 项目域全表以及审批文本、菜单权限、迁移记录相关表。
SELECT t.TABLE_NAME, t.TABLE_TYPE, t.ENGINE, t.TABLE_COLLATION
FROM information_schema.TABLES AS t
WHERE t.TABLE_SCHEMA = DATABASE()
  AND (LEFT(LOWER(t.TABLE_NAME), 8) = 'project_'
       OR UPPER(t.TABLE_NAME) IN ('ACT_HI_DETAIL', 'ACT_HI_PROCINST', 'ACT_HI_TASKINST',
           'ACT_HI_VARINST', 'ACT_RU_EXECUTION', 'ACT_RU_TASK', 'ACT_RU_VARIABLE')
       OR LOWER(t.TABLE_NAME) IN ('system_menu', 'system_role', 'system_role_menu',
           'system_tenant', 'system_tenant_package', 'bpm_process_definition_info',
           'flyway_schema_history', 'databasechangelog', 'schema_migrations'))
ORDER BY t.TABLE_NAME;

-- 列的类型、默认值、可空性和字符集用于区分部分迁移与完整迁移。
SELECT c.TABLE_NAME, c.ORDINAL_POSITION, c.COLUMN_NAME, c.COLUMN_TYPE, c.IS_NULLABLE,
       c.COLUMN_DEFAULT, c.EXTRA, c.CHARACTER_SET_NAME, c.COLLATION_NAME, c.GENERATION_EXPRESSION
FROM information_schema.COLUMNS AS c
WHERE c.TABLE_SCHEMA = DATABASE()
  AND (LEFT(LOWER(c.TABLE_NAME), 8) = 'project_'
       OR (UPPER(c.TABLE_NAME) IN ('ACT_HI_DETAIL', 'ACT_HI_VARINST', 'ACT_RU_VARIABLE')
           AND UPPER(c.COLUMN_NAME) IN ('TEXT_', 'TEXT2_'))
       OR (UPPER(c.TABLE_NAME) IN ('ACT_HI_PROCINST', 'ACT_HI_TASKINST', 'ACT_RU_EXECUTION', 'ACT_RU_TASK')
           AND UPPER(c.COLUMN_NAME) = 'NAME_')
       OR LOWER(c.TABLE_NAME) IN ('system_menu', 'system_role', 'system_role_menu',
           'system_tenant', 'system_tenant_package', 'bpm_process_definition_info',
           'flyway_schema_history', 'databasechangelog', 'schema_migrations'))
ORDER BY c.TABLE_NAME, c.ORDINAL_POSITION;

-- 索引及约束结构，不读取业务行，也不读取 MySQL 系统用户表。
SELECT i.TABLE_NAME, i.INDEX_NAME, i.NON_UNIQUE, i.SEQ_IN_INDEX,
       i.COLUMN_NAME, i.SUB_PART, i.COLLATION, i.INDEX_TYPE
FROM information_schema.STATISTICS AS i
WHERE i.TABLE_SCHEMA = DATABASE() AND LEFT(LOWER(i.TABLE_NAME), 8) = 'project_'
ORDER BY i.TABLE_NAME, i.INDEX_NAME, i.SEQ_IN_INDEX;

SELECT c.TABLE_NAME, c.CONSTRAINT_NAME, c.CONSTRAINT_TYPE,
       k.ORDINAL_POSITION, k.COLUMN_NAME, k.REFERENCED_TABLE_NAME, k.REFERENCED_COLUMN_NAME
FROM information_schema.TABLE_CONSTRAINTS AS c
LEFT JOIN information_schema.KEY_COLUMN_USAGE AS k
  ON k.CONSTRAINT_SCHEMA = c.CONSTRAINT_SCHEMA AND k.TABLE_NAME = c.TABLE_NAME
 AND k.CONSTRAINT_NAME = c.CONSTRAINT_NAME
WHERE c.TABLE_SCHEMA = DATABASE() AND LEFT(LOWER(c.TABLE_NAME), 8) = 'project_'
ORDER BY c.TABLE_NAME, c.CONSTRAINT_NAME, k.ORDINAL_POSITION;
