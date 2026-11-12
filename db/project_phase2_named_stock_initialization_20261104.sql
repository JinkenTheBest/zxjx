-- PH2-035: 名称建档初始化、仓库单价配置及未定价成品事实。
-- 审核并取得具体共享库迁移授权后执行；先备份。禁止 --force；不更新旧业务价格、数量、单据或仓库分类。
SET NAMES utf8mb4;
SET @ph2035_flag_ddl = IF(
  (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='project_warehouse' AND column_name='initial_price_required')=0,
  'ALTER TABLE project_warehouse ADD COLUMN initial_price_required BIT(1) NOT NULL DEFAULT b''1'' COMMENT ''初始单价是否必填，旧仓保持必填'' AFTER name',
  'SELECT 1');
PREPARE ph2035_flag_stmt FROM @ph2035_flag_ddl;
EXECUTE ph2035_flag_stmt;
DEALLOCATE PREPARE ph2035_flag_stmt;
ALTER TABLE project_stock_batch
  MODIFY original_unit_price DECIMAL(24,8) NULL COMMENT '原始入库单价，NULL未定价',
  MODIFY effective_unit_price DECIMAL(24,8) NULL COMMENT '当前有效单价，NULL未定价';
ALTER TABLE project_stock_ledger
  MODIFY unit_price DECIMAL(24,8) NULL DEFAULT NULL COMMENT '单价，NULL未定价',
  MODIFY amount DECIMAL(42,12) NULL DEFAULT NULL COMMENT '金额，NULL未定价';
ALTER TABLE project_stock_batch_consumption
  MODIFY unit_price DECIMAL(24,8) NULL COMMENT '耗用时单价，成品可未定价',
  MODIFY amount DECIMAL(42,12) NULL COMMENT '耗用时完整金额，NULL未定价';
