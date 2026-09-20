USE `ruoyi-vue-pro`;

-- Recreate the pre-revised business shape while retaining an already-linked inbound column.
DROP TABLE IF EXISTS `project_revised_flow_migration_result`;
DROP TABLE IF EXISTS `project_process_handover_review`;
DROP TABLE IF EXISTS `project_contract`;

ALTER TABLE `project_base`
  DROP INDEX `idx_project_acceptance_status`,
  DROP INDEX `idx_project_contract`,
  DROP COLUMN `acceptance_status`,
  DROP COLUMN `contract_id`;

ALTER TABLE `project_acceptance_record`
  DROP INDEX `idx_acceptance_project_type`,
  DROP INDEX `idx_acceptance_source`,
  DROP INDEX `idx_acceptance_rework`,
  DROP COLUMN `batch_qty`,
  DROP COLUMN `acceptance_type`,
  DROP COLUMN `source_acceptance_id`,
  DROP COLUMN `rework_id`;

ALTER TABLE `project_product_inbound_item`
  DROP INDEX `idx_product_inbound_item_acceptance`;

-- Legacy nested metadata has no natural unique key. Current seed must update it in place.
INSERT INTO `project_object_def`
    (`id`, `object_code`, `object_name`, `table_name`, `object_type`, `remark`, `deleted`, `tenant_id`)
VALUES
    (990001, 'project_acceptance_record', '验收记录', 'project_acceptance_record', 1,
     '产品验收和复验记录', b'1', 1);

INSERT INTO `project_field_def`
    (`id`, `object_code`, `field_code`, `field_name`, `field_type`, `core_flag`, `physical_column`,
     `required`, `unique_flag`, `readonly_flag`, `searchable`, `sortable`, `groupable`, `exportable`,
     `sort_no`, `deleted`, `tenant_id`)
VALUES
    (990011, 'project_acceptance_record', 'acceptance_no', '验收单号', 'string', 1,
     'acceptance_no', 1, 1, 1, 1, 1, 0, 1, 10, b'1', 1),
    (990012, 'project_acceptance_record', 'project_id', '项目', 'long', 1,
     'project_id', 1, 0, 0, 1, 0, 1, 1, 20, b'1', 1),
    (990013, 'project_acceptance_record', 'status', '验收状态', 'string', 1,
     'status', 1, 0, 1, 1, 1, 1, 1, 30, b'1', 1),
    (990014, 'project_acceptance_record', 'result', '验收结果', 'string', 1,
     'result', 0, 0, 1, 1, 1, 1, 1, 40, b'1', 1);

INSERT INTO `project_form_def`
    (`id`, `object_code`, `form_code`, `form_name`, `scene`, `version`, `active_flag`,
     `layout_config`, `deleted`, `tenant_id`)
VALUES
    (990021, 'project_acceptance_record', 'project_acceptance_record_create', '验收记录表单',
     'create', 1, 1, JSON_OBJECT('columns', 2), b'1', 1);

INSERT INTO `project_form_group_def`
    (`id`, `form_id`, `group_code`, `group_name`, `icon`, `sort_no`, `deleted`, `tenant_id`)
VALUES
    (990022, 990021, 'base', '验收信息', 'ep:checked', 10, b'1', 1);

INSERT INTO `project_form_field_def`
    (`id`, `form_id`, `group_id`, `field_code`, `component_type`, `label`, `placeholder`,
     `span`, `required`, `readonly`, `sort_no`, `deleted`, `tenant_id`)
VALUES
    (990031, 990021, 990022, 'acceptance_no', 'input', '验收单号', '请输入验收单号',
     12, 1, 0, 10, b'1', 1),
    (990032, 990021, 990022, 'project_id', 'project-select', '项目', '请选择项目',
     12, 1, 0, 20, b'1', 1),
    (990033, 990021, 990022, 'status', 'select', '验收状态', '验收状态',
     12, 1, 1, 30, b'1', 1),
    (990034, 990021, 990022, 'result', 'select', '验收结果', '请选择验收结果',
     12, 0, 1, 40, b'1', 1);

INSERT INTO `project_list_view_def`
    (`id`, `object_code`, `view_code`, `view_name`, `scene`, `owner_type`, `default_flag`,
     `filter_config`, `sort_config`, `page_size`, `deleted`, `tenant_id`)
VALUES
    (990041, 'project_acceptance_record', 'project_acceptance_record_list', '验收记录默认列表',
     'list', 0, 1, JSON_OBJECT(), JSON_OBJECT(), 20, b'1', 1);

INSERT INTO `project_list_column_def`
    (`id`, `view_id`, `field_code`, `title`, `width`, `fixed`, `align`, `visible`, `sortable`,
     `summary`, `format_config`, `sort_no`, `deleted`, `tenant_id`)
VALUES
    (990051, 990041, 'acceptance_no', '验收单号', 160, 'left', 'left', 1, 1,
     0, JSON_OBJECT(), 10, b'1', 1),
    (990052, 990041, 'project_id', '项目', 180, NULL, 'left', 1, 0,
     0, JSON_OBJECT(), 20, b'1', 1),
    (990053, 990041, 'status', '验收状态', 120, NULL, 'center', 1, 1,
     0, JSON_OBJECT(), 30, b'1', 1),
    (990054, 990041, 'result', '验收结果', 120, NULL, 'center', 1, 1,
     0, JSON_OBJECT(), 40, b'1', 1);

INSERT INTO `project_base`
    (`id`, `project_code`, `project_name`, `product_qty`, `status`, `deleted`, `tenant_id`)
VALUES
    (91001, 'MIG-PENDING', '待验收', 10, 'legacy', b'0', 1),
    (91002, 'MIG-PARTIAL-ZERO', '零合格部分验收', 10, 'legacy', b'0', 1),
    (91003, 'MIG-COMPLETED', '已完成验收', 10, 'legacy', b'0', 1),
    (91004, 'MIG-OVERFLOW', '验收数量超限', 5, 'legacy', b'0', 1),
    (91005, 'MIG-INVALID-PROJECT', '无效订单数量', 0, 'legacy', b'0', 1),
    (91006, 'MIG-REINSPECTION', '唯一复验映射', 10, 'legacy', b'0', 1),
    (91007, 'MIG-ONE-CANDIDATE', '唯一入库候选', 10, 'legacy', b'0', 1),
    (91008, 'MIG-MULTIPLE', '多个入库候选', 20, 'legacy', b'0', 1),
    (91009, 'MIG-INSUFFICIENT', '入库容量不足', 10, 'legacy', b'0', 1),
    (91010, 'MIG-NO-CANDIDATE', '无入库候选', 10, 'legacy', b'0', 1),
    (91011, 'MIG-INVALID-INBOUND', '无效入库数量', 5, 'legacy', b'0', 1),
    (91012, 'MIG-ALREADY-LINKED', '既有入库关联', 5, 'legacy', b'0', 1),
    (91013, 'MIG-COMPETING', '竞争同一验收容量', 5, 'legacy', b'0', 1),
    (91014, 'MIG-USED-CAPACITY', '既有入库占用容量', 5, 'legacy', b'0', 1),
    (91015, 'MIG-INVALID-ACCEPTANCE', '无效验收数量', 10, 'legacy', b'0', 1);

INSERT INTO `project_acceptance_record`
    (`id`, `acceptance_no`, `project_id`, `status`, `result`, `qualified_qty`,
     `unqualified_qty`, `deleted`, `tenant_id`)
VALUES
    (91201, 'MIG-A-91201', 91002, 'legacy_pending', 'legacy_result', 0, 2, b'0', 1),
    (91202, 'MIG-A-91202', 91002, 'voided', 'legacy_result', 1, 0, b'0', 1),
    (91301, 'MIG-A-91301', 91003, 'legacy_pending', 'legacy_result', 10, 0, b'0', 1),
    (91401, 'MIG-A-91401', 91004, 'legacy_pending', 'legacy_result', 6, 0, b'0', 1),
    (91601, 'MIG-A-91601', 91006, 'legacy_pending', 'legacy_result', 4, 0, b'0', 1),
    (91602, 'MIG-A-91602', 91006, 'legacy_pending', 'legacy_result', 2, 0, b'0', 1),
    (91701, 'MIG-A-91701', 91007, 'legacy_pending', 'legacy_result', 10, 0, b'0', 1),
    (91801, 'MIG-A-91801', 91008, 'legacy_pending', 'legacy_result', 3, 2, b'0', 1),
    (91802, 'MIG-A-91802', 91008, 'legacy_pending', 'legacy_result', 6, 0, b'0', 1),
    (91901, 'MIG-A-91901', 91009, 'legacy_pending', 'legacy_result', 2, 0, b'0', 1),
    (92101, 'MIG-A-92101', 91011, 'legacy_pending', 'legacy_result', 5, 0, b'0', 1),
    (92201, 'MIG-A-92201', 91012, 'legacy_pending', 'legacy_result', 5, 0, b'0', 1),
    (92301, 'MIG-A-92301', 91013, 'legacy_pending', 'legacy_result', 5, 0, b'0', 1),
    (92401, 'MIG-A-92401', 91014, 'legacy_pending', 'legacy_result', 5, 0, b'0', 1),
    (92501, 'MIG-A-92501', 91015, 'legacy_pending', 'legacy_result', -1, 0, b'0', 1),
    (92502, 'MIG-A-92502', 91015, 'legacy_pending', 'legacy_result', 0, 0, b'0', 1);

INSERT INTO `project_rework_record`
    (`id`, `rework_no`, `project_id`, `acceptance_id`, `round_no`, `status`,
     `verify_acceptance_id`, `deleted`, `tenant_id`)
VALUES
    (91651, 'MIG-R-91651', 91006, 91601, 1, 'completed', 91602, b'0', 1);

INSERT INTO `project_product_inbound`
    (`id`, `inbound_no`, `project_id`, `inbound_date`, `total_qty`, `status`, `deleted`, `tenant_id`)
VALUES
    (93007, 'MIG-IN-93007', 91007, '2026-07-01', 3, 'legacy', b'0', 1),
    (93008, 'MIG-IN-93008', 91008, '2026-07-01', 2, 'legacy', b'0', 1),
    (93009, 'MIG-IN-93009', 91009, '2026-07-01', 3, 'legacy', b'0', 1),
    (93010, 'MIG-IN-93010', 91010, '2026-07-01', 1, 'legacy', b'0', 1),
    (93011, 'MIG-IN-93011', 91011, '2026-07-01', 0, 'legacy', b'0', 1),
    (93012, 'MIG-IN-93012', 91012, '2026-07-01', 2, 'legacy', b'0', 1),
    (93013, 'MIG-IN-93013', 91013, '2026-07-01', 6, 'legacy', b'0', 1),
    (93014, 'MIG-IN-93014', 91014, '2026-07-01', 6, 'legacy', b'0', 1);

INSERT INTO `project_product_inbound_item`
    (`id`, `inbound_id`, `acceptance_record_id`, `material_id`, `product_name`, `unit`,
     `qty`, `deleted`, `tenant_id`)
VALUES
    (94007, 93007, NULL, 1, '唯一候选产品', '件', 3, b'0', 1),
    (94008, 93008, NULL, 1, '多个候选产品', '件', 2, b'0', 1),
    (94009, 93009, NULL, 1, '容量不足产品', '件', 3, b'0', 1),
    (94010, 93010, NULL, 1, '无候选产品', '件', 1, b'0', 1),
    (94011, 93011, NULL, 1, '无效数量产品', '件', 0, b'0', 1),
    (94120, 93012, 92201, 1, '已关联产品', '件', 2, b'0', 1),
    (94132, 93013, NULL, 1, '后处理竞争产品', '件', 3, b'0', 1),
    (94131, 93013, NULL, 1, '先处理竞争产品', '件', 3, b'0', 1),
    (94140, 93014, 92401, 1, '既有容量占用', '件', 3, b'0', 1),
    (94141, 93014, NULL, 1, '剩余容量不足', '件', 3, b'0', 1),
    (94150, 93999, NULL, 1, '缺失入库单头', '件', 1, b'0', 1);
