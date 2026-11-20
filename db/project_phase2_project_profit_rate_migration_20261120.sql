-- PH2-098：扩大毛利率小数列精度，支持小额项目的合法负毛利率。
-- 仅变更列定义，既有金额和毛利率的值保持原样。
SET NAMES utf8mb4;
ALTER TABLE project_base MODIFY COLUMN profit_rate DECIMAL(22,4) NOT NULL DEFAULT 0 COMMENT '利润率';
