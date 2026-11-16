-- PH2-095 ON-09：审批意见允许表情符号。仅转换 ACT_HI_COMMENT.MESSAGE_。
-- 先备份并暂停业务写入，在目标业务库执行；客户端禁止使用 --force。
SET SESSION lock_wait_timeout = 15;

-- 仅接受 Flowable 6.8.1 的原列结构，或已经完成的同结构 utf8mb4_bin。
SET @comment_ddl = (
    SELECT CASE
        WHEN CHARACTER_SET_NAME = 'utf8mb4' AND COLLATION_NAME = 'utf8mb4_bin'
            THEN 'SELECT ''ACT_HI_COMMENT.MESSAGE_ 已为 utf8mb4'' AS result'
        WHEN CHARACTER_SET_NAME IN ('utf8', 'utf8mb3') AND COLLATION_NAME IN ('utf8_bin', 'utf8mb3_bin')
            THEN 'ALTER TABLE `ACT_HI_COMMENT` MODIFY COLUMN `MESSAGE_` varchar(4000) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NULL DEFAULT NULL'
        END
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ACT_HI_COMMENT' AND COLUMN_NAME = 'MESSAGE_'
      AND COLUMN_TYPE = 'varchar(4000)' AND IS_NULLABLE = 'YES' AND COLUMN_DEFAULT IS NULL
      AND EXTRA = '' AND COLUMN_COMMENT = ''
);

-- 缺列或结构不匹配时 PREPARE 失败，先核对实际结构。
PREPARE ph2_095_comment FROM @comment_ddl;
EXECUTE ph2_095_comment;
DEALLOCATE PREPARE ph2_095_comment;

SELECT TABLE_NAME, COLUMN_NAME, COLUMN_TYPE, CHARACTER_SET_NAME, COLLATION_NAME
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ACT_HI_COMMENT' AND COLUMN_NAME = 'MESSAGE_';
