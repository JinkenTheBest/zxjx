-- PH2-097：MySQL 8 采购手填物料。仅变更结构，老单继续使用原物料 ID。
-- 应用发布前按既有授权流程执行。不要使用 --force。
SET NAMES utf8mb4;
DROP PROCEDURE IF EXISTS ph2_097_purchase_manual_material;
DELIMITER $$
CREATE PROCEDURE ph2_097_purchase_manual_material()
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_plan_approval' AND ENGINE='InnoDB') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='采购手填物料迁移失败：缺少采购审批表';
    END IF;
    IF (SELECT COUNT(*) FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA=DATABASE() AND COLUMN_NAME='material_id' AND COLUMN_TYPE='bigint'
          AND TABLE_NAME IN ('project_plan_purchase_item','project_purchase_inbound_item'))<>2 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='采购手填物料迁移失败：采购或入库物料列不符合预期';
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_plan_approval' AND COLUMN_NAME='manual_material_purchase'
        AND (COLUMN_TYPE<>'bit(1)' OR IS_NULLABLE<>'YES' OR COLUMN_DEFAULT IS NOT NULL))
       OR EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='manual_material'
        AND (COLUMN_TYPE<>'bit(1)' OR IS_NULLABLE<>'YES' OR COLUMN_DEFAULT IS NOT NULL))
       OR EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME IN ('project_plan_purchase_item','project_purchase_inbound_item') AND COLUMN_NAME='spec_model'
        AND (COLUMN_TYPE<>'varchar(200)' OR IS_NULLABLE<>'YES' OR COLUMN_DEFAULT IS NOT NULL)) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='采购手填物料迁移失败：现有快照列属性冲突';
    END IF;

    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_plan_approval' AND COLUMN_NAME='manual_material_purchase') THEN
        ALTER TABLE project_plan_approval ADD COLUMN manual_material_purchase BIT(1) NULL DEFAULT NULL COMMENT '采购手填模式；旧单为空';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='manual_material') THEN
        ALTER TABLE project_plan_purchase_item ADD COLUMN manual_material BIT(1) NULL DEFAULT NULL COMMENT '采购手填明细；旧行为空';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='spec_model') THEN
        ALTER TABLE project_plan_purchase_item ADD COLUMN spec_model VARCHAR(200) NULL DEFAULT NULL COMMENT '手填采购规格快照';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_purchase_inbound_item' AND COLUMN_NAME='spec_model') THEN
        ALTER TABLE project_purchase_inbound_item ADD COLUMN spec_model VARCHAR(200) NULL DEFAULT NULL COMMENT '入库确认前的手填规格快照';
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_plan_purchase_item' AND COLUMN_NAME='material_id' AND IS_NULLABLE='NO') THEN
        ALTER TABLE project_plan_purchase_item MODIFY COLUMN material_id BIGINT NULL DEFAULT NULL;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()
        AND TABLE_NAME='project_purchase_inbound_item' AND COLUMN_NAME='material_id' AND IS_NULLABLE='NO') THEN
        ALTER TABLE project_purchase_inbound_item MODIFY COLUMN material_id BIGINT NULL DEFAULT NULL;
    END IF;
END$$
DELIMITER ;
CALL ph2_097_purchase_manual_material();
DROP PROCEDURE ph2_097_purchase_manual_material;
SELECT 'PH2-097 采购手填物料结构迁移完成' AS result;
