-- MAT-109: 只新增可空审计字段；不补造历史可用量，不修改库存。
ALTER TABLE project_stock_ledger
  ADD COLUMN before_available_qty DECIMAL(18,4) NULL COMMENT '变动前可用量，历史未记录为空',
  ADD COLUMN after_available_qty DECIMAL(18,4) NULL COMMENT '变动后可用量，历史未记录为空';
