-- ERP project module initialization data for Yudao.
-- Order requirement: run after sql/mysql/ruoyi-vue-pro.sql and db/schema.sql.
-- This file seeds metadata only; it does not insert demo business documents.

USE `ruoyi-vue-pro`;

SET NAMES utf8mb4;

-- Keep PC and H5 admin sessions usable for at least two hours. The PC client
-- can refresh expired access tokens, while H5 currently relies on this access
-- token lifetime directly. Refresh-token lifetime and other OAuth clients stay unchanged.
UPDATE `system_oauth2_client`
SET `access_token_validity_seconds` = 7200,
    `updater` = 'system',
    `update_time` = CURRENT_TIMESTAMP
WHERE `client_id` = 'default'
  AND `deleted` = b'0'
  AND `access_token_validity_seconds` <> 7200;

-- Project AI pending-task job registration. Seeded as STOP by default; operators
-- decide whether and when to enable the schedule.
INSERT INTO `infra_job` (`id`, `name`, `status`, `handler_name`, `handler_param`, `cron_expression`, `retry_count`, `retry_interval`, `monitor_timeout`, `creator`, `updater`, `deleted`)
SELECT x.`id`, x.`name`, x.`status`, x.`handler_name`, x.`handler_param`, x.`cron_expression`, x.`retry_count`, x.`retry_interval`, x.`monitor_timeout`, 'system', 'system', b'0'
FROM (
  SELECT 7850 AS `id`, 'Project AI pending task Job' AS `name`, 2 AS `status`, 'projectAiAnalysisJob' AS `handler_name`, '20' AS `handler_param`, '0 */10 * * * ?' AS `cron_expression`, 0 AS `retry_count`, 0 AS `retry_interval`, 0 AS `monitor_timeout`
) x
WHERE NOT EXISTS (
  SELECT 1 FROM `infra_job` j
  WHERE j.`handler_name` = 'projectAiAnalysisJob'
    AND j.`deleted` = b'0'
);

UPDATE `infra_job` j
SET j.`name` = 'Project AI pending task Job',
    j.`handler_param` = '20',
    j.`cron_expression` = '0 */10 * * * ?',
    j.`retry_count` = 0,
    j.`retry_interval` = 0,
    j.`monitor_timeout` = 0,
    j.`updater` = 'system',
    j.`update_time` = CURRENT_TIMESTAMP,
    j.`deleted` = b'0'
WHERE j.`handler_name` = 'projectAiAnalysisJob'
  AND j.`handler_param` = '20';

-- Daily AI dashboard snapshot scheduling. The same handler dispatches by the
-- explicit parameter so the existing ten-minute pending-task job is unchanged.
INSERT INTO `infra_job` (`id`, `name`, `status`, `handler_name`, `handler_param`, `cron_expression`, `retry_count`, `retry_interval`, `monitor_timeout`, `creator`, `updater`, `deleted`)
SELECT 7851, 'Project AI daily snapshot Job', 2, 'projectAiAnalysisJob', 'snapshot', '0 0 2 * * ?', 0, 0, 0, 'system', 'system', b'0'
WHERE NOT EXISTS (
  SELECT 1 FROM `infra_job` j
  WHERE j.`handler_name` = 'projectAiAnalysisJob'
    AND j.`handler_param` = 'snapshot'
    AND j.`deleted` = b'0'
);

UPDATE `infra_job` j
SET j.`name` = 'Project AI daily snapshot Job',
    j.`cron_expression` = '0 0 2 * * ?',
    j.`retry_count` = 0,
    j.`retry_interval` = 0,
    j.`monitor_timeout` = 0,
    j.`updater` = 'system',
    j.`update_time` = CURRENT_TIMESTAMP,
    j.`deleted` = b'0'
WHERE j.`handler_name` = 'projectAiAnalysisJob'
  AND j.`handler_param` = 'snapshot';

-- Project menu and button permissions used by current project controllers.
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`) VALUES
(7800, '项目管理', '', 1, 35, 0, '/project', 'ep:briefcase', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7801, '项目看板', 'project:dashboard:query', 2, 10, 7800, 'dashboard', 'ep:data-analysis', 'project/dashboard/index', 'ProjectDashboard', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7802, '我的审批', 'project:approval:query', 2, 20, 7800, 'approval', 'ep:finished', 'project/approval/index', 'ProjectApproval', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7803, '审批处理', 'project:approval:update', 3, 10, 7802, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7804, '项目档案', 'project:base:query', 2, 25, 7800, 'base', 'ep:folder-opened', 'project/base/index', 'ProjectBase', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7805, '项目档案新增', 'project:base:create', 3, 10, 7804, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7806, '项目档案修改', 'project:base:update', 3, 20, 7804, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7807, '项目档案删除', 'project:base:delete', 3, 30, 7804, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7810, '费用申请', 'project:cost-apply:query', 2, 30, 7800, 'cost-apply', 'ep:money', 'project/costApply/index', 'ProjectCostApply', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7811, '费用申请新增', 'project:cost-apply:create', 3, 10, 7810, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7812, '费用申请修改', 'project:cost-apply:update', 3, 20, 7810, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7813, '费用申请删除', 'project:cost-apply:delete', 3, 30, 7810, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7820, '领料申请', 'project:material-requisition:query', 2, 40, 7800, 'material-requisition', 'ep:goods', 'project/materialRequisition/index', 'ProjectMaterialRequisition', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7821, '领料申请新增', 'project:material-requisition:create', 3, 10, 7820, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7822, '领料申请修改', 'project:material-requisition:update', 3, 20, 7820, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7823, '领料申请删除', 'project:material-requisition:delete', 3, 30, 7820, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7830, '项目报表', 'project:report:export', 2, 50, 7800, 'report', 'ep:download', 'project/report/index', 'ProjectReport', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7831, '报表定义查询', 'project:report-def:query', 3, 10, 7830, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7832, '报表定义新增', 'project:report-def:create', 3, 20, 7830, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7833, '报表定义修改', 'project:report-def:update', 3, 30, 7830, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7834, '项目报表查询', 'project:report:query', 3, 40, 7830, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7886, '成本台账', 'project:cost-ledger:query', 2, 52, 7800, 'cost-ledger', 'ep:coin', 'project/costLedger/index', 'ProjectCostLedger', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7887, '库存台账', 'project:stock-ledger:query', 2, 54, 7800, 'stock-ledger', 'ep:box', 'project/stockLedger/index', 'ProjectStockLedger', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7888, '回款记录', 'project:receipt-record:query', 2, 56, 7800, 'receipt-record', 'ep:wallet', 'project/receiptRecord/index', 'ProjectReceiptRecord', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7889, '回款记录新增', 'project:receipt-record:create', 3, 10, 7888, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7890, '回款记录修改', 'project:receipt-record:update', 3, 20, 7888, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7891, '回款记录删除', 'project:receipt-record:delete', 3, 30, 7888, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7892, '工序模板', 'project:process-template:query', 2, 58, 7800, 'process-template', 'ep:operation', 'project/processTemplate/index', 'ProjectProcessTemplate', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7893, '工序模板新增', 'project:process-template:create', 3, 10, 7892, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7894, '工序模板修改', 'project:process-template:update', 3, 20, 7892, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7895, '工序模板删除', 'project:process-template:delete', 3, 30, 7892, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7914, '技术准备', 'project:technical-prepare:query', 2, 59, 7800, 'technical-prepare', 'ep:document', 'project/technicalPrepare/index', 'ProjectTechnicalPrepare', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7915, '技术准备新增', 'project:technical-prepare:create', 3, 10, 7914, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7916, '技术准备修改', 'project:technical-prepare:update', 3, 20, 7914, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7896, '工序任务', 'project:process-task:query', 2, 60, 7800, 'process-task', 'ep:list', 'project/processTask/index', 'ProjectProcessTask', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7897, '工序任务新增', 'project:process-task:create', 3, 10, 7896, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7898, '工序任务修改', 'project:process-task:update', 3, 20, 7896, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7917, '调度记录', 'project:dispatch-history:query', 2, 61, 7800, 'dispatch-history', 'ep:connection', 'project/dispatchHistory/index', 'ProjectDispatchHistory', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7918, '质量验收', 'project:acceptance-record:query', 2, 63, 7800, 'acceptance-record', 'ep:checked', 'project/quality/acceptance/index', 'ProjectAcceptanceRecord', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7919, '质量验收新增', 'project:acceptance-record:create', 3, 10, 7918, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7920, '返工记录', 'project:rework-record:query', 2, 65, 7800, 'rework-record', 'ep:refresh', 'project/reworkRecord/index', 'ProjectReworkRecord', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7921, '返工记录修改', 'project:rework-record:update', 3, 20, 7920, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7899, '进度记录', 'project:progress-record:query', 2, 62, 7800, 'progress-record', 'ep:trend-charts', 'project/progressRecord/index', 'ProjectProgressRecord', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7900, '进度记录新增', 'project:progress-record:create', 3, 10, 7899, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7901, '工作汇报', 'project:work-report:query', 2, 64, 7800, 'work-report', 'ep:document', 'project/workReport/index', 'ProjectWorkReport', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7944, '工作汇报新增', 'project:work-report:create', 3, 10, 7901, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7945, '工作汇报修改', 'project:work-report:update', 3, 20, 7901, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7902, '项目物料', 'project:material:query', 2, 66, 7800, 'material', 'ep:collection', 'project/material/index', 'ProjectMaterial', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7903, '项目物料新增', 'project:material:create', 3, 10, 7902, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7904, '项目物料修改', 'project:material:update', 3, 20, 7902, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7905, '项目物料删除', 'project:material:delete', 3, 30, 7902, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7906, '物料入库', 'project:product-inbound:query', 2, 68, 7800, 'product-inbound', 'ep:download', 'project/material/inbound/index', 'ProjectProductInbound', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7907, '物料入库新增', 'project:product-inbound:create', 3, 10, 7906, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7908, '物料入库修改', 'project:product-inbound:update', 3, 20, 7906, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7909, '物料入库删除', 'project:product-inbound:delete', 3, 30, 7906, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7910, '成品出库', 'project:product-outbound:query', 2, 70, 7800, 'product-outbound', 'ep:upload', 'project/productOutbound/index', 'ProjectProductOutbound', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7911, '成品出库新增', 'project:product-outbound:create', 3, 10, 7910, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7912, '成品出库修改', 'project:product-outbound:update', 3, 20, 7910, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7913, '成品出库删除', 'project:product-outbound:delete', 3, 30, 7910, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7922, '交付签收', 'project:delivery-signoff:query', 2, 72, 7800, 'delivery-signoff', 'ep:finished', 'project/deliverySignoff/index', 'ProjectDeliverySignoff', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7923, '交付签收新增', 'project:delivery-signoff:create', 3, 10, 7922, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7999, '交付签收修改（确认/取消）', 'project:delivery-signoff:update', 3, 20, 7922, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7924, '计划审批', 'project:plan-approval:query', 2, 74, 7800, 'plan-approval', 'ep:tickets', 'project/planApproval/index', 'ProjectPlanApproval', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7925, '计划审批新增', 'project:plan-approval:create', 3, 10, 7924, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7926, '计划审批修改', 'project:plan-approval:update', 3, 20, 7924, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7927, '工序交接审核', 'project:process-handover:query', 2, 61, 7800, 'process-handover', 'ep:connection', 'project/process/handover/index', 'ProjectProcessHandover', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7928, '工序交接审核处理', 'project:process-handover:update', 3, 10, 7927, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7929, '合同管理', 'project:contract:query', 2, 27, 7800, 'contract', 'ep:document', 'project/contract/index', 'ProjectContract', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7930, '合同新增', 'project:contract:create', 3, 10, 7929, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7931, '合同修改', 'project:contract:update', 3, 20, 7929, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7932, '合同作废', 'project:contract:void', 3, 30, 7929, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7933, '合同归集订单', 'project:contract:bind', 3, 40, 7929, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7934, '订单移出合同', 'project:contract:unbind', 3, 50, 7929, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7935, '订单转移合同', 'project:contract:transfer', 3, 60, 7929, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7936, '业务附件查询', 'project:attachment:query', 3, 80, 7800, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7937, '业务附件新增', 'project:attachment:create', 3, 81, 7800, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7938, '业务附件删除', 'project:attachment:delete', 3, 82, 7800, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7939, '打印模板查询', 'project:print-template:query', 3, 83, 7800, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7940, '打印模板新增', 'project:print-template:create', 3, 84, 7800, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7941, '打印模板修改', 'project:print-template:update', 3, 85, 7800, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7942, '质量追溯查询', 'project:quality-trace:query', 3, 86, 7800, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7943, '项目操作日志查询', 'project:operation-log:query', 3, 87, 7800, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
  `name` = VALUES(`name`),
  `permission` = VALUES(`permission`),
  `type` = VALUES(`type`),
  `sort` = VALUES(`sort`),
  `parent_id` = VALUES(`parent_id`),
  `path` = VALUES(`path`),
  `icon` = VALUES(`icon`),
  `component` = VALUES(`component`),
  `component_name` = VALUES(`component_name`),
  `status` = VALUES(`status`),
  `visible` = VALUES(`visible`),
  `keep_alive` = VALUES(`keep_alive`),
  `always_show` = VALUES(`always_show`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

-- Acceptance application permissions. The application endpoints are separate
-- from the legacy direct acceptance-record endpoint.
-- Keep actions under the project root so role selection is independent of the query menu.
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`) VALUES
(7946, '验收申请', 'project:acceptance-application:query', 2, 64, 7800, 'acceptance-application', 'ep:checked', 'project/quality/acceptanceApplication/index', 'ProjectAcceptanceApplication', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7947, '验收申请新增', 'project:acceptance-application:create', 3, 10, 7800, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7948, '验收申请提交处理', 'project:acceptance-application:update', 3, 20, 7800, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
  `name` = VALUES(`name`), `permission` = VALUES(`permission`), `parent_id` = VALUES(`parent_id`),
  `component` = VALUES(`component`), `component_name` = VALUES(`component_name`),
  `updater` = 'system', `update_time` = CURRENT_TIMESTAMP, `deleted` = b'0';

-- Warranty and after-sales management permissions.
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`) VALUES
(7949, '质保管理', 'project:warranty:query', 2, 76, 7800, 'warranty', 'ep:service', 'project/warranty/index', 'ProjectWarranty', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7981, '质保记录新增', 'project:warranty:create', 3, 10, 7949, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7982, '质保售后处理', 'project:warranty:update', 3, 20, 7949, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
  `name` = VALUES(`name`),
  `permission` = VALUES(`permission`),
  `type` = VALUES(`type`),
  `sort` = VALUES(`sort`),
  `parent_id` = VALUES(`parent_id`),
  `path` = VALUES(`path`),
  `icon` = VALUES(`icon`),
  `component` = VALUES(`component`),
  `component_name` = VALUES(`component_name`),
  `status` = VALUES(`status`),
  `visible` = VALUES(`visible`),
  `keep_alive` = VALUES(`keep_alive`),
  `always_show` = VALUES(`always_show`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

-- Dynamic configuration read permission for form/list metadata.
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`) VALUES
(7808, '动态配置查询', 'project:config:query', 3, 40, 7800, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
  `name` = VALUES(`name`),
  `permission` = VALUES(`permission`),
  `type` = VALUES(`type`),
  `sort` = VALUES(`sort`),
  `parent_id` = VALUES(`parent_id`),
  `path` = VALUES(`path`),
  `icon` = VALUES(`icon`),
  `component` = VALUES(`component`),
  `component_name` = VALUES(`component_name`),
  `status` = VALUES(`status`),
  `visible` = VALUES(`visible`),
  `keep_alive` = VALUES(`keep_alive`),
  `always_show` = VALUES(`always_show`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

-- Object-definition management is limited to project management roles.
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`) VALUES
(7858, '项目对象定义', 'project:object-def:query', 2, 43, 7800, 'object-def', 'ep:files', 'project/objectDef/index', 'ProjectObjectDef', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7859, '项目对象定义新增', 'project:object-def:create', 3, 10, 7858, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7860, '项目对象定义修改', 'project:object-def:update', 3, 20, 7858, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7861, '项目对象定义删除', 'project:object-def:delete', 3, 30, 7858, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
  `name` = VALUES(`name`),
  `permission` = VALUES(`permission`),
  `type` = VALUES(`type`),
  `sort` = VALUES(`sort`),
  `parent_id` = VALUES(`parent_id`),
  `path` = VALUES(`path`),
  `icon` = VALUES(`icon`),
  `component` = VALUES(`component`),
  `component_name` = VALUES(`component_name`),
  `status` = VALUES(`status`),
  `visible` = VALUES(`visible`),
  `keep_alive` = VALUES(`keep_alive`),
  `always_show` = VALUES(`always_show`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

-- Field-definition management is limited to project management roles.
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`) VALUES
(7854, '项目字段定义', 'project:field-def:query', 2, 44, 7800, 'field-def', 'ep:collection-tag', 'project/fieldDef/index', 'ProjectFieldDef', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7855, '项目字段定义新增', 'project:field-def:create', 3, 10, 7854, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7856, '项目字段定义修改', 'project:field-def:update', 3, 20, 7854, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7857, '项目字段定义删除', 'project:field-def:delete', 3, 30, 7854, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
  `name` = VALUES(`name`),
  `permission` = VALUES(`permission`),
  `type` = VALUES(`type`),
  `sort` = VALUES(`sort`),
  `parent_id` = VALUES(`parent_id`),
  `path` = VALUES(`path`),
  `icon` = VALUES(`icon`),
  `component` = VALUES(`component`),
  `component_name` = VALUES(`component_name`),
  `status` = VALUES(`status`),
  `visible` = VALUES(`visible`),
  `keep_alive` = VALUES(`keep_alive`),
  `always_show` = VALUES(`always_show`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

-- Configuration management is limited to project management roles.
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`) VALUES
(7809, '项目字段权限', 'project:field-permission:query', 2, 45, 7800, 'field-permission', 'ep:setting', 'project/fieldPermission/index', 'ProjectFieldPermission', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7851, '项目字段权限新增', 'project:field-permission:create', 3, 10, 7809, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7852, '项目字段权限修改', 'project:field-permission:update', 3, 20, 7809, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7853, '项目字段权限删除', 'project:field-permission:delete', 3, 30, 7809, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
  `name` = VALUES(`name`),
  `permission` = VALUES(`permission`),
  `type` = VALUES(`type`),
  `sort` = VALUES(`sort`),
  `parent_id` = VALUES(`parent_id`),
  `path` = VALUES(`path`),
  `icon` = VALUES(`icon`),
  `component` = VALUES(`component`),
  `component_name` = VALUES(`component_name`),
  `status` = VALUES(`status`),
  `visible` = VALUES(`visible`),
  `keep_alive` = VALUES(`keep_alive`),
  `always_show` = VALUES(`always_show`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

-- Form-definition management is limited to project management roles.
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`) VALUES
(7866, '项目表单定义', 'project:form-def:query', 2, 46, 7800, 'form-def', 'ep:document', 'project/formDef/index', 'ProjectFormDef', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7867, '项目表单定义新增', 'project:form-def:create', 3, 10, 7866, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7868, '项目表单定义修改', 'project:form-def:update', 3, 20, 7866, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7869, '项目表单定义删除', 'project:form-def:delete', 3, 30, 7866, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
  `name` = VALUES(`name`),
  `permission` = VALUES(`permission`),
  `type` = VALUES(`type`),
  `sort` = VALUES(`sort`),
  `parent_id` = VALUES(`parent_id`),
  `path` = VALUES(`path`),
  `icon` = VALUES(`icon`),
  `component` = VALUES(`component`),
  `component_name` = VALUES(`component_name`),
  `status` = VALUES(`status`),
  `visible` = VALUES(`visible`),
  `keep_alive` = VALUES(`keep_alive`),
  `always_show` = VALUES(`always_show`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

-- Form-group-definition management is limited to project management roles.
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`) VALUES
(7874, '项目表单分组定义', 'project:form-group-def:query', 2, 47, 7800, 'form-group-def', 'ep:folder', 'project/formGroupDef/index', 'ProjectFormGroupDef', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7875, '项目表单分组定义新增', 'project:form-group-def:create', 3, 10, 7874, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7876, '项目表单分组定义修改', 'project:form-group-def:update', 3, 20, 7874, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7877, '项目表单分组定义删除', 'project:form-group-def:delete', 3, 30, 7874, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
  `name` = VALUES(`name`),
  `permission` = VALUES(`permission`),
  `type` = VALUES(`type`),
  `sort` = VALUES(`sort`),
  `parent_id` = VALUES(`parent_id`),
  `path` = VALUES(`path`),
  `icon` = VALUES(`icon`),
  `component` = VALUES(`component`),
  `component_name` = VALUES(`component_name`),
  `status` = VALUES(`status`),
  `visible` = VALUES(`visible`),
  `keep_alive` = VALUES(`keep_alive`),
  `always_show` = VALUES(`always_show`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

-- Form-field-definition management is limited to project management roles.
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`) VALUES
(7870, '项目表单字段定义', 'project:form-field-def:query', 2, 48, 7800, 'form-field-def', 'ep:document-copy', 'project/formFieldDef/index', 'ProjectFormFieldDef', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7871, '项目表单字段定义新增', 'project:form-field-def:create', 3, 10, 7870, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7872, '项目表单字段定义修改', 'project:form-field-def:update', 3, 20, 7870, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7873, '项目表单字段定义删除', 'project:form-field-def:delete', 3, 30, 7870, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
  `name` = VALUES(`name`),
  `permission` = VALUES(`permission`),
  `type` = VALUES(`type`),
  `sort` = VALUES(`sort`),
  `parent_id` = VALUES(`parent_id`),
  `path` = VALUES(`path`),
  `icon` = VALUES(`icon`),
  `component` = VALUES(`component`),
  `component_name` = VALUES(`component_name`),
  `status` = VALUES(`status`),
  `visible` = VALUES(`visible`),
  `keep_alive` = VALUES(`keep_alive`),
  `always_show` = VALUES(`always_show`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

-- List-view-definition management is limited to project management roles.
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`) VALUES
(7878, '项目列表视图定义', 'project:list-view-def:query', 2, 49, 7800, 'list-view-def', 'ep:list', 'project/listViewDef/index', 'ProjectListViewDef', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7879, '项目列表视图定义新增', 'project:list-view-def:create', 3, 10, 7878, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7880, '项目列表视图定义修改', 'project:list-view-def:update', 3, 20, 7878, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7881, '项目列表视图定义删除', 'project:list-view-def:delete', 3, 30, 7878, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
  `name` = VALUES(`name`),
  `permission` = VALUES(`permission`),
  `type` = VALUES(`type`),
  `sort` = VALUES(`sort`),
  `parent_id` = VALUES(`parent_id`),
  `path` = VALUES(`path`),
  `icon` = VALUES(`icon`),
  `component` = VALUES(`component`),
  `component_name` = VALUES(`component_name`),
  `status` = VALUES(`status`),
  `visible` = VALUES(`visible`),
  `keep_alive` = VALUES(`keep_alive`),
  `always_show` = VALUES(`always_show`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

-- List-column-definition management is limited to project management roles.
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`) VALUES
(7882, '项目列表字段定义', 'project:list-column-def:query', 2, 50, 7800, 'list-column-def', 'ep:grid', 'project/listColumnDef/index', 'ProjectListColumnDef', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7883, '项目列表字段定义新增', 'project:list-column-def:create', 3, 10, 7882, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7884, '项目列表字段定义修改', 'project:list-column-def:update', 3, 20, 7882, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7885, '项目列表字段定义删除', 'project:list-column-def:delete', 3, 30, 7882, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
  `name` = VALUES(`name`),
  `permission` = VALUES(`permission`),
  `type` = VALUES(`type`),
  `sort` = VALUES(`sort`),
  `parent_id` = VALUES(`parent_id`),
  `path` = VALUES(`path`),
  `icon` = VALUES(`icon`),
  `component` = VALUES(`component`),
  `component_name` = VALUES(`component_name`),
  `status` = VALUES(`status`),
  `visible` = VALUES(`visible`),
  `keep_alive` = VALUES(`keep_alive`),
  `always_show` = VALUES(`always_show`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

-- Project AI menu and trigger permissions.
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`) VALUES
(7840, 'Qwen 凭据配置', 'project:ai:query', 2, 60, 7800, 'ai', 'ep:magic-stick', 'project/ai/index', 'ProjectAi', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7841, 'AI 分析触发', 'project:ai:analyze', 3, 10, 7840, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7842, 'AI 反馈', 'project:ai:feedback', 3, 20, 7840, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7843, 'AI 规则查询', 'project:ai-rule:query', 3, 30, 7840, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7844, 'AI 规则创建', 'project:ai-rule:create', 3, 40, 7840, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7845, 'AI 规则更新', 'project:ai-rule:update', 3, 50, 7840, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7846, 'AI 规则删除', 'project:ai-rule:delete', 3, 60, 7840, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7847, 'Qwen 凭据查询', 'project:ai-credential:query', 3, 70, 7840, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7848, 'Qwen 凭据更新', 'project:ai-credential:update', 3, 80, 7840, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
  `name` = VALUES(`name`),
  `permission` = VALUES(`permission`),
  `type` = VALUES(`type`),
  `sort` = VALUES(`sort`),
  `parent_id` = VALUES(`parent_id`),
  `path` = VALUES(`path`),
  `icon` = VALUES(`icon`),
  `component` = VALUES(`component`),
  `component_name` = VALUES(`component_name`),
  `status` = VALUES(`status`),
  `visible` = VALUES(`visible`),
  `keep_alive` = VALUES(`keep_alive`),
  `always_show` = VALUES(`always_show`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

-- AI dashboard menu and role bindings.
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`) VALUES
(7979, 'AI 辅助分析', 'project:ai:query', 2, 62, 7800, 'ai/dashboard', 'ep:data-analysis', 'project/ai/dashboard', 'ProjectAiDashboard', 0, b'1', b'1', b'1', 'system', 'system', b'0'),
(7980, 'AI辅助分析触发', 'project:ai:analyze', 3, 10, 7979, '', '', NULL, NULL, 0, b'1', b'1', b'1', 'system', 'system', b'0')
ON DUPLICATE KEY UPDATE
  `name` = VALUES(`name`),
  `permission` = VALUES(`permission`),
  `type` = VALUES(`type`),
  `sort` = VALUES(`sort`),
  `parent_id` = VALUES(`parent_id`),
  `path` = VALUES(`path`),
  `icon` = VALUES(`icon`),
  `component` = VALUES(`component`),
  `component_name` = VALUES(`component_name`),
  `status` = VALUES(`status`),
  `visible` = VALUES(`visible`),
  `keep_alive` = VALUES(`keep_alive`),
  `always_show` = VALUES(`always_show`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

-- Default AI threshold rules. Values match rule-engine defaults so initial
-- seed does not change analyzer behavior; reruns preserve operator-managed
-- rule_config, enabled state, sort order, and soft-delete state.
INSERT INTO `project_ai_rule_def` (`id`, `rule_code`, `rule_name`, `biz_object`, `analysis_type`, `rule_type`, `rule_config`, `prompt_template`, `enabled`, `sort_no`, `version`, `creator`, `updater`, `deleted`, `tenant_id`) VALUES
(7860, 'ai_project_risk_default_threshold', 'Default project risk threshold rule', 'project', 'project_risk', 'threshold',
 JSON_OBJECT('totalCostRateMediumThreshold', '0.8500', 'totalCostRateHighThreshold', '0.9500', 'paymentLagThreshold', '0.3000'),
 NULL, 1, 10, 1, 'system', 'system', b'0', 1),
(7861, 'ai_cost_apply_risk_default_threshold', 'Default cost application risk threshold rule', 'cost_apply', 'cost_apply_risk', 'threshold',
 JSON_OBJECT('applyAmountRateMediumThreshold', '0.0800', 'applyAmountRateHighThreshold', '0.1500', 'projectedCostRateHighThreshold', '0.9500'),
 NULL, 1, 20, 1, 'system', 'system', b'0', 1),
(7862, 'ai_material_requisition_risk_default_threshold', 'Default material requisition risk threshold rule', 'material_requisition', 'material_requisition_risk', 'threshold',
 JSON_OBJECT('referencePriceRateMediumThreshold', '1.2000'),
 NULL, 1, 30, 1, 'system', 'system', b'0', 1),
(7863, 'ai_inventory_warning_default_threshold', 'Default inventory warning threshold rule', 'inventory', 'inventory_warning', 'threshold',
 JSON_OBJECT('frequentOutboundCountThreshold', '2'),
 NULL, 1, 40, 1, 'system', 'system', b'0', 1)
ON DUPLICATE KEY UPDATE
  `rule_name` = VALUES(`rule_name`),
  `biz_object` = VALUES(`biz_object`),
  `analysis_type` = VALUES(`analysis_type`),
  `rule_type` = VALUES(`rule_type`),
  `prompt_template` = VALUES(`prompt_template`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP;

-- Project business roles. Yudao's built-in system_role.data_scope is global, while
-- resource-specific access is constrained by role-menu permission bindings below.
-- Adopt the prior warehouse role in place when it is unambiguous.
UPDATE `system_role` old_role
LEFT JOIN `system_role` current_role ON current_role.`tenant_id` = 1
  AND current_role.`code` = 'project_warehouse_keeper'
LEFT JOIN `system_role` duplicate_role ON duplicate_role.`tenant_id` = 1
  AND duplicate_role.`code` = '库管' AND duplicate_role.`deleted` = b'0'
  AND duplicate_role.`id` <> old_role.`id`
SET old_role.`code` = 'project_warehouse_keeper',
    old_role.`type` = 1
WHERE old_role.`tenant_id` = 1 AND old_role.`status` = 0 AND old_role.`deleted` = b'0'
  AND CAST(old_role.`code` AS BINARY) = CAST('库管' AS BINARY)
  AND CAST(old_role.`name` AS BINARY) = CAST('库管' AS BINARY)
  AND current_role.`id` IS NULL AND duplicate_role.`id` IS NULL;

UPDATE `system_role`
SET `type` = 1
WHERE `tenant_id` = 1 AND `status` = 0 AND `deleted` = b'0' AND `type` <> 1
  AND CAST(`code` AS BINARY) = CAST('project_warehouse_keeper' AS BINARY);

INSERT INTO `system_role` (`name`, `code`, `sort`, `data_scope`, `data_scope_dept_ids`, `status`, `type`, `remark`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT x.`role_name`, x.`role_code`, x.`sort_no`, x.`data_scope`, '', 0,
  CASE WHEN x.`role_code` IN ('project_finance', 'project_warehouse_keeper', 'project_purchase') THEN 1 ELSE 2 END,
  x.`remark`, 'system', 'system', b'0', 1
FROM (
  SELECT 'project_leader' AS `role_code`, 1 AS `data_scope`, '项目领导' AS `role_name`, 210 AS `sort_no`, '项目经营与报表查看' AS `remark`
  UNION ALL SELECT 'project_prod_admin', 1, '生产部管理员', 220, '项目、工序、申请管理'
  UNION ALL SELECT 'project_dispatcher', 1, '生产调度', 230, '项目与工序调度'
  UNION ALL SELECT 'project_workshop_manager', 4, '车间主管', 240, '本部门及下级数据'
  UNION ALL SELECT 'project_workshop_stat', 3, '车间统计', 250, '本部门数据'
  UNION ALL SELECT 'project_worker', 5, '维修人员', 260, '本人数据'
  UNION ALL SELECT 'project_purchase', 1, '采购人员', 270, '领料申请与采购确认节点'
  UNION ALL SELECT 'project_finance', 1, '财务人员', 280, '费用申请与财务确认节点'
  UNION ALL SELECT 'project_warehouse_keeper', 1, '库管', 290, '仓库核对角色'
) x
WHERE NOT EXISTS (
  SELECT 1 FROM `system_role` r
  WHERE r.`tenant_id` = 1
    AND (r.`code` = x.`role_code` OR (x.`role_code` = 'project_warehouse_keeper' AND r.`code` = '库管'))
);

UPDATE `system_role` r
JOIN (
  SELECT 'project_leader' AS `role_code`, 1 AS `data_scope`, '项目领导' AS `role_name`, 210 AS `sort_no`, '项目经营与报表查看' AS `remark`
  UNION ALL SELECT 'project_prod_admin', 1, '生产部管理员', 220, '项目、工序、申请管理'
  UNION ALL SELECT 'project_dispatcher', 1, '生产调度', 230, '项目与工序调度'
  UNION ALL SELECT 'project_workshop_manager', 4, '车间主管', 240, '本部门及下级数据'
  UNION ALL SELECT 'project_workshop_stat', 3, '车间统计', 250, '本部门数据'
  UNION ALL SELECT 'project_worker', 5, '维修人员', 260, '本人数据'
  UNION ALL SELECT 'project_purchase', 1, '采购人员', 270, '领料申请与采购确认节点'
  UNION ALL SELECT 'project_finance', 1, '财务人员', 280, '费用申请与财务确认节点'
) x ON x.`role_code` = r.`code`
SET r.`name` = x.`role_name`,
    r.`sort` = x.`sort_no`,
    r.`data_scope` = x.`data_scope`,
    r.`status` = 0,
    r.`type` = CASE WHEN x.`role_code` IN ('project_finance', 'project_purchase') THEN 1 ELSE 2 END,
    r.`remark` = x.`remark`,
    r.`updater` = 'system',
    r.`update_time` = CURRENT_TIMESTAMP,
    r.`deleted` = b'0'
WHERE r.`tenant_id` = 1;

-- Root project menu for roles that have at least one project menu permission.
INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', 1
FROM `system_role` r
JOIN `system_menu` m ON m.`id` = 7800
WHERE r.`tenant_id` = 1
  AND r.`code` IN (
    'project_leader', 'project_prod_admin', 'project_dispatcher',
    'project_workshop_manager', 'project_workshop_stat',
    'project_purchase', 'project_finance'
  )
  AND NOT EXISTS (
    SELECT 1 FROM `system_role_menu` rm
    WHERE rm.`role_id` = r.`id`
      AND rm.`menu_id` = m.`id`
      AND rm.`tenant_id` = 1
  );

UPDATE `system_role_menu` rm
JOIN `system_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = 1
SET rm.`deleted` = b'0',
    rm.`updater` = 'system',
    rm.`update_time` = CURRENT_TIMESTAMP
WHERE rm.`tenant_id` = 1
  AND rm.`menu_id` = 7800
  AND r.`code` IN (
    'project_leader', 'project_prod_admin', 'project_dispatcher',
    'project_workshop_manager', 'project_workshop_stat',
    'project_purchase', 'project_finance'
  );

-- Role-menu bindings are the only permitted N:N relation for permissions.
INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', 1
FROM (
  SELECT 'project_leader' AS `role_code`, 'project:dashboard:query' AS `permission_code`
  UNION ALL SELECT 'project_leader', 'project:approval:query'
  UNION ALL SELECT 'project_leader', 'project:approval:update'
  UNION ALL SELECT 'project_leader', 'project:base:create'
  UNION ALL SELECT 'project_leader', 'project:base:update'
  UNION ALL SELECT 'project_leader', 'project:base:delete'
  UNION ALL SELECT 'project_leader', 'project:base:query'
  UNION ALL SELECT 'project_leader', 'project:cost-apply:create'
  UNION ALL SELECT 'project_leader', 'project:cost-apply:update'
  UNION ALL SELECT 'project_leader', 'project:cost-apply:delete'
  UNION ALL SELECT 'project_leader', 'project:cost-apply:query'
  UNION ALL SELECT 'project_leader', 'project:material-requisition:create'
  UNION ALL SELECT 'project_leader', 'project:material-requisition:update'
  UNION ALL SELECT 'project_leader', 'project:material-requisition:delete'
  UNION ALL SELECT 'project_leader', 'project:material-requisition:query'
  UNION ALL SELECT 'project_leader', 'project:plan-approval:create'
  UNION ALL SELECT 'project_leader', 'project:plan-approval:update'
  UNION ALL SELECT 'project_leader', 'project:plan-approval:query'
  UNION ALL SELECT 'project_leader', 'project:material:create'
  UNION ALL SELECT 'project_leader', 'project:material:update'
  UNION ALL SELECT 'project_leader', 'project:material:delete'
  UNION ALL SELECT 'project_leader', 'project:material:query'
  UNION ALL SELECT 'project_leader', 'project:work-report:create'
  UNION ALL SELECT 'project_leader', 'project:work-report:query'
  UNION ALL SELECT 'project_leader', 'project:report:export'
  UNION ALL SELECT 'project_leader', 'project:report:query'
  UNION ALL SELECT 'project_leader', 'project:report-def:query'
  UNION ALL SELECT 'project_leader', 'project:report-def:create'
  UNION ALL SELECT 'project_leader', 'project:report-def:update'
  UNION ALL SELECT 'project_leader', 'project:cost-ledger:query'
  UNION ALL SELECT 'project_leader', 'project:stock-ledger:query'
  UNION ALL SELECT 'project_leader', 'project:receipt-record:query'
  UNION ALL SELECT 'project_leader', 'project:receipt-record:create'
  UNION ALL SELECT 'project_leader', 'project:receipt-record:update'
  UNION ALL SELECT 'project_leader', 'project:receipt-record:delete'
  UNION ALL SELECT 'project_leader', 'project:process-template:query'
  UNION ALL SELECT 'project_leader', 'project:process-template:create'
  UNION ALL SELECT 'project_leader', 'project:process-template:update'
  UNION ALL SELECT 'project_leader', 'project:process-template:delete'
  UNION ALL SELECT 'project_leader', 'project:technical-prepare:query'
  UNION ALL SELECT 'project_leader', 'project:technical-prepare:create'
  UNION ALL SELECT 'project_leader', 'project:technical-prepare:update'
  UNION ALL SELECT 'project_leader', 'project:process-task:query'
  UNION ALL SELECT 'project_leader', 'project:process-task:create'
  UNION ALL SELECT 'project_leader', 'project:process-task:update'
  UNION ALL SELECT 'project_leader', 'project:dispatch-history:query'
  UNION ALL SELECT 'project_leader', 'project:acceptance-record:query'
  UNION ALL SELECT 'project_leader', 'project:acceptance-record:create'
  UNION ALL SELECT 'project_leader', 'project:rework-record:query'
  UNION ALL SELECT 'project_leader', 'project:rework-record:update'
  UNION ALL SELECT 'project_leader', 'project:progress-record:query'
  UNION ALL SELECT 'project_leader', 'project:progress-record:create'
  UNION ALL SELECT 'project_prod_admin', 'project:dashboard:query'
  UNION ALL SELECT 'project_prod_admin', 'project:approval:query'
  UNION ALL SELECT 'project_prod_admin', 'project:approval:update'
  UNION ALL SELECT 'project_prod_admin', 'project:base:create'
  UNION ALL SELECT 'project_prod_admin', 'project:base:update'
  UNION ALL SELECT 'project_prod_admin', 'project:base:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:base:query'
  UNION ALL SELECT 'project_prod_admin', 'project:cost-apply:create'
  UNION ALL SELECT 'project_prod_admin', 'project:cost-apply:update'
  UNION ALL SELECT 'project_prod_admin', 'project:cost-apply:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:cost-apply:query'
  UNION ALL SELECT 'project_prod_admin', 'project:material-requisition:create'
  UNION ALL SELECT 'project_prod_admin', 'project:material-requisition:update'
  UNION ALL SELECT 'project_prod_admin', 'project:material-requisition:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:material-requisition:query'
  UNION ALL SELECT 'project_prod_admin', 'project:plan-approval:create'
  UNION ALL SELECT 'project_prod_admin', 'project:plan-approval:update'
  UNION ALL SELECT 'project_prod_admin', 'project:plan-approval:query'
  UNION ALL SELECT 'project_prod_admin', 'project:material:create'
  UNION ALL SELECT 'project_prod_admin', 'project:material:update'
  UNION ALL SELECT 'project_prod_admin', 'project:material:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:material:query'
  UNION ALL SELECT 'project_prod_admin', 'project:work-report:create'
  UNION ALL SELECT 'project_prod_admin', 'project:work-report:query'
  UNION ALL SELECT 'project_prod_admin', 'project:report:export'
  UNION ALL SELECT 'project_prod_admin', 'project:report:query'
  UNION ALL SELECT 'project_prod_admin', 'project:report-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:report-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:report-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:cost-ledger:query'
  UNION ALL SELECT 'project_prod_admin', 'project:stock-ledger:query'
  UNION ALL SELECT 'project_prod_admin', 'project:receipt-record:query'
  UNION ALL SELECT 'project_prod_admin', 'project:receipt-record:create'
  UNION ALL SELECT 'project_prod_admin', 'project:receipt-record:update'
  UNION ALL SELECT 'project_prod_admin', 'project:receipt-record:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:process-template:query'
  UNION ALL SELECT 'project_prod_admin', 'project:process-template:create'
  UNION ALL SELECT 'project_prod_admin', 'project:process-template:update'
  UNION ALL SELECT 'project_prod_admin', 'project:process-template:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:technical-prepare:query'
  UNION ALL SELECT 'project_prod_admin', 'project:technical-prepare:create'
  UNION ALL SELECT 'project_prod_admin', 'project:technical-prepare:update'
  UNION ALL SELECT 'project_prod_admin', 'project:process-task:query'
  UNION ALL SELECT 'project_prod_admin', 'project:process-task:create'
  UNION ALL SELECT 'project_prod_admin', 'project:process-task:update'
  UNION ALL SELECT 'project_prod_admin', 'project:dispatch-history:query'
  UNION ALL SELECT 'project_prod_admin', 'project:acceptance-record:query'
  UNION ALL SELECT 'project_prod_admin', 'project:acceptance-record:create'
  UNION ALL SELECT 'project_prod_admin', 'project:rework-record:query'
  UNION ALL SELECT 'project_prod_admin', 'project:rework-record:update'
  UNION ALL SELECT 'project_prod_admin', 'project:progress-record:query'
  UNION ALL SELECT 'project_prod_admin', 'project:progress-record:create'
  UNION ALL SELECT 'project_dispatcher', 'project:dashboard:query'
  UNION ALL SELECT 'project_dispatcher', 'project:approval:query'
  UNION ALL SELECT 'project_dispatcher', 'project:approval:update'
  UNION ALL SELECT 'project_dispatcher', 'project:base:create'
  UNION ALL SELECT 'project_dispatcher', 'project:base:update'
  UNION ALL SELECT 'project_dispatcher', 'project:base:delete'
  UNION ALL SELECT 'project_dispatcher', 'project:base:query'
  UNION ALL SELECT 'project_dispatcher', 'project:cost-apply:create'
  UNION ALL SELECT 'project_dispatcher', 'project:cost-apply:update'
  UNION ALL SELECT 'project_dispatcher', 'project:cost-apply:delete'
  UNION ALL SELECT 'project_dispatcher', 'project:cost-apply:query'
  UNION ALL SELECT 'project_dispatcher', 'project:material-requisition:create'
  UNION ALL SELECT 'project_dispatcher', 'project:material-requisition:update'
  UNION ALL SELECT 'project_dispatcher', 'project:material-requisition:delete'
  UNION ALL SELECT 'project_dispatcher', 'project:material-requisition:query'
  UNION ALL SELECT 'project_dispatcher', 'project:plan-approval:create'
  UNION ALL SELECT 'project_dispatcher', 'project:plan-approval:update'
  UNION ALL SELECT 'project_dispatcher', 'project:plan-approval:query'
  UNION ALL SELECT 'project_dispatcher', 'project:material:create'
  UNION ALL SELECT 'project_dispatcher', 'project:material:update'
  UNION ALL SELECT 'project_dispatcher', 'project:material:delete'
  UNION ALL SELECT 'project_dispatcher', 'project:material:query'
  UNION ALL SELECT 'project_dispatcher', 'project:work-report:create'
  UNION ALL SELECT 'project_dispatcher', 'project:work-report:query'
  UNION ALL SELECT 'project_dispatcher', 'project:report:export'
  UNION ALL SELECT 'project_dispatcher', 'project:report-def:query'
  UNION ALL SELECT 'project_dispatcher', 'project:report:query'
  UNION ALL SELECT 'project_dispatcher', 'project:cost-ledger:query'
  UNION ALL SELECT 'project_dispatcher', 'project:stock-ledger:query'
  UNION ALL SELECT 'project_dispatcher', 'project:technical-prepare:query'
  UNION ALL SELECT 'project_dispatcher', 'project:technical-prepare:create'
  UNION ALL SELECT 'project_dispatcher', 'project:technical-prepare:update'
  UNION ALL SELECT 'project_dispatcher', 'project:process-task:query'
  UNION ALL SELECT 'project_dispatcher', 'project:process-task:create'
  UNION ALL SELECT 'project_dispatcher', 'project:process-task:update'
  UNION ALL SELECT 'project_dispatcher', 'project:dispatch-history:query'
  UNION ALL SELECT 'project_dispatcher', 'project:acceptance-record:query'
  UNION ALL SELECT 'project_dispatcher', 'project:acceptance-record:create'
  UNION ALL SELECT 'project_dispatcher', 'project:rework-record:query'
  UNION ALL SELECT 'project_dispatcher', 'project:rework-record:update'
  UNION ALL SELECT 'project_dispatcher', 'project:progress-record:query'
  UNION ALL SELECT 'project_dispatcher', 'project:progress-record:create'
  UNION ALL SELECT 'project_workshop_manager', 'project:dashboard:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:approval:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:approval:update'
  UNION ALL SELECT 'project_workshop_manager', 'project:base:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:cost-apply:create'
  UNION ALL SELECT 'project_workshop_manager', 'project:cost-apply:update'
  UNION ALL SELECT 'project_workshop_manager', 'project:cost-apply:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:material-requisition:create'
  UNION ALL SELECT 'project_workshop_manager', 'project:material-requisition:update'
  UNION ALL SELECT 'project_workshop_manager', 'project:material-requisition:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:plan-approval:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:material:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:work-report:create'
  UNION ALL SELECT 'project_workshop_manager', 'project:work-report:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:stock-ledger:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:acceptance-record:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:acceptance-record:create'
  UNION ALL SELECT 'project_workshop_manager', 'project:rework-record:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:rework-record:update'
  UNION ALL SELECT 'project_workshop_stat', 'project:dashboard:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:base:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:cost-apply:create'
  UNION ALL SELECT 'project_workshop_stat', 'project:cost-apply:update'
  UNION ALL SELECT 'project_workshop_stat', 'project:cost-apply:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:material-requisition:create'
  UNION ALL SELECT 'project_workshop_stat', 'project:material-requisition:update'
  UNION ALL SELECT 'project_workshop_stat', 'project:material-requisition:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:plan-approval:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:material:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:work-report:create'
  UNION ALL SELECT 'project_workshop_stat', 'project:work-report:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:stock-ledger:query'
  UNION ALL SELECT 'project_purchase', 'project:approval:query'
  UNION ALL SELECT 'project_purchase', 'project:approval:update'
  UNION ALL SELECT 'project_purchase', 'project:material-requisition:query'
  UNION ALL SELECT 'project_purchase', 'project:material-requisition:update'
  UNION ALL SELECT 'project_purchase', 'project:plan-approval:query'
  UNION ALL SELECT 'project_purchase', 'project:plan-approval:update'
  UNION ALL SELECT 'project_purchase', 'project:material:query'
  UNION ALL SELECT 'project_purchase', 'project:stock-ledger:query'
  UNION ALL SELECT 'project_finance', 'project:approval:query'
  UNION ALL SELECT 'project_finance', 'project:approval:update'
  UNION ALL SELECT 'project_finance', 'project:cost-apply:query'
  UNION ALL SELECT 'project_finance', 'project:cost-apply:update'
  UNION ALL SELECT 'project_finance', 'project:plan-approval:query'
  UNION ALL SELECT 'project_finance', 'project:plan-approval:update'
  UNION ALL SELECT 'project_finance', 'project:cost-ledger:query'
  UNION ALL SELECT 'project_finance', 'project:receipt-record:query'
  UNION ALL SELECT 'project_finance', 'project:receipt-record:create'
  UNION ALL SELECT 'project_finance', 'project:receipt-record:update'
  UNION ALL SELECT 'project_finance', 'project:receipt-record:delete'
  UNION ALL SELECT 'project_leader', 'project:process-handover:query'
  UNION ALL SELECT 'project_leader', 'project:process-handover:update'
  UNION ALL SELECT 'project_leader', 'project:contract:query'
  UNION ALL SELECT 'project_leader', 'project:contract:create'
  UNION ALL SELECT 'project_leader', 'project:contract:update'
  UNION ALL SELECT 'project_leader', 'project:contract:void'
  UNION ALL SELECT 'project_leader', 'project:contract:bind'
  UNION ALL SELECT 'project_leader', 'project:contract:unbind'
  UNION ALL SELECT 'project_leader', 'project:contract:transfer'
  UNION ALL SELECT 'project_prod_admin', 'project:process-handover:query'
  UNION ALL SELECT 'project_prod_admin', 'project:process-handover:update'
  UNION ALL SELECT 'project_prod_admin', 'project:contract:query'
  UNION ALL SELECT 'project_prod_admin', 'project:contract:create'
  UNION ALL SELECT 'project_prod_admin', 'project:contract:update'
  UNION ALL SELECT 'project_prod_admin', 'project:contract:void'
  UNION ALL SELECT 'project_prod_admin', 'project:contract:bind'
  UNION ALL SELECT 'project_prod_admin', 'project:contract:unbind'
  UNION ALL SELECT 'project_prod_admin', 'project:contract:transfer'
  UNION ALL SELECT 'project_dispatcher', 'project:process-handover:query'
  UNION ALL SELECT 'project_dispatcher', 'project:process-handover:update'
  UNION ALL SELECT 'project_dispatcher', 'project:contract:query'
  UNION ALL SELECT 'project_dispatcher', 'project:contract:bind'
  UNION ALL SELECT 'project_dispatcher', 'project:contract:unbind'
  UNION ALL SELECT 'project_dispatcher', 'project:contract:transfer'
  UNION ALL SELECT 'project_workshop_manager', 'project:process-handover:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:process-handover:update'
  UNION ALL SELECT 'project_worker', 'project:process-handover:query'
  UNION ALL SELECT 'project_worker', 'project:process-handover:update'
  UNION ALL SELECT 'project_leader', 'project:attachment:query'
  UNION ALL SELECT 'project_leader', 'project:attachment:create'
  UNION ALL SELECT 'project_leader', 'project:attachment:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:attachment:query'
  UNION ALL SELECT 'project_prod_admin', 'project:attachment:create'
  UNION ALL SELECT 'project_prod_admin', 'project:attachment:delete'
  UNION ALL SELECT 'project_dispatcher', 'project:attachment:query'
  UNION ALL SELECT 'project_dispatcher', 'project:attachment:create'
  UNION ALL SELECT 'project_dispatcher', 'project:attachment:delete'
  UNION ALL SELECT 'project_workshop_manager', 'project:attachment:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:attachment:query'
  UNION ALL SELECT 'project_worker', 'project:attachment:query'
  UNION ALL SELECT 'project_purchase', 'project:attachment:query'
  UNION ALL SELECT 'project_finance', 'project:attachment:query'
  UNION ALL SELECT 'project_leader', 'project:print-template:query'
  UNION ALL SELECT 'project_leader', 'project:print-template:create'
  UNION ALL SELECT 'project_leader', 'project:print-template:update'
  UNION ALL SELECT 'project_prod_admin', 'project:print-template:query'
  UNION ALL SELECT 'project_prod_admin', 'project:print-template:create'
  UNION ALL SELECT 'project_prod_admin', 'project:print-template:update'
  UNION ALL SELECT 'project_dispatcher', 'project:print-template:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:print-template:query'
  UNION ALL SELECT 'project_leader', 'project:quality-trace:query'
  UNION ALL SELECT 'project_prod_admin', 'project:quality-trace:query'
  UNION ALL SELECT 'project_dispatcher', 'project:quality-trace:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:quality-trace:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:quality-trace:query'
  UNION ALL SELECT 'project_leader', 'project:operation-log:query'
  UNION ALL SELECT 'project_prod_admin', 'project:operation-log:query'
  UNION ALL SELECT 'project_dispatcher', 'project:operation-log:query'
) x
JOIN `system_role` r ON r.`code` = x.`role_code` AND r.`tenant_id` = 1 AND r.`deleted` = b'0'
JOIN `system_menu` m ON m.`permission` = x.`permission_code` AND m.`deleted` = b'0'
WHERE NOT EXISTS (
  SELECT 1 FROM `system_role_menu` rm
  WHERE rm.`role_id` = r.`id`
    AND rm.`menu_id` = m.`id`
    AND rm.`tenant_id` = 1
);

UPDATE `system_role_menu` rm
JOIN `system_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = 1
JOIN `system_menu` m ON m.`id` = rm.`menu_id`
JOIN (
  SELECT 'project_leader' AS `role_code`, 'project:dashboard:query' AS `permission_code`
  UNION ALL SELECT 'project_leader', 'project:work-report:create'
  UNION ALL SELECT 'project_prod_admin', 'project:work-report:create'
  UNION ALL SELECT 'project_dispatcher', 'project:work-report:create'
  UNION ALL SELECT 'project_workshop_manager', 'project:work-report:create'
  UNION ALL SELECT 'project_workshop_stat', 'project:work-report:create'
  UNION ALL SELECT 'project_leader', 'project:approval:query'
  UNION ALL SELECT 'project_leader', 'project:approval:update'
  UNION ALL SELECT 'project_leader', 'project:base:create'
  UNION ALL SELECT 'project_leader', 'project:base:update'
  UNION ALL SELECT 'project_leader', 'project:base:delete'
  UNION ALL SELECT 'project_leader', 'project:base:query'
  UNION ALL SELECT 'project_leader', 'project:cost-apply:create'
  UNION ALL SELECT 'project_leader', 'project:cost-apply:update'
  UNION ALL SELECT 'project_leader', 'project:cost-apply:delete'
  UNION ALL SELECT 'project_leader', 'project:cost-apply:query'
  UNION ALL SELECT 'project_leader', 'project:material-requisition:create'
  UNION ALL SELECT 'project_leader', 'project:material-requisition:update'
  UNION ALL SELECT 'project_leader', 'project:material-requisition:delete'
  UNION ALL SELECT 'project_leader', 'project:material-requisition:query'
  UNION ALL SELECT 'project_leader', 'project:plan-approval:create'
  UNION ALL SELECT 'project_leader', 'project:plan-approval:update'
  UNION ALL SELECT 'project_leader', 'project:plan-approval:query'
  UNION ALL SELECT 'project_leader', 'project:material:create'
  UNION ALL SELECT 'project_leader', 'project:material:update'
  UNION ALL SELECT 'project_leader', 'project:material:delete'
  UNION ALL SELECT 'project_leader', 'project:material:query'
  UNION ALL SELECT 'project_leader', 'project:work-report:query'
  UNION ALL SELECT 'project_leader', 'project:report:export'
  UNION ALL SELECT 'project_leader', 'project:report:query'
  UNION ALL SELECT 'project_leader', 'project:report-def:query'
  UNION ALL SELECT 'project_leader', 'project:report-def:create'
  UNION ALL SELECT 'project_leader', 'project:report-def:update'
  UNION ALL SELECT 'project_leader', 'project:cost-ledger:query'
  UNION ALL SELECT 'project_leader', 'project:stock-ledger:query'
  UNION ALL SELECT 'project_leader', 'project:receipt-record:query'
  UNION ALL SELECT 'project_leader', 'project:receipt-record:create'
  UNION ALL SELECT 'project_leader', 'project:receipt-record:update'
  UNION ALL SELECT 'project_leader', 'project:receipt-record:delete'
  UNION ALL SELECT 'project_leader', 'project:process-template:query'
  UNION ALL SELECT 'project_leader', 'project:process-template:create'
  UNION ALL SELECT 'project_leader', 'project:process-template:update'
  UNION ALL SELECT 'project_leader', 'project:process-template:delete'
  UNION ALL SELECT 'project_leader', 'project:technical-prepare:query'
  UNION ALL SELECT 'project_leader', 'project:technical-prepare:create'
  UNION ALL SELECT 'project_leader', 'project:technical-prepare:update'
  UNION ALL SELECT 'project_leader', 'project:process-task:query'
  UNION ALL SELECT 'project_leader', 'project:process-task:create'
  UNION ALL SELECT 'project_leader', 'project:process-task:update'
  UNION ALL SELECT 'project_leader', 'project:dispatch-history:query'
  UNION ALL SELECT 'project_leader', 'project:acceptance-record:query'
  UNION ALL SELECT 'project_leader', 'project:acceptance-record:create'
  UNION ALL SELECT 'project_leader', 'project:rework-record:query'
  UNION ALL SELECT 'project_leader', 'project:rework-record:update'
  UNION ALL SELECT 'project_leader', 'project:progress-record:query'
  UNION ALL SELECT 'project_leader', 'project:progress-record:create'
  UNION ALL SELECT 'project_prod_admin', 'project:dashboard:query'
  UNION ALL SELECT 'project_prod_admin', 'project:approval:query'
  UNION ALL SELECT 'project_prod_admin', 'project:approval:update'
  UNION ALL SELECT 'project_prod_admin', 'project:base:create'
  UNION ALL SELECT 'project_prod_admin', 'project:base:update'
  UNION ALL SELECT 'project_prod_admin', 'project:base:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:base:query'
  UNION ALL SELECT 'project_prod_admin', 'project:cost-apply:create'
  UNION ALL SELECT 'project_prod_admin', 'project:cost-apply:update'
  UNION ALL SELECT 'project_prod_admin', 'project:cost-apply:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:cost-apply:query'
  UNION ALL SELECT 'project_prod_admin', 'project:material-requisition:create'
  UNION ALL SELECT 'project_prod_admin', 'project:material-requisition:update'
  UNION ALL SELECT 'project_prod_admin', 'project:material-requisition:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:material-requisition:query'
  UNION ALL SELECT 'project_prod_admin', 'project:plan-approval:create'
  UNION ALL SELECT 'project_prod_admin', 'project:plan-approval:update'
  UNION ALL SELECT 'project_prod_admin', 'project:plan-approval:query'
  UNION ALL SELECT 'project_prod_admin', 'project:material:create'
  UNION ALL SELECT 'project_prod_admin', 'project:material:update'
  UNION ALL SELECT 'project_prod_admin', 'project:material:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:material:query'
  UNION ALL SELECT 'project_prod_admin', 'project:work-report:query'
  UNION ALL SELECT 'project_prod_admin', 'project:report:export'
  UNION ALL SELECT 'project_prod_admin', 'project:report:query'
  UNION ALL SELECT 'project_prod_admin', 'project:report-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:report-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:report-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:cost-ledger:query'
  UNION ALL SELECT 'project_prod_admin', 'project:stock-ledger:query'
  UNION ALL SELECT 'project_prod_admin', 'project:receipt-record:query'
  UNION ALL SELECT 'project_prod_admin', 'project:receipt-record:create'
  UNION ALL SELECT 'project_prod_admin', 'project:receipt-record:update'
  UNION ALL SELECT 'project_prod_admin', 'project:receipt-record:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:process-template:query'
  UNION ALL SELECT 'project_prod_admin', 'project:process-template:create'
  UNION ALL SELECT 'project_prod_admin', 'project:process-template:update'
  UNION ALL SELECT 'project_prod_admin', 'project:process-template:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:technical-prepare:query'
  UNION ALL SELECT 'project_prod_admin', 'project:technical-prepare:create'
  UNION ALL SELECT 'project_prod_admin', 'project:technical-prepare:update'
  UNION ALL SELECT 'project_prod_admin', 'project:process-task:query'
  UNION ALL SELECT 'project_prod_admin', 'project:process-task:create'
  UNION ALL SELECT 'project_prod_admin', 'project:process-task:update'
  UNION ALL SELECT 'project_prod_admin', 'project:dispatch-history:query'
  UNION ALL SELECT 'project_prod_admin', 'project:acceptance-record:query'
  UNION ALL SELECT 'project_prod_admin', 'project:acceptance-record:create'
  UNION ALL SELECT 'project_prod_admin', 'project:rework-record:query'
  UNION ALL SELECT 'project_prod_admin', 'project:rework-record:update'
  UNION ALL SELECT 'project_prod_admin', 'project:progress-record:query'
  UNION ALL SELECT 'project_prod_admin', 'project:progress-record:create'
  UNION ALL SELECT 'project_dispatcher', 'project:dashboard:query'
  UNION ALL SELECT 'project_dispatcher', 'project:approval:query'
  UNION ALL SELECT 'project_dispatcher', 'project:approval:update'
  UNION ALL SELECT 'project_dispatcher', 'project:base:create'
  UNION ALL SELECT 'project_dispatcher', 'project:base:update'
  UNION ALL SELECT 'project_dispatcher', 'project:base:delete'
  UNION ALL SELECT 'project_dispatcher', 'project:base:query'
  UNION ALL SELECT 'project_dispatcher', 'project:cost-apply:create'
  UNION ALL SELECT 'project_dispatcher', 'project:cost-apply:update'
  UNION ALL SELECT 'project_dispatcher', 'project:cost-apply:delete'
  UNION ALL SELECT 'project_dispatcher', 'project:cost-apply:query'
  UNION ALL SELECT 'project_dispatcher', 'project:material-requisition:create'
  UNION ALL SELECT 'project_dispatcher', 'project:material-requisition:update'
  UNION ALL SELECT 'project_dispatcher', 'project:material-requisition:delete'
  UNION ALL SELECT 'project_dispatcher', 'project:material-requisition:query'
  UNION ALL SELECT 'project_dispatcher', 'project:plan-approval:create'
  UNION ALL SELECT 'project_dispatcher', 'project:plan-approval:update'
  UNION ALL SELECT 'project_dispatcher', 'project:plan-approval:query'
  UNION ALL SELECT 'project_dispatcher', 'project:material:create'
  UNION ALL SELECT 'project_dispatcher', 'project:material:update'
  UNION ALL SELECT 'project_dispatcher', 'project:material:delete'
  UNION ALL SELECT 'project_dispatcher', 'project:material:query'
  UNION ALL SELECT 'project_dispatcher', 'project:work-report:query'
  UNION ALL SELECT 'project_dispatcher', 'project:report:export'
  UNION ALL SELECT 'project_dispatcher', 'project:report-def:query'
  UNION ALL SELECT 'project_dispatcher', 'project:report:query'
  UNION ALL SELECT 'project_dispatcher', 'project:cost-ledger:query'
  UNION ALL SELECT 'project_dispatcher', 'project:stock-ledger:query'
  UNION ALL SELECT 'project_dispatcher', 'project:technical-prepare:query'
  UNION ALL SELECT 'project_dispatcher', 'project:technical-prepare:create'
  UNION ALL SELECT 'project_dispatcher', 'project:technical-prepare:update'
  UNION ALL SELECT 'project_dispatcher', 'project:process-task:query'
  UNION ALL SELECT 'project_dispatcher', 'project:process-task:create'
  UNION ALL SELECT 'project_dispatcher', 'project:process-task:update'
  UNION ALL SELECT 'project_dispatcher', 'project:dispatch-history:query'
  UNION ALL SELECT 'project_dispatcher', 'project:acceptance-record:query'
  UNION ALL SELECT 'project_dispatcher', 'project:acceptance-record:create'
  UNION ALL SELECT 'project_dispatcher', 'project:rework-record:query'
  UNION ALL SELECT 'project_dispatcher', 'project:rework-record:update'
  UNION ALL SELECT 'project_dispatcher', 'project:progress-record:query'
  UNION ALL SELECT 'project_dispatcher', 'project:progress-record:create'
  UNION ALL SELECT 'project_workshop_manager', 'project:dashboard:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:approval:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:approval:update'
  UNION ALL SELECT 'project_workshop_manager', 'project:base:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:cost-apply:create'
  UNION ALL SELECT 'project_workshop_manager', 'project:cost-apply:update'
  UNION ALL SELECT 'project_workshop_manager', 'project:cost-apply:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:material-requisition:create'
  UNION ALL SELECT 'project_workshop_manager', 'project:material-requisition:update'
  UNION ALL SELECT 'project_workshop_manager', 'project:material-requisition:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:plan-approval:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:material:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:work-report:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:stock-ledger:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:acceptance-record:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:acceptance-record:create'
  UNION ALL SELECT 'project_workshop_manager', 'project:rework-record:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:rework-record:update'
  UNION ALL SELECT 'project_workshop_stat', 'project:dashboard:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:base:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:cost-apply:create'
  UNION ALL SELECT 'project_workshop_stat', 'project:cost-apply:update'
  UNION ALL SELECT 'project_workshop_stat', 'project:cost-apply:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:material-requisition:create'
  UNION ALL SELECT 'project_workshop_stat', 'project:material-requisition:update'
  UNION ALL SELECT 'project_workshop_stat', 'project:material-requisition:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:plan-approval:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:material:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:work-report:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:stock-ledger:query'
  UNION ALL SELECT 'project_purchase', 'project:approval:query'
  UNION ALL SELECT 'project_purchase', 'project:approval:update'
  UNION ALL SELECT 'project_purchase', 'project:material-requisition:query'
  UNION ALL SELECT 'project_purchase', 'project:material-requisition:update'
  UNION ALL SELECT 'project_purchase', 'project:plan-approval:query'
  UNION ALL SELECT 'project_purchase', 'project:plan-approval:update'
  UNION ALL SELECT 'project_purchase', 'project:material:query'
  UNION ALL SELECT 'project_purchase', 'project:stock-ledger:query'
  UNION ALL SELECT 'project_finance', 'project:approval:query'
  UNION ALL SELECT 'project_finance', 'project:approval:update'
  UNION ALL SELECT 'project_finance', 'project:cost-apply:query'
  UNION ALL SELECT 'project_finance', 'project:cost-apply:update'
  UNION ALL SELECT 'project_finance', 'project:plan-approval:query'
  UNION ALL SELECT 'project_finance', 'project:plan-approval:update'
  UNION ALL SELECT 'project_finance', 'project:cost-ledger:query'
  UNION ALL SELECT 'project_finance', 'project:receipt-record:query'
  UNION ALL SELECT 'project_finance', 'project:receipt-record:create'
  UNION ALL SELECT 'project_finance', 'project:receipt-record:update'
  UNION ALL SELECT 'project_finance', 'project:receipt-record:delete'
  UNION ALL SELECT 'project_leader', 'project:process-handover:query'
  UNION ALL SELECT 'project_leader', 'project:process-handover:update'
  UNION ALL SELECT 'project_leader', 'project:contract:query'
  UNION ALL SELECT 'project_leader', 'project:contract:create'
  UNION ALL SELECT 'project_leader', 'project:contract:update'
  UNION ALL SELECT 'project_leader', 'project:contract:void'
  UNION ALL SELECT 'project_leader', 'project:contract:bind'
  UNION ALL SELECT 'project_leader', 'project:contract:unbind'
  UNION ALL SELECT 'project_leader', 'project:contract:transfer'
  UNION ALL SELECT 'project_prod_admin', 'project:process-handover:query'
  UNION ALL SELECT 'project_prod_admin', 'project:process-handover:update'
  UNION ALL SELECT 'project_prod_admin', 'project:contract:query'
  UNION ALL SELECT 'project_prod_admin', 'project:contract:create'
  UNION ALL SELECT 'project_prod_admin', 'project:contract:update'
  UNION ALL SELECT 'project_prod_admin', 'project:contract:void'
  UNION ALL SELECT 'project_prod_admin', 'project:contract:bind'
  UNION ALL SELECT 'project_prod_admin', 'project:contract:unbind'
  UNION ALL SELECT 'project_prod_admin', 'project:contract:transfer'
  UNION ALL SELECT 'project_dispatcher', 'project:process-handover:query'
  UNION ALL SELECT 'project_dispatcher', 'project:process-handover:update'
  UNION ALL SELECT 'project_dispatcher', 'project:contract:query'
  UNION ALL SELECT 'project_dispatcher', 'project:contract:bind'
  UNION ALL SELECT 'project_dispatcher', 'project:contract:unbind'
  UNION ALL SELECT 'project_dispatcher', 'project:contract:transfer'
  UNION ALL SELECT 'project_workshop_manager', 'project:process-handover:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:process-handover:update'
  UNION ALL SELECT 'project_worker', 'project:process-handover:query'
  UNION ALL SELECT 'project_worker', 'project:process-handover:update'
  UNION ALL SELECT 'project_leader', 'project:attachment:query'
  UNION ALL SELECT 'project_leader', 'project:attachment:create'
  UNION ALL SELECT 'project_leader', 'project:attachment:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:attachment:query'
  UNION ALL SELECT 'project_prod_admin', 'project:attachment:create'
  UNION ALL SELECT 'project_prod_admin', 'project:attachment:delete'
  UNION ALL SELECT 'project_dispatcher', 'project:attachment:query'
  UNION ALL SELECT 'project_dispatcher', 'project:attachment:create'
  UNION ALL SELECT 'project_dispatcher', 'project:attachment:delete'
  UNION ALL SELECT 'project_workshop_manager', 'project:attachment:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:attachment:query'
  UNION ALL SELECT 'project_worker', 'project:attachment:query'
  UNION ALL SELECT 'project_purchase', 'project:attachment:query'
  UNION ALL SELECT 'project_finance', 'project:attachment:query'
  UNION ALL SELECT 'project_leader', 'project:print-template:query'
  UNION ALL SELECT 'project_leader', 'project:print-template:create'
  UNION ALL SELECT 'project_leader', 'project:print-template:update'
  UNION ALL SELECT 'project_prod_admin', 'project:print-template:query'
  UNION ALL SELECT 'project_prod_admin', 'project:print-template:create'
  UNION ALL SELECT 'project_prod_admin', 'project:print-template:update'
  UNION ALL SELECT 'project_dispatcher', 'project:print-template:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:print-template:query'
  UNION ALL SELECT 'project_leader', 'project:quality-trace:query'
  UNION ALL SELECT 'project_prod_admin', 'project:quality-trace:query'
  UNION ALL SELECT 'project_dispatcher', 'project:quality-trace:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:quality-trace:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:quality-trace:query'
  UNION ALL SELECT 'project_leader', 'project:operation-log:query'
  UNION ALL SELECT 'project_prod_admin', 'project:operation-log:query'
  UNION ALL SELECT 'project_dispatcher', 'project:operation-log:query'
) x ON x.`role_code` = r.`code` AND x.`permission_code` = m.`permission`
SET rm.`deleted` = b'0',
    rm.`updater` = 'system',
    rm.`update_time` = CURRENT_TIMESTAMP
WHERE rm.`tenant_id` = 1;

-- Product inbound/outbound is production-owned. Workshop roles can only read.
INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', 1
FROM (
  SELECT 'project_leader' AS `role_code`, 'project:product-inbound:query' AS `permission_code`
  UNION ALL SELECT 'project_leader', 'project:product-inbound:create'
  UNION ALL SELECT 'project_leader', 'project:product-inbound:update'
  UNION ALL SELECT 'project_leader', 'project:product-inbound:delete'
  UNION ALL SELECT 'project_leader', 'project:product-outbound:query'
  UNION ALL SELECT 'project_leader', 'project:product-outbound:create'
  UNION ALL SELECT 'project_leader', 'project:product-outbound:update'
  UNION ALL SELECT 'project_leader', 'project:product-outbound:delete'
  UNION ALL SELECT 'project_leader', 'project:delivery-signoff:query'
  UNION ALL SELECT 'project_leader', 'project:delivery-signoff:create'
  UNION ALL SELECT 'project_prod_admin', 'project:product-inbound:query'
  UNION ALL SELECT 'project_prod_admin', 'project:product-inbound:create'
  UNION ALL SELECT 'project_prod_admin', 'project:product-inbound:update'
  UNION ALL SELECT 'project_prod_admin', 'project:product-inbound:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:product-outbound:query'
  UNION ALL SELECT 'project_prod_admin', 'project:product-outbound:create'
  UNION ALL SELECT 'project_prod_admin', 'project:product-outbound:update'
  UNION ALL SELECT 'project_prod_admin', 'project:product-outbound:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:delivery-signoff:query'
  UNION ALL SELECT 'project_prod_admin', 'project:delivery-signoff:create'
  UNION ALL SELECT 'project_dispatcher', 'project:product-inbound:query'
  UNION ALL SELECT 'project_dispatcher', 'project:product-inbound:create'
  UNION ALL SELECT 'project_dispatcher', 'project:product-inbound:update'
  UNION ALL SELECT 'project_dispatcher', 'project:product-inbound:delete'
  UNION ALL SELECT 'project_dispatcher', 'project:product-outbound:query'
  UNION ALL SELECT 'project_dispatcher', 'project:product-outbound:create'
  UNION ALL SELECT 'project_dispatcher', 'project:product-outbound:update'
  UNION ALL SELECT 'project_dispatcher', 'project:product-outbound:delete'
  UNION ALL SELECT 'project_dispatcher', 'project:delivery-signoff:query'
  UNION ALL SELECT 'project_dispatcher', 'project:delivery-signoff:create'
  UNION ALL SELECT 'project_workshop_manager', 'project:product-inbound:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:product-outbound:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:delivery-signoff:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:product-inbound:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:product-outbound:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:delivery-signoff:query'
) x
JOIN `system_role` r ON r.`code` = x.`role_code` AND r.`tenant_id` = 1 AND r.`deleted` = b'0'
JOIN `system_menu` m ON m.`permission` = x.`permission_code` AND m.`deleted` = b'0'
WHERE NOT EXISTS (
  SELECT 1 FROM `system_role_menu` rm
  WHERE rm.`role_id` = r.`id`
    AND rm.`menu_id` = m.`id`
    AND rm.`tenant_id` = 1
);

UPDATE `system_role_menu` rm
JOIN `system_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = 1
JOIN `system_menu` m ON m.`id` = rm.`menu_id`
JOIN (
  SELECT 'project_leader' AS `role_code`, 'project:product-inbound:query' AS `permission_code`
  UNION ALL SELECT 'project_leader', 'project:product-inbound:create'
  UNION ALL SELECT 'project_leader', 'project:product-inbound:update'
  UNION ALL SELECT 'project_leader', 'project:product-inbound:delete'
  UNION ALL SELECT 'project_leader', 'project:product-outbound:query'
  UNION ALL SELECT 'project_leader', 'project:product-outbound:create'
  UNION ALL SELECT 'project_leader', 'project:product-outbound:update'
  UNION ALL SELECT 'project_leader', 'project:product-outbound:delete'
  UNION ALL SELECT 'project_leader', 'project:delivery-signoff:query'
  UNION ALL SELECT 'project_leader', 'project:delivery-signoff:create'
  UNION ALL SELECT 'project_prod_admin', 'project:product-inbound:query'
  UNION ALL SELECT 'project_prod_admin', 'project:product-inbound:create'
  UNION ALL SELECT 'project_prod_admin', 'project:product-inbound:update'
  UNION ALL SELECT 'project_prod_admin', 'project:product-inbound:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:product-outbound:query'
  UNION ALL SELECT 'project_prod_admin', 'project:product-outbound:create'
  UNION ALL SELECT 'project_prod_admin', 'project:product-outbound:update'
  UNION ALL SELECT 'project_prod_admin', 'project:product-outbound:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:delivery-signoff:query'
  UNION ALL SELECT 'project_prod_admin', 'project:delivery-signoff:create'
  UNION ALL SELECT 'project_dispatcher', 'project:product-inbound:query'
  UNION ALL SELECT 'project_dispatcher', 'project:product-inbound:create'
  UNION ALL SELECT 'project_dispatcher', 'project:product-inbound:update'
  UNION ALL SELECT 'project_dispatcher', 'project:product-inbound:delete'
  UNION ALL SELECT 'project_dispatcher', 'project:product-outbound:query'
  UNION ALL SELECT 'project_dispatcher', 'project:product-outbound:create'
  UNION ALL SELECT 'project_dispatcher', 'project:product-outbound:update'
  UNION ALL SELECT 'project_dispatcher', 'project:product-outbound:delete'
  UNION ALL SELECT 'project_dispatcher', 'project:delivery-signoff:query'
  UNION ALL SELECT 'project_dispatcher', 'project:delivery-signoff:create'
  UNION ALL SELECT 'project_workshop_manager', 'project:product-inbound:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:product-outbound:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:delivery-signoff:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:product-inbound:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:product-outbound:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:delivery-signoff:query'
) x ON x.`role_code` = r.`code` AND x.`permission_code` = m.`permission`
SET rm.`deleted` = b'0',
    rm.`updater` = 'system',
    rm.`update_time` = CURRENT_TIMESTAMP
WHERE rm.`tenant_id` = 1;

-- Dynamic config query is required for all project UI roles to load field-filtered forms/lists.
INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', 1
FROM (
  SELECT 'project_leader' AS `role_code`, 'project:config:query' AS `permission_code`
  UNION ALL SELECT 'project_prod_admin', 'project:config:query'
  UNION ALL SELECT 'project_dispatcher', 'project:config:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:config:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:config:query'
  UNION ALL SELECT 'project_worker', 'project:config:query'
  UNION ALL SELECT 'project_purchase', 'project:config:query'
  UNION ALL SELECT 'project_finance', 'project:config:query'
) x
JOIN `system_role` r ON r.`code` = x.`role_code` AND r.`tenant_id` = 1 AND r.`deleted` = b'0'
JOIN `system_menu` m ON m.`permission` = x.`permission_code` AND m.`deleted` = b'0'
WHERE NOT EXISTS (
  SELECT 1 FROM `system_role_menu` rm
  WHERE rm.`role_id` = r.`id`
    AND rm.`menu_id` = m.`id`
    AND rm.`tenant_id` = 1
);

UPDATE `system_role_menu` rm
JOIN `system_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = 1
JOIN `system_menu` m ON m.`id` = rm.`menu_id`
JOIN (
  SELECT 'project_leader' AS `role_code`, 'project:config:query' AS `permission_code`
  UNION ALL SELECT 'project_prod_admin', 'project:config:query'
  UNION ALL SELECT 'project_dispatcher', 'project:config:query'
  UNION ALL SELECT 'project_workshop_manager', 'project:config:query'
  UNION ALL SELECT 'project_workshop_stat', 'project:config:query'
  UNION ALL SELECT 'project_worker', 'project:config:query'
  UNION ALL SELECT 'project_purchase', 'project:config:query'
  UNION ALL SELECT 'project_finance', 'project:config:query'
) x ON x.`role_code` = r.`code` AND x.`permission_code` = m.`permission`
SET rm.`deleted` = b'0',
    rm.`updater` = 'system',
    rm.`update_time` = CURRENT_TIMESTAMP
WHERE rm.`tenant_id` = 1;

-- Configuration management is limited to project management roles.
INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', 1
FROM (
  SELECT 'project_leader' AS `role_code`, 'project:object-def:query' AS `permission_code`
  UNION ALL SELECT 'project_leader', 'project:object-def:create'
  UNION ALL SELECT 'project_leader', 'project:object-def:update'
  UNION ALL SELECT 'project_leader', 'project:object-def:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:object-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:object-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:object-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:object-def:delete'
  UNION ALL SELECT 'project_leader', 'project:field-def:query'
  UNION ALL SELECT 'project_leader', 'project:field-def:create'
  UNION ALL SELECT 'project_leader', 'project:field-def:update'
  UNION ALL SELECT 'project_leader', 'project:field-def:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:field-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:field-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:field-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:field-def:delete'
  UNION ALL SELECT 'project_leader', 'project:field-permission:query'
  UNION ALL SELECT 'project_leader', 'project:field-permission:create'
  UNION ALL SELECT 'project_leader', 'project:field-permission:update'
  UNION ALL SELECT 'project_leader', 'project:field-permission:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:field-permission:query'
  UNION ALL SELECT 'project_prod_admin', 'project:field-permission:create'
  UNION ALL SELECT 'project_prod_admin', 'project:field-permission:update'
  UNION ALL SELECT 'project_prod_admin', 'project:field-permission:delete'
  UNION ALL SELECT 'project_leader', 'project:form-def:query'
  UNION ALL SELECT 'project_leader', 'project:form-def:create'
  UNION ALL SELECT 'project_leader', 'project:form-def:update'
  UNION ALL SELECT 'project_leader', 'project:form-def:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:form-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:form-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:form-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:form-def:delete'
  UNION ALL SELECT 'project_leader', 'project:form-group-def:query'
  UNION ALL SELECT 'project_leader', 'project:form-group-def:create'
  UNION ALL SELECT 'project_leader', 'project:form-group-def:update'
  UNION ALL SELECT 'project_leader', 'project:form-group-def:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:form-group-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:form-group-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:form-group-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:form-group-def:delete'
  UNION ALL SELECT 'project_leader', 'project:form-field-def:query'
  UNION ALL SELECT 'project_leader', 'project:form-field-def:create'
  UNION ALL SELECT 'project_leader', 'project:form-field-def:update'
  UNION ALL SELECT 'project_leader', 'project:form-field-def:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:form-field-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:form-field-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:form-field-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:form-field-def:delete'
  UNION ALL SELECT 'project_leader', 'project:list-view-def:query'
  UNION ALL SELECT 'project_leader', 'project:list-view-def:create'
  UNION ALL SELECT 'project_leader', 'project:list-view-def:update'
  UNION ALL SELECT 'project_leader', 'project:list-view-def:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:list-view-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:list-view-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:list-view-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:list-view-def:delete'
  UNION ALL SELECT 'project_leader', 'project:list-column-def:query'
  UNION ALL SELECT 'project_leader', 'project:list-column-def:create'
  UNION ALL SELECT 'project_leader', 'project:list-column-def:update'
  UNION ALL SELECT 'project_leader', 'project:list-column-def:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:list-column-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:list-column-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:list-column-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:list-column-def:delete'
) x
JOIN `system_role` r ON r.`code` = x.`role_code` AND r.`tenant_id` = 1 AND r.`deleted` = b'0'
JOIN `system_menu` m ON m.`permission` = x.`permission_code` AND m.`deleted` = b'0'
WHERE NOT EXISTS (
  SELECT 1 FROM `system_role_menu` rm
  WHERE rm.`role_id` = r.`id`
    AND rm.`menu_id` = m.`id`
    AND rm.`tenant_id` = 1
);

UPDATE `system_role_menu` rm
JOIN `system_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = 1
JOIN `system_menu` m ON m.`id` = rm.`menu_id`
JOIN (
  SELECT 'project_leader' AS `role_code`, 'project:object-def:query' AS `permission_code`
  UNION ALL SELECT 'project_leader', 'project:object-def:create'
  UNION ALL SELECT 'project_leader', 'project:object-def:update'
  UNION ALL SELECT 'project_leader', 'project:object-def:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:object-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:object-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:object-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:object-def:delete'
  UNION ALL SELECT 'project_leader', 'project:field-def:query'
  UNION ALL SELECT 'project_leader', 'project:field-def:create'
  UNION ALL SELECT 'project_leader', 'project:field-def:update'
  UNION ALL SELECT 'project_leader', 'project:field-def:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:field-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:field-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:field-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:field-def:delete'
  UNION ALL SELECT 'project_leader', 'project:field-permission:query'
  UNION ALL SELECT 'project_leader', 'project:field-permission:create'
  UNION ALL SELECT 'project_leader', 'project:field-permission:update'
  UNION ALL SELECT 'project_leader', 'project:field-permission:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:field-permission:query'
  UNION ALL SELECT 'project_prod_admin', 'project:field-permission:create'
  UNION ALL SELECT 'project_prod_admin', 'project:field-permission:update'
  UNION ALL SELECT 'project_prod_admin', 'project:field-permission:delete'
  UNION ALL SELECT 'project_leader', 'project:form-def:query'
  UNION ALL SELECT 'project_leader', 'project:form-def:create'
  UNION ALL SELECT 'project_leader', 'project:form-def:update'
  UNION ALL SELECT 'project_leader', 'project:form-def:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:form-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:form-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:form-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:form-def:delete'
  UNION ALL SELECT 'project_leader', 'project:form-group-def:query'
  UNION ALL SELECT 'project_leader', 'project:form-group-def:create'
  UNION ALL SELECT 'project_leader', 'project:form-group-def:update'
  UNION ALL SELECT 'project_leader', 'project:form-group-def:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:form-group-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:form-group-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:form-group-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:form-group-def:delete'
  UNION ALL SELECT 'project_leader', 'project:form-field-def:query'
  UNION ALL SELECT 'project_leader', 'project:form-field-def:create'
  UNION ALL SELECT 'project_leader', 'project:form-field-def:update'
  UNION ALL SELECT 'project_leader', 'project:form-field-def:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:form-field-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:form-field-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:form-field-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:form-field-def:delete'
  UNION ALL SELECT 'project_leader', 'project:list-view-def:query'
  UNION ALL SELECT 'project_leader', 'project:list-view-def:create'
  UNION ALL SELECT 'project_leader', 'project:list-view-def:update'
  UNION ALL SELECT 'project_leader', 'project:list-view-def:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:list-view-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:list-view-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:list-view-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:list-view-def:delete'
  UNION ALL SELECT 'project_leader', 'project:list-column-def:query'
  UNION ALL SELECT 'project_leader', 'project:list-column-def:create'
  UNION ALL SELECT 'project_leader', 'project:list-column-def:update'
  UNION ALL SELECT 'project_leader', 'project:list-column-def:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:list-column-def:query'
  UNION ALL SELECT 'project_prod_admin', 'project:list-column-def:create'
  UNION ALL SELECT 'project_prod_admin', 'project:list-column-def:update'
  UNION ALL SELECT 'project_prod_admin', 'project:list-column-def:delete'
) x ON x.`role_code` = r.`code` AND x.`permission_code` = m.`permission`
SET rm.`deleted` = b'0',
    rm.`updater` = 'system',
    rm.`update_time` = CURRENT_TIMESTAMP
WHERE rm.`tenant_id` = 1;

-- AI analysis permissions are limited to management roles for now.
INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', 1
FROM (
  SELECT 'project_leader' AS `role_code`, 'project:ai:query' AS `permission_code`
  UNION ALL SELECT 'project_leader', 'project:ai:analyze'
  UNION ALL SELECT 'project_leader', 'project:ai:feedback'
  UNION ALL SELECT 'project_leader', 'project:ai-rule:query'
  UNION ALL SELECT 'project_leader', 'project:ai-rule:create'
  UNION ALL SELECT 'project_leader', 'project:ai-rule:update'
  UNION ALL SELECT 'project_leader', 'project:ai-rule:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:ai:query'
  UNION ALL SELECT 'project_prod_admin', 'project:ai:analyze'
  UNION ALL SELECT 'project_prod_admin', 'project:ai:feedback'
  UNION ALL SELECT 'project_prod_admin', 'project:ai-rule:query'
  UNION ALL SELECT 'project_prod_admin', 'project:ai-rule:create'
  UNION ALL SELECT 'project_prod_admin', 'project:ai-rule:update'
  UNION ALL SELECT 'project_prod_admin', 'project:ai-rule:delete'
  UNION ALL SELECT 'project_leader', 'project:ai-credential:query'
  UNION ALL SELECT 'project_leader', 'project:ai-credential:update'
  UNION ALL SELECT 'project_prod_admin', 'project:ai-credential:query'
  UNION ALL SELECT 'project_prod_admin', 'project:ai-credential:update'
) x
JOIN `system_role` r ON r.`code` = x.`role_code` AND r.`tenant_id` = 1 AND r.`deleted` = b'0'
JOIN `system_menu` m ON m.`permission` = x.`permission_code` AND m.`deleted` = b'0'
WHERE NOT EXISTS (
  SELECT 1 FROM `system_role_menu` rm
  WHERE rm.`role_id` = r.`id`
    AND rm.`menu_id` = m.`id`
    AND rm.`tenant_id` = 1
);

UPDATE `system_role_menu` rm
JOIN `system_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = 1
JOIN `system_menu` m ON m.`id` = rm.`menu_id`
JOIN (
  SELECT 'project_leader' AS `role_code`, 'project:ai:query' AS `permission_code`
  UNION ALL SELECT 'project_leader', 'project:ai:analyze'
  UNION ALL SELECT 'project_leader', 'project:ai:feedback'
  UNION ALL SELECT 'project_leader', 'project:ai-rule:query'
  UNION ALL SELECT 'project_leader', 'project:ai-rule:create'
  UNION ALL SELECT 'project_leader', 'project:ai-rule:update'
  UNION ALL SELECT 'project_leader', 'project:ai-rule:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:ai:query'
  UNION ALL SELECT 'project_prod_admin', 'project:ai:analyze'
  UNION ALL SELECT 'project_prod_admin', 'project:ai:feedback'
  UNION ALL SELECT 'project_prod_admin', 'project:ai-rule:query'
  UNION ALL SELECT 'project_prod_admin', 'project:ai-rule:create'
  UNION ALL SELECT 'project_prod_admin', 'project:ai-rule:update'
  UNION ALL SELECT 'project_prod_admin', 'project:ai-rule:delete'
  UNION ALL SELECT 'project_leader', 'project:ai-credential:query'
  UNION ALL SELECT 'project_leader', 'project:ai-credential:update'
  UNION ALL SELECT 'project_prod_admin', 'project:ai-credential:query'
  UNION ALL SELECT 'project_prod_admin', 'project:ai-credential:update'
) x ON x.`role_code` = r.`code` AND x.`permission_code` = m.`permission`
SET rm.`deleted` = b'0',
    rm.`updater` = 'system',
    rm.`update_time` = CURRENT_TIMESTAMP
WHERE rm.`tenant_id` = 1;

-- Business object definitions. Approval applications point to BPM process keys;
-- purchase/finance confirmation belongs inside those BPM process definitions.
INSERT INTO `project_object_def` (`object_code`, `object_name`, `table_name`, `object_type`, `enable_process`, `default_process_key`, `status`, `remark`, `creator`, `updater`, `deleted`, `tenant_id`) VALUES
('project_base', '项目档案', 'project_base', 1, 0, NULL, 0, '项目基础信息与经营汇总', 'system', 'system', b'0', 1),
('project_process_task', '项目工序', 'project_process_task', 1, 0, NULL, 0, '项目工序拆解、分配与进度', 'system', 'system', b'0', 1),
('project_work_report', '报工记录', 'project_work_report', 1, 0, NULL, 0, '移动端工序报工记录', 'system', 'system', b'0', 1),
('project_cost_apply', '费用申请', 'project_cost_apply', 1, 1, 'project_cost_apply', 0, '同一费用申请版本只能提交一次；变更需撤回后重新提交新版本', 'system', 'system', b'0', 1),
('project_material_requisition', '领料申请', 'project_material_requisition', 1, 1, 'project_material_requisition', 0, '同一领料申请版本只能提交一次；变更需撤回后重新提交新版本', 'system', 'system', b'0', 1),
('project_material', '物料档案', 'project_material', 1, 0, NULL, 0, '项目物料与库存基础信息', 'system', 'system', b'0', 1),
('project_receipt_record', '收款记录', 'project_receipt_record', 1, 0, NULL, 0, '项目收款与回款记录', 'system', 'system', b'0', 1),
('project_product_inbound', '成品入库单', 'project_product_inbound', 1, 0, NULL, 0, '成品验收合格后的入库单据，确认后增加库存并写入库存流水', 'system', 'system', b'0', 1),
('project_product_outbound', '成品出库/送货单', 'project_product_outbound', 1, 0, NULL, 0, '成品出库和送货单据，确认后扣减库存并写入库存流水', 'system', 'system', b'0', 1),
('project_report_row', '报表运行行', 'project_report_row', 2, 0, NULL, 0, '项目报表运行时行模型，用于 scene=report 报表定义', 'system', 'system', b'0', 1)
ON DUPLICATE KEY UPDATE
  `object_name` = VALUES(`object_name`),
  `table_name` = VALUES(`table_name`),
  `object_type` = VALUES(`object_type`),
  `enable_process` = VALUES(`enable_process`),
  `default_process_key` = VALUES(`default_process_key`),
  `status` = VALUES(`status`),
  `remark` = VALUES(`remark`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

-- Core field definitions for dynamic forms, list views, exports, and reports.
INSERT INTO `project_field_def` (`object_code`, `field_code`, `field_name`, `field_type`, `core_flag`, `physical_column`, `required`, `unique_flag`, `readonly_flag`, `searchable`, `sortable`, `groupable`, `exportable`, `sort_no`, `status`, `creator`, `updater`, `deleted`, `tenant_id`) VALUES
('project_base', 'project_code', '项目编号', 'string', 1, 'project_code', 1, 1, 0, 1, 1, 0, 1, 10, 0, 'system', 'system', b'0', 1),
('project_base', 'project_name', '项目名称', 'string', 1, 'project_name', 1, 0, 0, 1, 1, 0, 1, 20, 0, 'system', 'system', b'0', 1),
('project_base', 'customer_name', '客户名称', 'string', 1, 'customer_name', 0, 0, 0, 1, 1, 0, 1, 30, 0, 'system', 'system', b'0', 1),
('project_base', 'owner_dept_id', '负责部门', 'long', 1, 'owner_dept_id', 0, 0, 0, 1, 0, 1, 1, 40, 0, 'system', 'system', b'0', 1),
('project_base', 'owner_user_id', '项目负责人', 'long', 1, 'owner_user_id', 0, 0, 0, 1, 0, 1, 1, 50, 0, 'system', 'system', b'0', 1),
('project_base', 'status', '项目状态', 'string', 1, 'status', 1, 0, 0, 1, 1, 1, 1, 60, 0, 'system', 'system', b'0', 1),
('project_base', 'contract_amount', '合同金额', 'decimal', 1, 'contract_amount', 0, 0, 0, 0, 1, 0, 1, 70, 0, 'system', 'system', b'0', 1),
('project_base', 'received_amount', '已收金额', 'decimal', 1, 'received_amount', 0, 0, 1, 0, 1, 0, 1, 80, 0, 'system', 'system', b'0', 1),
('project_base', 'total_cost_amount', '总成本', 'decimal', 1, 'total_cost_amount', 0, 0, 1, 0, 1, 0, 1, 90, 0, 'system', 'system', b'0', 1),
('project_base', 'profit_amount', '利润', 'decimal', 1, 'profit_amount', 0, 0, 1, 0, 1, 0, 1, 100, 0, 'system', 'system', b'0', 1),
('project_base', 'progress_percent', '项目进度', 'decimal', 1, 'progress_percent', 0, 0, 0, 0, 1, 0, 1, 110, 0, 'system', 'system', b'0', 1),
('project_base', 'start_date', '开工日期', 'date', 1, 'start_date', 0, 0, 0, 1, 1, 0, 1, 120, 0, 'system', 'system', b'0', 1),
('project_base', 'plan_finish_date', '计划完工日期', 'date', 1, 'plan_finish_date', 0, 0, 0, 1, 1, 0, 1, 130, 0, 'system', 'system', b'0', 1),
('project_process_task', 'process_code', '工序编号', 'string', 1, 'process_code', 1, 0, 0, 1, 1, 0, 1, 10, 0, 'system', 'system', b'0', 1),
('project_process_task', 'process_name', '工序名称', 'string', 1, 'process_name', 1, 0, 0, 1, 1, 0, 1, 20, 0, 'system', 'system', b'0', 1),
('project_process_task', 'owner_dept_id', '负责部门', 'long', 1, 'owner_dept_id', 0, 0, 0, 1, 0, 1, 1, 30, 0, 'system', 'system', b'0', 1),
('project_process_task', 'owner_user_id', '主负责人', 'long', 1, 'owner_user_id', 0, 0, 0, 1, 0, 1, 1, 40, 0, 'system', 'system', b'0', 1),
('project_process_task', 'status', '工序状态', 'string', 1, 'status', 1, 0, 0, 1, 1, 1, 1, 50, 0, 'system', 'system', b'0', 1),
('project_process_task', 'progress_percent', '工序进度', 'decimal', 1, 'progress_percent', 1, 0, 0, 0, 1, 0, 1, 60, 0, 'system', 'system', b'0', 1),
('project_work_report', 'process_task_id', '工序', 'long', 1, 'process_task_id', 1, 0, 0, 1, 0, 1, 1, 10, 0, 'system', 'system', b'0', 1),
('project_work_report', 'report_date', '报工日期', 'date', 1, 'report_date', 1, 0, 0, 1, 1, 0, 1, 20, 0, 'system', 'system', b'0', 1),
('project_work_report', 'work_hours', '工时', 'decimal', 1, 'work_hours', 1, 0, 0, 0, 1, 0, 1, 30, 0, 'system', 'system', b'0', 1),
('project_work_report', 'progress_percent', '报工后进度', 'decimal', 1, 'progress_percent', 1, 0, 0, 0, 1, 0, 1, 40, 0, 'system', 'system', b'0', 1),
('project_work_report', 'report_content', '工作内容', 'text', 1, 'report_content', 1, 0, 0, 0, 0, 0, 1, 50, 0, 'system', 'system', b'0', 1),
('project_work_report', 'problem_desc', '问题说明', 'text', 0, 'problem_desc', 0, 0, 0, 0, 0, 0, 1, 60, 0, 'system', 'system', b'0', 1),
('project_work_report', 'next_plan', '下一步计划', 'text', 0, 'next_plan', 0, 0, 0, 0, 0, 0, 1, 70, 0, 'system', 'system', b'0', 1),
('project_cost_apply', 'apply_no', '申请单号', 'string', 1, 'apply_no', 1, 1, 1, 1, 1, 0, 1, 10, 0, 'system', 'system', b'0', 1),
('project_cost_apply', 'project_id', '项目', 'long', 1, 'project_id', 1, 0, 0, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_cost_apply', 'cost_type', '费用类型', 'string', 1, 'cost_type', 1, 0, 0, 1, 1, 1, 1, 30, 0, 'system', 'system', b'0', 1),
('project_cost_apply', 'amount', '费用金额', 'decimal', 1, 'amount', 1, 0, 0, 0, 1, 0, 1, 40, 0, 'system', 'system', b'0', 1),
('project_cost_apply', 'occur_date', '发生日期', 'date', 1, 'occur_date', 1, 0, 0, 1, 1, 0, 1, 50, 0, 'system', 'system', b'0', 1),
('project_cost_apply', 'description', '费用说明', 'text', 1, 'description', 0, 0, 0, 0, 0, 0, 1, 60, 0, 'system', 'system', b'0', 1),
('project_cost_apply', 'approval_status', '审批状态', 'string', 1, 'approval_status', 1, 0, 1, 1, 1, 1, 1, 70, 0, 'system', 'system', b'0', 1),
('project_material_requisition', 'requisition_no', '领料单号', 'string', 1, 'requisition_no', 1, 1, 1, 1, 1, 0, 1, 10, 0, 'system', 'system', b'0', 1),
('project_material_requisition', 'project_id', '项目', 'long', 1, 'project_id', 1, 0, 0, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_material_requisition', 'reason', '领料原因', 'text', 1, 'reason', 0, 0, 0, 0, 0, 0, 1, 30, 0, 'system', 'system', b'0', 1),
('project_material_requisition', 'approval_status', '审批状态', 'string', 1, 'approval_status', 1, 0, 1, 1, 1, 1, 1, 40, 0, 'system', 'system', b'0', 1),
('project_material', 'material_code', '物料编号', 'string', 1, 'material_code', 1, 1, 0, 1, 1, 0, 1, 10, 0, 'system', 'system', b'0', 1),
('project_material', 'material_name', '物料名称', 'string', 1, 'material_name', 1, 0, 0, 1, 1, 0, 1, 20, 0, 'system', 'system', b'0', 1),
('project_material', 'spec_model', '规格型号', 'string', 1, 'spec_model', 0, 0, 0, 1, 1, 0, 1, 30, 0, 'system', 'system', b'0', 1),
('project_material', 'unit', '单位', 'string', 1, 'unit', 1, 0, 0, 1, 0, 0, 1, 40, 0, 'system', 'system', b'0', 1),
('project_material', 'current_stock', '当前库存', 'decimal', 1, 'current_stock', 0, 0, 1, 0, 1, 0, 1, 50, 0, 'system', 'system', b'0', 1),
('project_material', 'available_stock', '可用库存', 'decimal', 1, 'available_stock', 0, 0, 1, 0, 1, 0, 1, 60, 0, 'system', 'system', b'0', 1),
('project_material', 'reference_price', '参考单价', 'decimal', 1, 'reference_price', 0, 0, 0, 0, 1, 0, 1, 70, 0, 'system', 'system', b'0', 1),
('project_receipt_record', 'receipt_no', '收款单号', 'string', 1, 'receipt_no', 1, 1, 1, 1, 1, 0, 1, 10, 0, 'system', 'system', b'0', 1),
('project_receipt_record', 'project_id', '项目', 'long', 1, 'project_id', 1, 0, 0, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_receipt_record', 'receipt_amount', '收款金额', 'decimal', 1, 'receipt_amount', 1, 0, 0, 0, 1, 0, 1, 30, 0, 'system', 'system', b'0', 1),
('project_receipt_record', 'receipt_date', '收款日期', 'date', 1, 'receipt_date', 1, 0, 0, 1, 1, 0, 1, 40, 0, 'system', 'system', b'0', 1),
('project_receipt_record', 'payer_name', '付款方', 'string', 1, 'payer_name', 0, 0, 0, 1, 1, 0, 1, 50, 0, 'system', 'system', b'0', 1),
('project_receipt_record', 'approval_status', '审批状态', 'string', 1, 'approval_status', 1, 0, 1, 1, 1, 1, 1, 60, 0, 'system', 'system', b'0', 1),
('project_product_inbound', 'inbound_no', '入库单号', 'string', 1, 'inbound_no', 1, 1, 1, 1, 1, 0, 1, 10, 0, 'system', 'system', b'0', 1),
('project_product_inbound', 'project_id', '项目', 'long', 1, 'project_id', 1, 0, 0, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_product_inbound', 'delivery_unit', '交货单位', 'string', 1, 'delivery_unit', 0, 0, 0, 1, 1, 0, 1, 30, 0, 'system', 'system', b'0', 1),
('project_product_inbound', 'inbound_date', '入库日期', 'date', 1, 'inbound_date', 1, 0, 0, 1, 1, 0, 1, 40, 0, 'system', 'system', b'0', 1),
('project_product_inbound', 'warehouse_code', '仓库编码', 'string', 1, 'warehouse_code', 1, 0, 0, 1, 1, 1, 1, 50, 0, 'system', 'system', b'0', 1),
('project_product_inbound', 'total_qty', '入库总数量', 'decimal', 1, 'total_qty', 1, 0, 1, 0, 1, 0, 1, 60, 0, 'system', 'system', b'0', 1),
('project_product_inbound', 'status', '状态', 'string', 1, 'status', 1, 0, 1, 1, 1, 1, 1, 70, 0, 'system', 'system', b'0', 1),
('project_product_outbound', 'outbound_no', '出库单号', 'string', 1, 'outbound_no', 1, 1, 1, 1, 1, 0, 1, 10, 0, 'system', 'system', b'0', 1),
('project_product_outbound', 'project_id', '项目', 'long', 1, 'project_id', 1, 0, 0, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_product_outbound', 'customer_name', '客户', 'string', 1, 'customer_name', 0, 0, 0, 1, 1, 0, 1, 30, 0, 'system', 'system', b'0', 1),
('project_product_outbound', 'outbound_date', '出库日期', 'date', 1, 'outbound_date', 1, 0, 0, 1, 1, 0, 1, 40, 0, 'system', 'system', b'0', 1),
('project_product_outbound', 'vehicle_no', '车牌号', 'string', 1, 'vehicle_no', 0, 0, 0, 1, 1, 0, 1, 50, 0, 'system', 'system', b'0', 1),
('project_product_outbound', 'warehouse_code', '仓库编码', 'string', 1, 'warehouse_code', 1, 0, 0, 1, 1, 1, 1, 60, 0, 'system', 'system', b'0', 1),
('project_product_outbound', 'total_qty', '出库总数量', 'decimal', 1, 'total_qty', 1, 0, 1, 0, 1, 0, 1, 70, 0, 'system', 'system', b'0', 1),
('project_product_outbound', 'signoff_status', '签收状态', 'string', 1, 'signoff_status', 1, 0, 1, 1, 1, 1, 1, 80, 0, 'system', 'system', b'0', 1),
('project_product_outbound', 'status', '状态', 'string', 1, 'status', 1, 0, 1, 1, 1, 1, 1, 90, 0, 'system', 'system', b'0', 1),
('project_report_row', 'report_name', '报表名称', 'string', 1, 'report_name', 1, 0, 1, 1, 1, 1, 1, 10, 0, 'system', 'system', b'0', 1),
('project_report_row', 'dimension', '维度', 'string', 1, 'dimension', 0, 0, 1, 1, 1, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_report_row', 'project_code', '项目编号', 'string', 1, 'project_code', 0, 0, 1, 1, 1, 1, 1, 30, 0, 'system', 'system', b'0', 1),
('project_report_row', 'project_name', '项目名称', 'string', 1, 'project_name', 0, 0, 1, 1, 1, 1, 1, 40, 0, 'system', 'system', b'0', 1),
('project_report_row', 'biz_date', '业务日期', 'date', 1, 'biz_date', 0, 0, 1, 1, 1, 1, 1, 50, 0, 'system', 'system', b'0', 1),
('project_report_row', 'item_name', '项目', 'string', 1, 'item_name', 0, 0, 1, 1, 1, 1, 1, 60, 0, 'system', 'system', b'0', 1),
('project_report_row', 'metric_name', '指标', 'string', 1, 'metric_name', 1, 0, 1, 1, 1, 1, 1, 70, 0, 'system', 'system', b'0', 1),
('project_report_row', 'metric_value', '数值', 'decimal', 1, 'metric_value', 1, 0, 1, 0, 1, 0, 1, 80, 0, 'system', 'system', b'0', 1),
('project_report_row', 'metric_unit', '单位', 'string', 1, 'metric_unit', 0, 0, 1, 0, 1, 0, 1, 90, 0, 'system', 'system', b'0', 1),
('project_report_row', 'remark', '备注', 'text', 1, 'remark', 0, 0, 1, 0, 0, 0, 1, 100, 0, 'system', 'system', b'0', 1)
ON DUPLICATE KEY UPDATE
  `field_name` = VALUES(`field_name`),
  `field_type` = VALUES(`field_type`),
  `core_flag` = VALUES(`core_flag`),
  `physical_column` = VALUES(`physical_column`),
  `required` = VALUES(`required`),
  `unique_flag` = VALUES(`unique_flag`),
  `readonly_flag` = VALUES(`readonly_flag`),
  `searchable` = VALUES(`searchable`),
  `sortable` = VALUES(`sortable`),
  `groupable` = VALUES(`groupable`),
  `exportable` = VALUES(`exportable`),
  `sort_no` = VALUES(`sort_no`),
  `status` = VALUES(`status`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

INSERT INTO `project_form_def` (`object_code`, `form_code`, `form_name`, `scene`, `version`, `active_flag`, `layout_config`, `creator`, `updater`, `deleted`, `tenant_id`) VALUES
('project_base', 'project_base_create', '项目档案创建表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1),
('project_cost_apply', 'project_cost_apply_mobile', '移动端费用申请表单', 'mobile', 1, 1, JSON_OBJECT('columns', 1, 'labelWidth', 96), 'system', 'system', b'0', 1),
('project_material_requisition', 'project_material_requisition_mobile', '移动端领料申请表单', 'mobile', 1, 1, JSON_OBJECT('columns', 1, 'labelWidth', 96), 'system', 'system', b'0', 1),
('project_work_report', 'project_work_report_mobile', '移动端报工表单', 'mobile', 1, 1, JSON_OBJECT('columns', 1, 'labelWidth', 96), 'system', 'system', b'0', 1),
('project_material', 'project_material_create', '物料档案创建表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1),
('project_receipt_record', 'project_receipt_record_create', '收款记录创建表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1),
('project_product_inbound', 'project_product_inbound_create', '成品入库创建表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1),
('project_product_outbound', 'project_product_outbound_create', '成品出库/送货创建表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1)
ON DUPLICATE KEY UPDATE
  `object_code` = VALUES(`object_code`),
  `form_name` = VALUES(`form_name`),
  `scene` = VALUES(`scene`),
  `version` = VALUES(`version`),
  `active_flag` = VALUES(`active_flag`),
  `layout_config` = VALUES(`layout_config`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

INSERT INTO `project_form_group_def` (`form_id`, `group_code`, `group_name`, `icon`, `collapsible`, `default_expand`, `sort_no`, `tenant_id`)
SELECT f.`id`, x.`group_code`, x.`group_name`, x.`icon`, 1, 1, x.`sort_no`, 1
FROM `project_form_def` f
JOIN (
  SELECT 'project_base_create' AS `form_code`, 'base' AS `group_code`, '基础信息' AS `group_name`, 'ep:document' AS `icon`, 10 AS `sort_no`
  UNION ALL SELECT 'project_cost_apply_mobile', 'apply', '费用信息', 'ep:money', 10
  UNION ALL SELECT 'project_material_requisition_mobile', 'apply', '领料信息', 'ep:goods', 10
  UNION ALL SELECT 'project_work_report_mobile', 'report', '报工信息', 'ep:edit-pen', 10
  UNION ALL SELECT 'project_material_create', 'base', '物料信息', 'ep:box', 10
  UNION ALL SELECT 'project_receipt_record_create', 'base', '收款信息', 'ep:wallet', 10
  UNION ALL SELECT 'project_product_inbound_create', 'base', '入库信息', 'ep:download', 10
  UNION ALL SELECT 'project_product_outbound_create', 'base', '出库/送货信息', 'ep:upload', 10
) x ON x.`form_code` = f.`form_code`
WHERE f.`tenant_id` = 1
  AND NOT EXISTS (
    SELECT 1 FROM `project_form_group_def` g
    WHERE g.`form_id` = f.`id`
      AND g.`group_code` = x.`group_code`
      AND g.`tenant_id` = 1
  );

INSERT INTO `project_form_field_def` (`form_id`, `group_id`, `field_code`, `component_type`, `label`, `placeholder`, `span`, `required`, `readonly`, `hidden`, `visible_rule`, `linkage_rule`, `component_props`, `sort_no`, `tenant_id`)
SELECT f.`id`, g.`id`, x.`field_code`, x.`component_type`, x.`label`, x.`placeholder`, x.`span`, x.`required`, x.`readonly`, 0, NULL, NULL, JSON_OBJECT(), x.`sort_no`, 1
FROM `project_form_def` f
JOIN `project_form_group_def` g ON g.`form_id` = f.`id` AND g.`tenant_id` = 1
JOIN (
  SELECT 'project_base_create' AS `form_code`, 'base' AS `group_code`, 'project_code' AS `field_code`, 'input' AS `component_type`, '项目编号' AS `label`, '请输入项目编号' AS `placeholder`, 12 AS `span`, 0 AS `required`, 0 AS `readonly`, 10 AS `sort_no`
  UNION ALL SELECT 'project_base_create', 'base', 'project_name', 'input', '项目名称', '请输入项目名称', 12, 1, 0, 20
  UNION ALL SELECT 'project_base_create', 'base', 'customer_name', 'input', '客户名称', '请输入客户名称', 12, 0, 0, 30
  UNION ALL SELECT 'project_base_create', 'base', 'owner_dept_id', 'dept-select', '负责部门', '请选择负责部门', 12, 0, 0, 40
  UNION ALL SELECT 'project_base_create', 'base', 'owner_user_id', 'user-select', '项目负责人', '请选择项目负责人', 12, 0, 0, 50
  UNION ALL SELECT 'project_base_create', 'base', 'contract_amount', 'money-input', '合同金额', '请输入合同金额', 12, 0, 0, 60
  UNION ALL SELECT 'project_base_create', 'base', 'start_date', 'date-picker', '开工日期', '请选择开工日期', 12, 0, 0, 70
  UNION ALL SELECT 'project_base_create', 'base', 'plan_finish_date', 'date-picker', '计划完工', '请选择计划完工日期', 12, 0, 0, 80
  UNION ALL SELECT 'project_cost_apply_mobile', 'apply', 'project_id', 'project-select', '项目', '请选择项目', 24, 1, 0, 10
  UNION ALL SELECT 'project_cost_apply_mobile', 'apply', 'cost_type', 'select', '费用类型', '请选择费用类型', 24, 1, 0, 20
  UNION ALL SELECT 'project_cost_apply_mobile', 'apply', 'amount', 'money-input', '费用金额', '请输入费用金额', 24, 1, 0, 30
  UNION ALL SELECT 'project_cost_apply_mobile', 'apply', 'occur_date', 'date-picker', '发生日期', '请选择发生日期', 24, 1, 0, 40
  UNION ALL SELECT 'project_cost_apply_mobile', 'apply', 'description', 'textarea', '费用说明', '请输入费用说明', 24, 0, 0, 50
  UNION ALL SELECT 'project_material_requisition_mobile', 'apply', 'project_id', 'project-select', '项目', '请选择项目', 24, 1, 0, 10
  UNION ALL SELECT 'project_material_requisition_mobile', 'apply', 'reason', 'textarea', '领料原因', '请输入领料原因', 24, 0, 0, 20
  UNION ALL SELECT 'project_work_report_mobile', 'report', 'process_task_id', 'process-task-select', '工序', '请选择工序', 24, 1, 0, 10
  UNION ALL SELECT 'project_work_report_mobile', 'report', 'report_date', 'date-picker', '报工日期', '请选择报工日期', 24, 1, 0, 20
  UNION ALL SELECT 'project_work_report_mobile', 'report', 'work_hours', 'number-input', '工时', '请输入工时', 24, 1, 0, 30
  UNION ALL SELECT 'project_work_report_mobile', 'report', 'progress_percent', 'percent-input', '报工后进度', '请输入进度百分比', 24, 1, 0, 40
  UNION ALL SELECT 'project_work_report_mobile', 'report', 'report_content', 'textarea', '工作内容', '请输入工作内容', 24, 1, 0, 50
  UNION ALL SELECT 'project_material_create', 'base', 'material_code', 'input', '物料编号', '请输入物料编号', 12, 1, 0, 10
  UNION ALL SELECT 'project_material_create', 'base', 'material_name', 'input', '物料名称', '请输入物料名称', 12, 1, 0, 20
  UNION ALL SELECT 'project_material_create', 'base', 'spec_model', 'input', '规格型号', '请输入规格型号', 12, 0, 0, 30
  UNION ALL SELECT 'project_material_create', 'base', 'unit', 'input', '单位', '请输入单位', 12, 1, 0, 40
  UNION ALL SELECT 'project_material_create', 'base', 'reference_price', 'money-input', '参考单价', '请输入参考单价', 12, 0, 0, 50
  UNION ALL SELECT 'project_receipt_record_create', 'base', 'project_id', 'project-select', '项目', '请选择项目', 12, 1, 0, 10
  UNION ALL SELECT 'project_receipt_record_create', 'base', 'receipt_amount', 'money-input', '收款金额', '请输入收款金额', 12, 1, 0, 20
  UNION ALL SELECT 'project_receipt_record_create', 'base', 'receipt_date', 'date-picker', '收款日期', '请选择收款日期', 12, 1, 0, 30
  UNION ALL SELECT 'project_receipt_record_create', 'base', 'payer_name', 'input', '付款方', '请输入付款方', 12, 0, 0, 40
  UNION ALL SELECT 'project_product_inbound_create', 'base', 'inbound_no', 'input', '入库单号', '请输入入库单号', 12, 1, 0, 10
  UNION ALL SELECT 'project_product_inbound_create', 'base', 'project_id', 'project-select', '项目', '请选择项目', 12, 1, 0, 20
  UNION ALL SELECT 'project_product_inbound_create', 'base', 'delivery_unit', 'input', '交货单位', '请输入交货单位', 12, 0, 0, 30
  UNION ALL SELECT 'project_product_inbound_create', 'base', 'inbound_date', 'date-picker', '入库日期', '请选择入库日期', 12, 1, 0, 40
  UNION ALL SELECT 'project_product_inbound_create', 'base', 'warehouse_code', 'input', '仓库编码', '请输入仓库编码', 12, 1, 0, 50
  UNION ALL SELECT 'project_product_inbound_create', 'base', 'total_qty', 'number-input', '入库总数量', '请输入入库总数量', 12, 1, 1, 60
  UNION ALL SELECT 'project_product_inbound_create', 'base', 'status', 'select', '状态', '状态', 12, 1, 1, 70
  UNION ALL SELECT 'project_product_outbound_create', 'base', 'outbound_no', 'input', '出库单号', '请输入出库单号', 12, 1, 0, 10
  UNION ALL SELECT 'project_product_outbound_create', 'base', 'project_id', 'project-select', '项目', '请选择项目', 12, 1, 0, 20
  UNION ALL SELECT 'project_product_outbound_create', 'base', 'customer_name', 'input', '客户', '请输入客户', 12, 0, 0, 30
  UNION ALL SELECT 'project_product_outbound_create', 'base', 'outbound_date', 'date-picker', '出库日期', '请选择出库日期', 12, 1, 0, 40
  UNION ALL SELECT 'project_product_outbound_create', 'base', 'vehicle_no', 'input', '车牌号', '请输入车牌号', 12, 0, 0, 50
  UNION ALL SELECT 'project_product_outbound_create', 'base', 'warehouse_code', 'input', '仓库编码', '请输入仓库编码', 12, 1, 0, 60
  UNION ALL SELECT 'project_product_outbound_create', 'base', 'total_qty', 'number-input', '出库总数量', '请输入出库总数量', 12, 1, 1, 70
  UNION ALL SELECT 'project_product_outbound_create', 'base', 'signoff_status', 'select', '签收状态', '签收状态', 12, 1, 1, 80
  UNION ALL SELECT 'project_product_outbound_create', 'base', 'status', 'select', '状态', '状态', 12, 1, 1, 90
) x ON x.`form_code` = f.`form_code` AND x.`group_code` = g.`group_code`
WHERE f.`tenant_id` = 1
  AND NOT EXISTS (
    SELECT 1 FROM `project_form_field_def` ff
    WHERE ff.`form_id` = f.`id`
      AND ff.`field_code` = x.`field_code`
      AND ff.`tenant_id` = 1
  );

INSERT INTO `project_list_view_def` (`object_code`, `view_code`, `view_name`, `scene`, `owner_type`, `owner_id`, `default_flag`, `filter_config`, `sort_config`, `page_size`, `creator`, `updater`, `deleted`, `tenant_id`) VALUES
('project_base', 'project_base_list', '项目档案默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'create_time', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_cost_apply', 'project_cost_apply_list', '费用申请默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'create_time', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_material_requisition', 'project_material_requisition_list', '领料申请默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'create_time', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_work_report', 'project_work_report_list', '报工记录默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'report_date', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_material', 'project_material_list', '物料档案默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'material_code', 'order', 'asc'), 20, 'system', 'system', b'0', 1),
('project_receipt_record', 'project_receipt_record_list', '收款记录默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'receipt_date', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_product_inbound', 'project_product_inbound_list', '成品入库默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'inbound_date', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_product_outbound', 'project_product_outbound_list', '成品出库/送货默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'outbound_date', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_report_row', 'project-progress', '项目进度报表', 'report', 0, NULL, 0, JSON_OBJECT(), JSON_OBJECT('field', 'metric_value', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_report_row', 'project-status', '项目状态报表', 'report', 0, NULL, 0, JSON_OBJECT(), JSON_OBJECT('field', 'metric_value', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_report_row', 'project-rank', '项目排行报表', 'report', 0, NULL, 0, JSON_OBJECT(), JSON_OBJECT('field', 'metric_value', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_report_row', 'profit-rank', '利润排行报表', 'report', 0, NULL, 0, JSON_OBJECT(), JSON_OBJECT('field', 'metric_value', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_report_row', 'work-hours', '工时报表', 'report', 0, NULL, 0, JSON_OBJECT(), JSON_OBJECT('field', 'metric_value', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_report_row', 'material', '领料统计报表', 'report', 0, NULL, 0, JSON_OBJECT(), JSON_OBJECT('field', 'metric_value', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_report_row', 'expense', '费用统计报表', 'report', 0, NULL, 0, JSON_OBJECT(), JSON_OBJECT('field', 'metric_value', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_report_row', 'cost-structure', '成本结构报表', 'report', 0, NULL, 0, JSON_OBJECT(), JSON_OBJECT('field', 'metric_value', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_report_row', 'receipt-trend', '回款趋势报表', 'report', 0, NULL, 0, JSON_OBJECT(), JSON_OBJECT('field', 'biz_date', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_report_row', 'overdue-projects', '逾期项目报表', 'report', 0, NULL, 0, JSON_OBJECT(), JSON_OBJECT('field', 'metric_value', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_report_row', 'warning-list', '库存预警报表', 'report', 0, NULL, 0, JSON_OBJECT(), JSON_OBJECT('field', 'metric_value', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_report_row', 'rework-stats', '返工统计报表', 'report', 0, NULL, 0, JSON_OBJECT(), JSON_OBJECT('field', 'metric_value', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_report_row', 'capacity-stats', '产能统计报表', 'report', 0, NULL, 0, JSON_OBJECT(), JSON_OBJECT('field', 'metric_value', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_report_row', 'customer-trend', '客户趋势报表', 'report', 0, NULL, 0, JSON_OBJECT(), JSON_OBJECT('field', 'biz_date', 'order', 'asc'), 20, 'system', 'system', b'0', 1),
('project_report_row', 'monthly-cutoff', '月度25日快照', 'report', 0, NULL, 0, JSON_OBJECT(), JSON_OBJECT('field', 'biz_date', 'order', 'desc'), 20, 'system', 'system', b'0', 1)
ON DUPLICATE KEY UPDATE
  `object_code` = VALUES(`object_code`),
  `view_name` = VALUES(`view_name`),
  `scene` = VALUES(`scene`),
  `owner_type` = VALUES(`owner_type`),
  `owner_id` = VALUES(`owner_id`),
  `default_flag` = VALUES(`default_flag`),
  `filter_config` = VALUES(`filter_config`),
  `sort_config` = VALUES(`sort_config`),
  `page_size` = VALUES(`page_size`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

INSERT INTO `project_list_column_def` (`view_id`, `field_code`, `title`, `width`, `fixed`, `align`, `visible`, `sortable`, `summary`, `format_config`, `sort_no`, `tenant_id`)
SELECT v.`id`, x.`field_code`, x.`title`, x.`width`, x.`fixed`, x.`align`, 1, x.`sortable`, x.`summary`, JSON_OBJECT(), x.`sort_no`, 1
FROM `project_list_view_def` v
JOIN (
  SELECT 'project_base_list' AS `view_code`, 'project_code' AS `field_code`, '项目编号' AS `title`, 140 AS `width`, 'left' AS `fixed`, 'left' AS `align`, 1 AS `sortable`, 0 AS `summary`, 10 AS `sort_no`
  UNION ALL SELECT 'project_base_list', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'project_base_list', 'customer_name', '客户名称', 180, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'project_base_list', 'status', '状态', 100, NULL, 'center', 1, 0, 40
  UNION ALL SELECT 'project_base_list', 'contract_amount', '合同金额', 130, NULL, 'right', 1, 1, 50
  UNION ALL SELECT 'project_base_list', 'progress_percent', '进度', 110, NULL, 'right', 1, 0, 60
  UNION ALL SELECT 'project_cost_apply_list', 'apply_no', '申请单号', 150, 'left', 'left', 1, 0, 10
  UNION ALL SELECT 'project_cost_apply_list', 'project_id', '项目', 180, NULL, 'left', 0, 0, 20
  UNION ALL SELECT 'project_cost_apply_list', 'cost_type', '费用类型', 120, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'project_cost_apply_list', 'amount', '费用金额', 130, NULL, 'right', 1, 1, 40
  UNION ALL SELECT 'project_cost_apply_list', 'occur_date', '发生日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'project_cost_apply_list', 'approval_status', '审批状态', 120, NULL, 'center', 1, 0, 60
  UNION ALL SELECT 'project_material_requisition_list', 'requisition_no', '领料单号', 150, 'left', 'left', 1, 0, 10
  UNION ALL SELECT 'project_material_requisition_list', 'project_id', '项目', 180, NULL, 'left', 0, 0, 20
  UNION ALL SELECT 'project_material_requisition_list', 'reason', '领料原因', 260, NULL, 'left', 0, 0, 30
  UNION ALL SELECT 'project_material_requisition_list', 'approval_status', '审批状态', 120, NULL, 'center', 1, 0, 40
  UNION ALL SELECT 'project_work_report_list', 'process_task_id', '工序', 180, NULL, 'left', 0, 0, 10
  UNION ALL SELECT 'project_work_report_list', 'report_date', '报工日期', 120, NULL, 'center', 1, 0, 20
  UNION ALL SELECT 'project_work_report_list', 'work_hours', '工时', 100, NULL, 'right', 1, 1, 30
  UNION ALL SELECT 'project_work_report_list', 'progress_percent', '报工后进度', 120, NULL, 'right', 1, 0, 40
  UNION ALL SELECT 'project_work_report_list', 'report_content', '工作内容', 260, NULL, 'left', 0, 0, 50
  UNION ALL SELECT 'project_material_list', 'material_code', '物料编号', 140, 'left', 'left', 1, 0, 10
  UNION ALL SELECT 'project_material_list', 'material_name', '物料名称', 200, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'project_material_list', 'spec_model', '规格型号', 160, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'project_material_list', 'unit', '单位', 90, NULL, 'center', 0, 0, 40
  UNION ALL SELECT 'project_material_list', 'available_stock', '可用库存', 120, NULL, 'right', 1, 1, 50
  UNION ALL SELECT 'project_receipt_record_list', 'receipt_no', '收款单号', 150, 'left', 'left', 1, 0, 10
  UNION ALL SELECT 'project_receipt_record_list', 'project_id', '项目', 180, NULL, 'left', 0, 0, 20
  UNION ALL SELECT 'project_receipt_record_list', 'receipt_amount', '收款金额', 130, NULL, 'right', 1, 1, 30
  UNION ALL SELECT 'project_receipt_record_list', 'receipt_date', '收款日期', 120, NULL, 'center', 1, 0, 40
  UNION ALL SELECT 'project_receipt_record_list', 'payer_name', '付款方', 180, NULL, 'left', 1, 0, 50
  UNION ALL SELECT 'project_product_inbound_list', 'inbound_no', '入库单号', 150, 'left', 'left', 1, 0, 10
  UNION ALL SELECT 'project_product_inbound_list', 'project_id', '项目', 180, NULL, 'left', 0, 0, 20
  UNION ALL SELECT 'project_product_inbound_list', 'delivery_unit', '交货单位', 180, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'project_product_inbound_list', 'inbound_date', '入库日期', 120, NULL, 'center', 1, 0, 40
  UNION ALL SELECT 'project_product_inbound_list', 'warehouse_code', '仓库编码', 120, NULL, 'left', 1, 0, 50
  UNION ALL SELECT 'project_product_inbound_list', 'total_qty', '入库总数量', 120, NULL, 'right', 1, 1, 60
  UNION ALL SELECT 'project_product_inbound_list', 'status', '状态', 100, NULL, 'center', 1, 0, 70
  UNION ALL SELECT 'project_product_outbound_list', 'outbound_no', '出库单号', 150, 'left', 'left', 1, 0, 10
  UNION ALL SELECT 'project_product_outbound_list', 'project_id', '项目', 180, NULL, 'left', 0, 0, 20
  UNION ALL SELECT 'project_product_outbound_list', 'customer_name', '客户', 180, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'project_product_outbound_list', 'outbound_date', '出库日期', 120, NULL, 'center', 1, 0, 40
  UNION ALL SELECT 'project_product_outbound_list', 'vehicle_no', '车牌号', 130, NULL, 'left', 1, 0, 50
  UNION ALL SELECT 'project_product_outbound_list', 'warehouse_code', '仓库编码', 120, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'project_product_outbound_list', 'total_qty', '出库总数量', 120, NULL, 'right', 1, 1, 70
  UNION ALL SELECT 'project_product_outbound_list', 'signoff_status', '签收状态', 120, NULL, 'center', 1, 0, 80
  UNION ALL SELECT 'project_product_outbound_list', 'status', '状态', 100, NULL, 'center', 1, 0, 90
  UNION ALL SELECT 'project-progress', 'report_name', '报表名称', 160, NULL, 'left', 1, 0, 10
  UNION ALL SELECT 'project-progress', 'dimension', '维度', 120, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'project-progress', 'project_code', '项目编号', 140, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'project-progress', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 40
  UNION ALL SELECT 'project-progress', 'biz_date', '业务日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'project-progress', 'item_name', '项目', 180, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'project-progress', 'metric_name', '指标', 140, NULL, 'left', 1, 0, 70
  UNION ALL SELECT 'project-progress', 'metric_value', '数值', 130, NULL, 'right', 1, 1, 80
  UNION ALL SELECT 'project-progress', 'metric_unit', '单位', 90, NULL, 'center', 0, 0, 90
  UNION ALL SELECT 'project-progress', 'remark', '备注', 260, NULL, 'left', 0, 0, 100
  UNION ALL SELECT 'project-status', 'report_name', '报表名称', 160, NULL, 'left', 1, 0, 10
  UNION ALL SELECT 'project-status', 'dimension', '维度', 120, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'project-status', 'project_code', '项目编号', 140, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'project-status', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 40
  UNION ALL SELECT 'project-status', 'biz_date', '业务日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'project-status', 'item_name', '项目', 180, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'project-status', 'metric_name', '指标', 140, NULL, 'left', 1, 0, 70
  UNION ALL SELECT 'project-status', 'metric_value', '数值', 130, NULL, 'right', 1, 1, 80
  UNION ALL SELECT 'project-status', 'metric_unit', '单位', 90, NULL, 'center', 0, 0, 90
  UNION ALL SELECT 'project-status', 'remark', '备注', 260, NULL, 'left', 0, 0, 100
  UNION ALL SELECT 'project-rank', 'report_name', '报表名称', 160, NULL, 'left', 1, 0, 10
  UNION ALL SELECT 'project-rank', 'dimension', '维度', 120, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'project-rank', 'project_code', '项目编号', 140, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'project-rank', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 40
  UNION ALL SELECT 'project-rank', 'biz_date', '业务日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'project-rank', 'item_name', '项目', 180, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'project-rank', 'metric_name', '指标', 140, NULL, 'left', 1, 0, 70
  UNION ALL SELECT 'project-rank', 'metric_value', '数值', 130, NULL, 'right', 1, 1, 80
  UNION ALL SELECT 'project-rank', 'metric_unit', '单位', 90, NULL, 'center', 0, 0, 90
  UNION ALL SELECT 'project-rank', 'remark', '备注', 260, NULL, 'left', 0, 0, 100
  UNION ALL SELECT 'profit-rank', 'report_name', '报表名称', 160, NULL, 'left', 1, 0, 10
  UNION ALL SELECT 'profit-rank', 'dimension', '维度', 120, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'profit-rank', 'project_code', '项目编号', 140, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'profit-rank', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 40
  UNION ALL SELECT 'profit-rank', 'biz_date', '业务日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'profit-rank', 'item_name', '项目', 180, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'profit-rank', 'metric_name', '指标', 140, NULL, 'left', 1, 0, 70
  UNION ALL SELECT 'profit-rank', 'metric_value', '数值', 130, NULL, 'right', 1, 1, 80
  UNION ALL SELECT 'profit-rank', 'metric_unit', '单位', 90, NULL, 'center', 0, 0, 90
  UNION ALL SELECT 'profit-rank', 'remark', '备注', 260, NULL, 'left', 0, 0, 100
  UNION ALL SELECT 'work-hours', 'report_name', '报表名称', 160, NULL, 'left', 1, 0, 10
  UNION ALL SELECT 'work-hours', 'dimension', '维度', 120, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'work-hours', 'project_code', '项目编号', 140, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'work-hours', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 40
  UNION ALL SELECT 'work-hours', 'biz_date', '业务日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'work-hours', 'item_name', '项目', 180, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'work-hours', 'metric_name', '指标', 140, NULL, 'left', 1, 0, 70
  UNION ALL SELECT 'work-hours', 'metric_value', '数值', 130, NULL, 'right', 1, 1, 80
  UNION ALL SELECT 'work-hours', 'metric_unit', '单位', 90, NULL, 'center', 0, 0, 90
  UNION ALL SELECT 'work-hours', 'remark', '备注', 260, NULL, 'left', 0, 0, 100
  UNION ALL SELECT 'material', 'report_name', '报表名称', 160, NULL, 'left', 1, 0, 10
  UNION ALL SELECT 'material', 'dimension', '维度', 120, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'material', 'project_code', '项目编号', 140, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'material', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 40
  UNION ALL SELECT 'material', 'biz_date', '业务日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'material', 'item_name', '项目', 180, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'material', 'metric_name', '指标', 140, NULL, 'left', 1, 0, 70
  UNION ALL SELECT 'material', 'metric_value', '数值', 130, NULL, 'right', 1, 1, 80
  UNION ALL SELECT 'material', 'metric_unit', '单位', 90, NULL, 'center', 0, 0, 90
  UNION ALL SELECT 'material', 'remark', '备注', 260, NULL, 'left', 0, 0, 100
  UNION ALL SELECT 'expense', 'report_name', '报表名称', 160, NULL, 'left', 1, 0, 10
  UNION ALL SELECT 'expense', 'dimension', '维度', 120, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'expense', 'project_code', '项目编号', 140, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'expense', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 40
  UNION ALL SELECT 'expense', 'biz_date', '业务日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'expense', 'item_name', '项目', 180, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'expense', 'metric_name', '指标', 140, NULL, 'left', 1, 0, 70
  UNION ALL SELECT 'expense', 'metric_value', '数值', 130, NULL, 'right', 1, 1, 80
  UNION ALL SELECT 'expense', 'metric_unit', '单位', 90, NULL, 'center', 0, 0, 90
  UNION ALL SELECT 'expense', 'remark', '备注', 260, NULL, 'left', 0, 0, 100
  UNION ALL SELECT 'cost-structure', 'report_name', '报表名称', 160, NULL, 'left', 1, 0, 10
  UNION ALL SELECT 'cost-structure', 'dimension', '维度', 120, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'cost-structure', 'project_code', '项目编号', 140, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'cost-structure', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 40
  UNION ALL SELECT 'cost-structure', 'biz_date', '业务日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'cost-structure', 'item_name', '项目', 180, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'cost-structure', 'metric_name', '指标', 140, NULL, 'left', 1, 0, 70
  UNION ALL SELECT 'cost-structure', 'metric_value', '数值', 130, NULL, 'right', 1, 1, 80
  UNION ALL SELECT 'cost-structure', 'metric_unit', '单位', 90, NULL, 'center', 0, 0, 90
  UNION ALL SELECT 'cost-structure', 'remark', '备注', 260, NULL, 'left', 0, 0, 100
  UNION ALL SELECT 'receipt-trend', 'report_name', '报表名称', 160, NULL, 'left', 1, 0, 10
  UNION ALL SELECT 'receipt-trend', 'dimension', '维度', 120, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'receipt-trend', 'project_code', '项目编号', 140, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'receipt-trend', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 40
  UNION ALL SELECT 'receipt-trend', 'biz_date', '业务日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'receipt-trend', 'item_name', '项目', 180, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'receipt-trend', 'metric_name', '指标', 140, NULL, 'left', 1, 0, 70
  UNION ALL SELECT 'receipt-trend', 'metric_value', '数值', 130, NULL, 'right', 1, 1, 80
  UNION ALL SELECT 'receipt-trend', 'metric_unit', '单位', 90, NULL, 'center', 0, 0, 90
  UNION ALL SELECT 'receipt-trend', 'remark', '备注', 260, NULL, 'left', 0, 0, 100
  UNION ALL SELECT 'overdue-projects', 'report_name', '报表名称', 160, NULL, 'left', 1, 0, 10
  UNION ALL SELECT 'overdue-projects', 'dimension', '维度', 120, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'overdue-projects', 'project_code', '项目编号', 140, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'overdue-projects', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 40
  UNION ALL SELECT 'overdue-projects', 'biz_date', '业务日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'overdue-projects', 'item_name', '项目', 180, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'overdue-projects', 'metric_name', '指标', 140, NULL, 'left', 1, 0, 70
  UNION ALL SELECT 'overdue-projects', 'metric_value', '数值', 130, NULL, 'right', 1, 1, 80
  UNION ALL SELECT 'overdue-projects', 'metric_unit', '单位', 90, NULL, 'center', 0, 0, 90
  UNION ALL SELECT 'overdue-projects', 'remark', '备注', 260, NULL, 'left', 0, 0, 100
  UNION ALL SELECT 'warning-list', 'report_name', '报表名称', 160, NULL, 'left', 1, 0, 10
  UNION ALL SELECT 'warning-list', 'dimension', '维度', 120, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'warning-list', 'project_code', '项目编号', 140, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'warning-list', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 40
  UNION ALL SELECT 'warning-list', 'biz_date', '业务日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'warning-list', 'item_name', '项目', 180, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'warning-list', 'metric_name', '指标', 140, NULL, 'left', 1, 0, 70
  UNION ALL SELECT 'warning-list', 'metric_value', '数值', 130, NULL, 'right', 1, 1, 80
  UNION ALL SELECT 'warning-list', 'metric_unit', '单位', 90, NULL, 'center', 0, 0, 90
  UNION ALL SELECT 'warning-list', 'remark', '备注', 260, NULL, 'left', 0, 0, 100
  UNION ALL SELECT 'rework-stats', 'report_name', '报表名称', 160, NULL, 'left', 1, 0, 10
  UNION ALL SELECT 'rework-stats', 'dimension', '维度', 120, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'rework-stats', 'project_code', '项目编号', 140, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'rework-stats', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 40
  UNION ALL SELECT 'rework-stats', 'biz_date', '业务日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'rework-stats', 'item_name', '项目', 180, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'rework-stats', 'metric_name', '指标', 140, NULL, 'left', 1, 0, 70
  UNION ALL SELECT 'rework-stats', 'metric_value', '数值', 130, NULL, 'right', 1, 1, 80
  UNION ALL SELECT 'rework-stats', 'metric_unit', '单位', 90, NULL, 'center', 0, 0, 90
  UNION ALL SELECT 'rework-stats', 'remark', '备注', 260, NULL, 'left', 0, 0, 100
  UNION ALL SELECT 'capacity-stats', 'report_name', '报表名称', 160, NULL, 'left', 1, 0, 10
  UNION ALL SELECT 'capacity-stats', 'dimension', '维度', 120, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'capacity-stats', 'project_code', '项目编号', 140, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'capacity-stats', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 40
  UNION ALL SELECT 'capacity-stats', 'biz_date', '业务日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'capacity-stats', 'item_name', '项目', 180, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'capacity-stats', 'metric_name', '指标', 140, NULL, 'left', 1, 0, 70
  UNION ALL SELECT 'capacity-stats', 'metric_value', '数值', 130, NULL, 'right', 1, 1, 80
  UNION ALL SELECT 'capacity-stats', 'metric_unit', '单位', 90, NULL, 'center', 0, 0, 90
  UNION ALL SELECT 'capacity-stats', 'remark', '备注', 260, NULL, 'left', 0, 0, 100
  UNION ALL SELECT 'customer-trend', 'report_name', '报表名称', 160, NULL, 'left', 1, 0, 10
  UNION ALL SELECT 'customer-trend', 'dimension', '维度', 120, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'customer-trend', 'project_code', '项目编号', 140, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'customer-trend', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 40
  UNION ALL SELECT 'customer-trend', 'biz_date', '业务日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'customer-trend', 'item_name', '客户', 180, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'customer-trend', 'metric_name', '指标', 140, NULL, 'left', 1, 0, 70
  UNION ALL SELECT 'customer-trend', 'metric_value', '数值', 130, NULL, 'right', 1, 1, 80
  UNION ALL SELECT 'customer-trend', 'metric_unit', '单位', 90, NULL, 'center', 0, 0, 90
  UNION ALL SELECT 'customer-trend', 'remark', '备注', 260, NULL, 'left', 0, 0, 100
  UNION ALL SELECT 'monthly-cutoff', 'report_name', '报表名称', 160, NULL, 'left', 1, 0, 10
  UNION ALL SELECT 'monthly-cutoff', 'dimension', '维度', 120, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'monthly-cutoff', 'project_code', '项目编号', 140, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'monthly-cutoff', 'project_name', '项目名称', 220, NULL, 'left', 1, 0, 40
  UNION ALL SELECT 'monthly-cutoff', 'biz_date', '业务日期', 120, NULL, 'center', 1, 0, 50
  UNION ALL SELECT 'monthly-cutoff', 'item_name', '项目', 180, NULL, 'left', 1, 0, 60
  UNION ALL SELECT 'monthly-cutoff', 'metric_name', '指标', 140, NULL, 'left', 1, 0, 70
  UNION ALL SELECT 'monthly-cutoff', 'metric_value', '数值', 130, NULL, 'right', 1, 1, 80
  UNION ALL SELECT 'monthly-cutoff', 'metric_unit', '单位', 90, NULL, 'center', 0, 0, 90
  UNION ALL SELECT 'monthly-cutoff', 'remark', '备注', 260, NULL, 'left', 0, 0, 100
) x ON x.`view_code` = v.`view_code`
WHERE v.`tenant_id` = 1
  AND NOT EXISTS (
    SELECT 1 FROM `project_list_column_def` c
    WHERE c.`view_id` = v.`id`
      AND c.`field_code` = x.`field_code`
      AND c.`tenant_id` = 1
  );

-- Revised-flow metadata: handover review, batch acceptance, acceptance-backed inbound items,
-- and minimal contracts. These rows are dynamic UI metadata only; they do not add alternate APIs.
INSERT INTO `project_object_def` (`object_code`, `object_name`, `table_name`, `object_type`, `enable_process`, `default_process_key`, `status`, `remark`, `creator`, `updater`, `deleted`, `tenant_id`) VALUES
('project_process_handover_review', '工序交接审核', 'project_process_handover_review', 1, 0, NULL, 0, '下序负责人审核上序完工交接；无独立创建入口', 'system', 'system', b'0', 1),
('project_product_inbound_item', '成品入库明细', 'project_product_inbound_item', 2, 0, NULL, 0, '逐行绑定可用验收批次的成品入库明细', 'system', 'system', b'0', 1),
('project_contract', '合同管理', 'project_contract', 1, 0, NULL, 0, '合同元数据及订单归集关系；成本和盈利仍归属订单', 'system', 'system', b'0', 1)
ON DUPLICATE KEY UPDATE
  `object_name` = VALUES(`object_name`),
  `table_name` = VALUES(`table_name`),
  `object_type` = VALUES(`object_type`),
  `enable_process` = VALUES(`enable_process`),
  `default_process_key` = VALUES(`default_process_key`),
  `status` = VALUES(`status`),
  `remark` = VALUES(`remark`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

INSERT INTO `project_field_def` (`object_code`, `field_code`, `field_name`, `field_type`, `core_flag`, `physical_column`, `required`, `unique_flag`, `readonly_flag`, `searchable`, `sortable`, `groupable`, `exportable`, `sort_no`, `status`, `creator`, `updater`, `deleted`, `tenant_id`) VALUES
('project_acceptance_record', 'acceptance_no', '验收单号', 'string', 1, 'acceptance_no', 1, 1, 1, 1, 1, 0, 1, 10, 0, 'system', 'system', b'0', 1),
('project_acceptance_record', 'project_id', '订单/项目', 'long', 1, 'project_id', 1, 0, 0, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_acceptance_record', 'batch_qty', '本批验收数量', 'decimal', 1, 'batch_qty', 1, 0, 0, 0, 1, 0, 1, 30, 0, 'system', 'system', b'0', 1),
('project_acceptance_record', 'acceptance_type', '验收类型', 'string', 1, 'acceptance_type', 1, 0, 1, 1, 1, 1, 1, 40, 0, 'system', 'system', b'0', 1),
('project_acceptance_record', 'source_acceptance_id', '来源验收记录', 'long', 1, 'source_acceptance_id', 0, 0, 1, 1, 0, 1, 1, 50, 0, 'system', 'system', b'0', 1),
('project_acceptance_record', 'rework_id', '返修记录', 'long', 1, 'rework_id', 0, 0, 1, 1, 0, 1, 1, 60, 0, 'system', 'system', b'0', 1),
('project_acceptance_record', 'qualified_qty', '合格数量', 'decimal', 1, 'qualified_qty', 1, 0, 0, 0, 1, 0, 1, 70, 0, 'system', 'system', b'0', 1),
('project_acceptance_record', 'unqualified_qty', '不合格数量', 'decimal', 1, 'unqualified_qty', 1, 0, 0, 0, 1, 0, 1, 80, 0, 'system', 'system', b'0', 1),
('project_acceptance_record', 'status', '验收状态', 'string', 1, 'status', 1, 0, 1, 1, 1, 1, 1, 90, 0, 'system', 'system', b'0', 1),
('project_acceptance_record', 'result', '验收结果', 'string', 1, 'result', 0, 0, 1, 1, 1, 1, 1, 100, 0, 'system', 'system', b'0', 1),
('project_process_handover_review', 'project_id', '订单/项目', 'long', 1, 'project_id', 1, 0, 1, 1, 0, 1, 1, 10, 0, 'system', 'system', b'0', 1),
('project_process_handover_review', 'previous_task_id', '上道工序', 'long', 1, 'previous_task_id', 1, 0, 1, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_process_handover_review', 'next_task_id', '下道工序', 'long', 1, 'next_task_id', 1, 0, 1, 1, 0, 1, 1, 30, 0, 'system', 'system', b'0', 1),
('project_process_handover_review', 'review_round', '审核轮次', 'int', 1, 'review_round', 1, 0, 1, 0, 1, 0, 1, 40, 0, 'system', 'system', b'0', 1),
('project_process_handover_review', 'status', '审核状态', 'string', 1, 'status', 1, 0, 1, 1, 1, 1, 1, 50, 0, 'system', 'system', b'0', 1),
('project_process_handover_review', 'submitted_by', '提交人', 'long', 1, 'submitted_by', 1, 0, 1, 1, 0, 1, 1, 60, 0, 'system', 'system', b'0', 1),
('project_process_handover_review', 'submitted_at', '提交时间', 'datetime', 1, 'submitted_at', 1, 0, 1, 1, 1, 0, 1, 70, 0, 'system', 'system', b'0', 1),
('project_process_handover_review', 'reviewer_user_id', '审核人快照', 'long', 1, 'reviewer_user_id', 1, 0, 1, 1, 0, 1, 1, 80, 0, 'system', 'system', b'0', 1),
('project_process_handover_review', 'reviewed_at', '审核时间', 'datetime', 1, 'reviewed_at', 0, 0, 1, 1, 1, 0, 1, 90, 0, 'system', 'system', b'0', 1),
('project_process_handover_review', 'reject_reason', '驳回原因', 'text', 1, 'reject_reason', 0, 0, 1, 0, 0, 0, 1, 100, 0, 'system', 'system', b'0', 1),
('project_process_handover_review', 'attachment_urls', '交接附件', 'json', 1, 'attachment_urls', 0, 0, 1, 0, 0, 0, 1, 110, 0, 'system', 'system', b'0', 1),
('project_process_handover_review', 'remark', '提交备注', 'text', 1, 'remark', 0, 0, 1, 0, 0, 0, 1, 120, 0, 'system', 'system', b'0', 1),
('project_process_handover_review', 'review_remark', '审核备注', 'text', 1, 'review_remark', 0, 0, 1, 0, 0, 0, 1, 130, 0, 'system', 'system', b'0', 1),
('project_product_inbound_item', 'inbound_id', '入库单', 'long', 1, 'inbound_id', 1, 0, 1, 1, 0, 1, 1, 10, 0, 'system', 'system', b'0', 1),
('project_product_inbound_item', 'acceptance_record_id', '验收批次', 'long', 1, 'acceptance_record_id', 1, 0, 0, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_product_inbound_item', 'product_name', '产品名称', 'string', 1, 'product_name', 1, 0, 0, 1, 1, 0, 1, 30, 0, 'system', 'system', b'0', 1),
('project_product_inbound_item', 'spec_model', '规格型号', 'string', 1, 'spec_model', 0, 0, 0, 1, 1, 0, 1, 40, 0, 'system', 'system', b'0', 1),
('project_product_inbound_item', 'unit', '单位', 'string', 1, 'unit', 0, 0, 0, 1, 0, 0, 1, 50, 0, 'system', 'system', b'0', 1),
('project_product_inbound_item', 'qty', '入库数量', 'decimal', 1, 'qty', 1, 0, 0, 0, 1, 0, 1, 60, 0, 'system', 'system', b'0', 1),
('project_contract', 'contract_no', '合同编号', 'string', 1, 'contract_no', 1, 1, 0, 1, 1, 0, 1, 10, 0, 'system', 'system', b'0', 1),
('project_contract', 'attachment_urls', '合同附件', 'json', 1, 'attachment_urls', 0, 0, 0, 0, 0, 0, 1, 20, 0, 'system', 'system', b'0', 1),
('project_contract', 'status', '合同状态', 'string', 1, 'status', 1, 0, 1, 1, 1, 1, 1, 30, 0, 'system', 'system', b'0', 1),
('project_contract', 'remark', '备注', 'text', 1, 'remark', 0, 0, 0, 0, 0, 0, 1, 40, 0, 'system', 'system', b'0', 1),
('project_contract', 'custom_data', '扩展字段', 'json', 0, 'custom_data', 0, 0, 0, 0, 0, 0, 1, 50, 0, 'system', 'system', b'0', 1)
ON DUPLICATE KEY UPDATE
  `field_name` = VALUES(`field_name`),
  `field_type` = VALUES(`field_type`),
  `core_flag` = VALUES(`core_flag`),
  `physical_column` = VALUES(`physical_column`),
  `required` = VALUES(`required`),
  `unique_flag` = VALUES(`unique_flag`),
  `readonly_flag` = VALUES(`readonly_flag`),
  `searchable` = VALUES(`searchable`),
  `sortable` = VALUES(`sortable`),
  `groupable` = VALUES(`groupable`),
  `exportable` = VALUES(`exportable`),
  `sort_no` = VALUES(`sort_no`),
  `status` = VALUES(`status`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

INSERT INTO `project_form_def` (`object_code`, `form_code`, `form_name`, `scene`, `version`, `active_flag`, `layout_config`, `creator`, `updater`, `deleted`, `tenant_id`) VALUES
('project_acceptance_record', 'project_acceptance_record_create', '分批验收表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1),
('project_process_handover_review', 'project_process_handover_review_review', '工序交接审核表单', 'update', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1),
('project_product_inbound_item', 'project_product_inbound_item_create', '成品入库明细表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1),
('project_contract', 'project_contract_create', '合同创建表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1)
ON DUPLICATE KEY UPDATE
  `object_code` = VALUES(`object_code`),
  `form_name` = VALUES(`form_name`),
  `scene` = VALUES(`scene`),
  `version` = VALUES(`version`),
  `active_flag` = VALUES(`active_flag`),
  `layout_config` = VALUES(`layout_config`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

INSERT INTO `project_form_group_def` (`form_id`, `group_code`, `group_name`, `icon`, `collapsible`, `default_expand`, `sort_no`, `tenant_id`)
SELECT f.`id`, 'base', x.`group_name`, x.`icon`, 1, 1, 10, 1
FROM `project_form_def` f
JOIN (
  SELECT 'project_acceptance_record_create' AS `form_code`, '分批验收信息' AS `group_name`, 'ep:checked' AS `icon`
  UNION ALL SELECT 'project_process_handover_review_review', '交接审核信息', 'ep:connection'
  UNION ALL SELECT 'project_product_inbound_item_create', '入库明细信息', 'ep:download'
  UNION ALL SELECT 'project_contract_create', '合同信息', 'ep:document'
) x ON x.`form_code` = f.`form_code`
WHERE f.`tenant_id` = 1
  AND NOT EXISTS (
    SELECT 1 FROM `project_form_group_def` g
    WHERE g.`form_id` = f.`id` AND g.`group_code` = 'base' AND g.`tenant_id` = 1
  );

UPDATE `project_form_group_def` g
JOIN `project_form_def` f ON f.`id` = g.`form_id` AND f.`tenant_id` = g.`tenant_id`
SET g.`deleted` = b'0'
WHERE g.`tenant_id` = 1 AND g.`group_code` = 'base'
  AND f.`form_code` IN ('project_acceptance_record_create', 'project_process_handover_review_review',
                        'project_product_inbound_item_create', 'project_contract_create');

INSERT INTO `project_form_field_def` (`form_id`, `group_id`, `field_code`, `component_type`, `label`, `placeholder`, `span`, `required`, `readonly`, `hidden`, `visible_rule`, `linkage_rule`, `component_props`, `sort_no`, `tenant_id`)
SELECT f.`id`, g.`id`, x.`field_code`, x.`component_type`, x.`label`, x.`placeholder`, 12,
       x.`required`, x.`readonly`, 0, NULL, NULL, JSON_OBJECT(), x.`sort_no`, 1
FROM `project_form_def` f
JOIN `project_form_group_def` g
  ON g.`form_id` = f.`id` AND g.`tenant_id` = 1
JOIN (
  SELECT 'project_acceptance_record_create' AS `form_code`, 'base' AS `group_code`, 'acceptance_no' AS `field_code`, 'input' AS `component_type`, '验收单号' AS `label`, '请输入验收单号' AS `placeholder`, 1 AS `required`, 0 AS `readonly`, 10 AS `sort_no`
  UNION ALL SELECT 'project_acceptance_record_create', 'base', 'project_id', 'project-select', '订单/项目', '请选择订单/项目', 1, 0, 20
  UNION ALL SELECT 'project_acceptance_record_create', 'base', 'batch_qty', 'number-input', '本批验收数量', '请输入本批验收数量', 1, 0, 30
  UNION ALL SELECT 'project_acceptance_record_create', 'base', 'acceptance_type', 'select', '验收类型', '请选择验收类型', 1, 0, 40
  UNION ALL SELECT 'project_acceptance_record_create', 'base', 'source_acceptance_id', 'number-input', '来源验收记录', '复验时选择来源验收', 0, 0, 50
  UNION ALL SELECT 'project_acceptance_record_create', 'base', 'rework_id', 'number-input', '返修记录', '复验时选择返修记录', 0, 0, 60
  UNION ALL SELECT 'project_acceptance_record_create', 'base', 'qualified_qty', 'number-input', '合格数量', '请输入合格数量', 1, 0, 70
  UNION ALL SELECT 'project_acceptance_record_create', 'base', 'unqualified_qty', 'number-input', '不合格数量', '请输入不合格数量', 1, 0, 80
  UNION ALL SELECT 'project_acceptance_record_create', 'base', 'status', 'select', '验收状态', '系统计算', 1, 1, 90
  UNION ALL SELECT 'project_acceptance_record_create', 'base', 'result', 'select', '验收结果', '系统计算', 0, 1, 100
  UNION ALL SELECT 'project_process_handover_review_review', 'base', 'project_id', 'project-select', '订单/项目', '订单/项目', 1, 1, 10
  UNION ALL SELECT 'project_process_handover_review_review', 'base', 'previous_task_id', 'number-input', '上道工序', '上道工序', 1, 1, 20
  UNION ALL SELECT 'project_process_handover_review_review', 'base', 'next_task_id', 'number-input', '下道工序', '下道工序', 1, 1, 30
  UNION ALL SELECT 'project_process_handover_review_review', 'base', 'review_round', 'number-input', '审核轮次', '审核轮次', 1, 1, 40
  UNION ALL SELECT 'project_process_handover_review_review', 'base', 'status', 'select', '审核状态', '审核状态', 1, 1, 50
  UNION ALL SELECT 'project_process_handover_review_review', 'base', 'reviewer_user_id', 'number-input', '审核人快照', '审核人快照', 1, 1, 60
  UNION ALL SELECT 'project_process_handover_review_review', 'base', 'reject_reason', 'textarea', '驳回原因', '驳回时必须填写', 0, 0, 70
  UNION ALL SELECT 'project_process_handover_review_review', 'base', 'review_remark', 'textarea', '审核备注', '请输入审核备注', 0, 0, 80
  UNION ALL SELECT 'project_product_inbound_item_create', 'base', 'inbound_id', 'number-input', '入库单', '入库单', 1, 1, 10
  UNION ALL SELECT 'project_product_inbound_item_create', 'base', 'acceptance_record_id', 'number-input', '验收批次', '请选择验收批次', 1, 0, 20
  UNION ALL SELECT 'project_product_inbound_item_create', 'base', 'product_name', 'input', '产品名称', '请输入产品名称', 1, 0, 30
  UNION ALL SELECT 'project_product_inbound_item_create', 'base', 'spec_model', 'input', '规格型号', '请输入规格型号', 0, 0, 40
  UNION ALL SELECT 'project_product_inbound_item_create', 'base', 'unit', 'input', '单位', '请输入单位', 0, 0, 50
  UNION ALL SELECT 'project_product_inbound_item_create', 'base', 'qty', 'number-input', '入库数量', '请输入入库数量', 1, 0, 60
  UNION ALL SELECT 'project_contract_create', 'base', 'contract_no', 'input', '合同编号', '手动输入合同编号', 1, 0, 10
  UNION ALL SELECT 'project_contract_create', 'base', 'attachment_urls', 'textarea', '合同附件', '填写附件 URL 列表', 0, 0, 20
  UNION ALL SELECT 'project_contract_create', 'base', 'status', 'select', '合同状态', '系统维护', 1, 1, 30
  UNION ALL SELECT 'project_contract_create', 'base', 'remark', 'textarea', '备注', '请输入备注', 0, 0, 40
  UNION ALL SELECT 'project_contract_create', 'base', 'custom_data', 'textarea', '扩展字段', '填写扩展字段 JSON', 0, 0, 50
) x ON x.`form_code` = f.`form_code` AND x.`group_code` = g.`group_code`
WHERE f.`tenant_id` = 1
  AND NOT EXISTS (
    SELECT 1 FROM `project_form_field_def` ff
    WHERE ff.`form_id` = f.`id` AND ff.`field_code` = x.`field_code` AND ff.`tenant_id` = 1
  );

UPDATE `project_form_field_def` ff
JOIN `project_form_def` f ON f.`id` = ff.`form_id` AND f.`tenant_id` = ff.`tenant_id`
SET ff.`deleted` = b'0'
WHERE ff.`tenant_id` = 1
  AND f.`form_code` IN ('project_acceptance_record_create', 'project_process_handover_review_review',
                        'project_product_inbound_item_create', 'project_contract_create');

INSERT INTO `project_list_view_def` (`object_code`, `view_code`, `view_name`, `scene`, `owner_type`, `owner_id`, `default_flag`, `filter_config`, `sort_config`, `page_size`, `creator`, `updater`, `deleted`, `tenant_id`) VALUES
('project_acceptance_record', 'project_acceptance_record_list', '验收记录默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'create_time', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_process_handover_review', 'project_process_handover_review_list', '工序交接审核列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'submitted_at', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_product_inbound_item', 'project_product_inbound_item_list', '成品入库明细列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'id', 'order', 'asc'), 20, 'system', 'system', b'0', 1),
('project_contract', 'project_contract_list', '合同默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'id', 'order', 'desc'), 20, 'system', 'system', b'0', 1)
ON DUPLICATE KEY UPDATE
  `object_code` = VALUES(`object_code`),
  `view_name` = VALUES(`view_name`),
  `scene` = VALUES(`scene`),
  `owner_type` = VALUES(`owner_type`),
  `owner_id` = VALUES(`owner_id`),
  `default_flag` = VALUES(`default_flag`),
  `filter_config` = VALUES(`filter_config`),
  `sort_config` = VALUES(`sort_config`),
  `page_size` = VALUES(`page_size`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

INSERT INTO `project_list_column_def` (`view_id`, `field_code`, `title`, `width`, `fixed`, `align`, `visible`, `sortable`, `summary`, `format_config`, `sort_no`, `tenant_id`)
SELECT v.`id`, x.`field_code`, x.`title`, x.`width`, x.`fixed`, x.`align`, 1, x.`sortable`, 0,
       JSON_OBJECT(), x.`sort_no`, 1
FROM `project_list_view_def` v
JOIN (
  SELECT 'project_acceptance_record_list' AS `view_code`, 'acceptance_no' AS `field_code`, '验收单号' AS `title`, 160 AS `width`, 'left' AS `fixed`, 'left' AS `align`, 1 AS `sortable`, 10 AS `sort_no`
  UNION ALL SELECT 'project_acceptance_record_list', 'project_id', '订单/项目', 180, NULL, 'left', 0, 20
  UNION ALL SELECT 'project_acceptance_record_list', 'batch_qty', '本批数量', 120, NULL, 'right', 1, 30
  UNION ALL SELECT 'project_acceptance_record_list', 'acceptance_type', '验收类型', 110, NULL, 'center', 1, 40
  UNION ALL SELECT 'project_acceptance_record_list', 'qualified_qty', '合格数量', 120, NULL, 'right', 1, 50
  UNION ALL SELECT 'project_acceptance_record_list', 'unqualified_qty', '不合格数量', 120, NULL, 'right', 1, 60
  UNION ALL SELECT 'project_acceptance_record_list', 'status', '验收状态', 110, NULL, 'center', 1, 70
  UNION ALL SELECT 'project_acceptance_record_list', 'result', '验收结果', 110, NULL, 'center', 1, 80
  UNION ALL SELECT 'project_process_handover_review_list', 'project_id', '订单/项目', 180, 'left', 'left', 0, 10
  UNION ALL SELECT 'project_process_handover_review_list', 'previous_task_id', '上道工序', 140, NULL, 'right', 0, 20
  UNION ALL SELECT 'project_process_handover_review_list', 'next_task_id', '下道工序', 140, NULL, 'right', 0, 30
  UNION ALL SELECT 'project_process_handover_review_list', 'review_round', '轮次', 80, NULL, 'right', 1, 40
  UNION ALL SELECT 'project_process_handover_review_list', 'status', '审核状态', 110, NULL, 'center', 1, 50
  UNION ALL SELECT 'project_process_handover_review_list', 'reviewer_user_id', '审核人', 110, NULL, 'right', 0, 60
  UNION ALL SELECT 'project_process_handover_review_list', 'submitted_at', '提交时间', 160, NULL, 'center', 1, 70
  UNION ALL SELECT 'project_process_handover_review_list', 'reviewed_at', '审核时间', 160, NULL, 'center', 1, 80
  UNION ALL SELECT 'project_product_inbound_item_list', 'acceptance_record_id', '验收批次', 130, 'left', 'right', 0, 10
  UNION ALL SELECT 'project_product_inbound_item_list', 'product_name', '产品名称', 180, NULL, 'left', 1, 20
  UNION ALL SELECT 'project_product_inbound_item_list', 'spec_model', '规格型号', 160, NULL, 'left', 1, 30
  UNION ALL SELECT 'project_product_inbound_item_list', 'unit', '单位', 80, NULL, 'center', 0, 40
  UNION ALL SELECT 'project_product_inbound_item_list', 'qty', '入库数量', 120, NULL, 'right', 1, 50
  UNION ALL SELECT 'project_contract_list', 'contract_no', '合同编号', 180, 'left', 'left', 1, 10
  UNION ALL SELECT 'project_contract_list', 'status', '合同状态', 110, NULL, 'center', 1, 20
  UNION ALL SELECT 'project_contract_list', 'remark', '备注', 260, NULL, 'left', 0, 30
) x ON x.`view_code` = v.`view_code`
WHERE v.`tenant_id` = 1
  AND NOT EXISTS (
    SELECT 1 FROM `project_list_column_def` c
    WHERE c.`view_id` = v.`id` AND c.`field_code` = x.`field_code` AND c.`tenant_id` = 1
  );

UPDATE `project_list_column_def` c
JOIN `project_list_view_def` v ON v.`id` = c.`view_id` AND v.`tenant_id` = c.`tenant_id`
SET c.`deleted` = b'0'
WHERE c.`tenant_id` = 1
  AND v.`view_code` IN ('project_acceptance_record_list', 'project_process_handover_review_list',
                        'project_product_inbound_item_list', 'project_contract_list');

-- Phase 0 full-flow object metadata baseline.
INSERT INTO `project_object_def` (`object_code`, `object_name`, `table_name`, `object_type`, `enable_process`, `default_process_key`, `status`, `remark`, `creator`, `updater`, `deleted`, `tenant_id`) VALUES
('project_technical_prepare', '技术准备单', 'project_technical_prepare', 1, 0, NULL, 0, '图纸、工艺、技术和安全要求确认', 'system', 'system', b'0', 1),
('project_dispatch_history', '派工历史', 'project_dispatch_history', 1, 0, NULL, 0, '派工、补派、改派、撤回的历史记录', 'system', 'system', b'0', 1),
('project_acceptance_record', '验收记录', 'project_acceptance_record', 1, 0, NULL, 0, '订单级分批初验和返修复验记录', 'system', 'system', b'0', 1),
('project_rework_record', '返修记录', 'project_rework_record', 1, 0, NULL, 0, '不合格返修和多轮复验记录', 'system', 'system', b'0', 1),
('project_stock_balance', '库存余额', 'project_stock_balance', 1, 0, NULL, 0, '按物料、项目、仓库维护库存余额', 'system', 'system', b'0', 1),
('project_delivery_signoff', '客户签收单', 'project_delivery_signoff', 1, 0, NULL, 0, '出库/送货后的客户签收和质保记录', 'system', 'system', b'0', 1),
('project_plan_approval', '计划审批单', 'project_plan_approval', 1, 1, 'project_plan_approval', 0, '采购、外协、费用等计划类独立审批单', 'system', 'system', b'0', 1),
('project_attachment_record', '附件记录', 'project_attachment_record', 2, 0, NULL, 0, '主流程业务附件记录', 'system', 'system', b'0', 1),
('project_operation_log', '操作日志', 'project_operation_log', 2, 0, NULL, 0, '状态、派工、验收、反冲等关键操作日志', 'system', 'system', b'0', 1),
('project_print_template', '打印模板', 'project_print_template', 2, 0, NULL, 0, '第一期纸质单据打印模板', 'system', 'system', b'0', 1)
ON DUPLICATE KEY UPDATE
  `object_name` = VALUES(`object_name`),
  `table_name` = VALUES(`table_name`),
  `object_type` = VALUES(`object_type`),
  `enable_process` = VALUES(`enable_process`),
  `default_process_key` = VALUES(`default_process_key`),
  `status` = VALUES(`status`),
  `remark` = VALUES(`remark`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

INSERT INTO `project_field_def` (`object_code`, `field_code`, `field_name`, `field_type`, `core_flag`, `physical_column`, `required`, `unique_flag`, `readonly_flag`, `searchable`, `sortable`, `groupable`, `exportable`, `sort_no`, `status`, `creator`, `updater`, `deleted`, `tenant_id`) VALUES
('project_technical_prepare', 'prepare_no', '技术准备单号', 'string', 1, 'prepare_no', 1, 1, 1, 1, 1, 0, 1, 10, 0, 'system', 'system', b'0', 1),
('project_technical_prepare', 'project_id', '项目', 'long', 1, 'project_id', 1, 0, 0, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_technical_prepare', 'status', '技术准备状态', 'string', 1, 'status', 1, 0, 1, 1, 1, 1, 1, 30, 0, 'system', 'system', b'0', 1),
('project_dispatch_history', 'project_id', '项目', 'long', 1, 'project_id', 1, 0, 1, 1, 0, 1, 1, 10, 0, 'system', 'system', b'0', 1),
('project_dispatch_history', 'process_task_id', '工序', 'long', 1, 'process_task_id', 1, 0, 1, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_dispatch_history', 'action_type', '派工动作', 'string', 1, 'action_type', 1, 0, 1, 1, 1, 1, 1, 30, 0, 'system', 'system', b'0', 1),
('project_rework_record', 'rework_no', '返修单号', 'string', 1, 'rework_no', 1, 1, 1, 1, 1, 0, 1, 10, 0, 'system', 'system', b'0', 1),
('project_rework_record', 'project_id', '项目', 'long', 1, 'project_id', 1, 0, 0, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_rework_record', 'round_no', '返修轮次', 'int', 1, 'round_no', 1, 0, 1, 1, 1, 1, 1, 30, 0, 'system', 'system', b'0', 1),
('project_rework_record', 'status', '返修状态', 'string', 1, 'status', 1, 0, 1, 1, 1, 1, 1, 40, 0, 'system', 'system', b'0', 1),
('project_stock_balance', 'material_id', '物料', 'long', 1, 'material_id', 1, 0, 1, 1, 0, 1, 1, 10, 0, 'system', 'system', b'0', 1),
('project_stock_balance', 'project_id', '项目', 'long', 1, 'project_id', 1, 0, 1, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_stock_balance', 'warehouse_code', '仓库编码', 'string', 1, 'warehouse_code', 1, 0, 1, 1, 1, 1, 1, 30, 0, 'system', 'system', b'0', 1),
('project_stock_balance', 'current_qty', '当前库存', 'decimal', 1, 'current_qty', 1, 0, 1, 0, 1, 0, 1, 40, 0, 'system', 'system', b'0', 1),
('project_stock_balance', 'available_qty', '可用库存', 'decimal', 1, 'available_qty', 1, 0, 1, 0, 1, 0, 1, 50, 0, 'system', 'system', b'0', 1),
('project_delivery_signoff', 'signoff_no', '签收单号', 'string', 1, 'signoff_no', 1, 1, 1, 1, 1, 0, 1, 10, 0, 'system', 'system', b'0', 1),
('project_delivery_signoff', 'project_id', '项目', 'long', 1, 'project_id', 1, 0, 0, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_delivery_signoff', 'outbound_id', '出库/送货单', 'long', 1, 'outbound_id', 1, 0, 1, 1, 0, 1, 1, 30, 0, 'system', 'system', b'0', 1),
('project_delivery_signoff', 'status', '签收状态', 'string', 1, 'status', 1, 0, 1, 1, 1, 1, 1, 40, 0, 'system', 'system', b'0', 1),
('project_plan_approval', 'plan_no', '计划审批单号', 'string', 1, 'plan_no', 1, 1, 1, 1, 1, 0, 1, 10, 0, 'system', 'system', b'0', 1),
('project_plan_approval', 'project_id', '项目', 'long', 1, 'project_id', 1, 0, 0, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_plan_approval', 'plan_type', '计划类型', 'string', 1, 'plan_type', 1, 0, 0, 1, 1, 1, 1, 30, 0, 'system', 'system', b'0', 1),
('project_plan_approval', 'status', '审批状态', 'string', 1, 'status', 1, 0, 1, 1, 1, 1, 1, 40, 0, 'system', 'system', b'0', 1),
('project_attachment_record', 'object_code', '业务对象', 'string', 1, 'object_code', 1, 0, 1, 1, 1, 1, 1, 10, 0, 'system', 'system', b'0', 1),
('project_attachment_record', 'biz_id', '业务 ID', 'long', 1, 'biz_id', 1, 0, 1, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_attachment_record', 'file_url', '文件地址', 'string', 1, 'file_url', 1, 0, 1, 0, 0, 0, 1, 30, 0, 'system', 'system', b'0', 1),
('project_operation_log', 'object_code', '业务对象', 'string', 1, 'object_code', 1, 0, 1, 1, 1, 1, 1, 10, 0, 'system', 'system', b'0', 1),
('project_operation_log', 'biz_id', '业务 ID', 'long', 1, 'biz_id', 1, 0, 1, 1, 0, 1, 1, 20, 0, 'system', 'system', b'0', 1),
('project_operation_log', 'action_type', '操作类型', 'string', 1, 'action_type', 1, 0, 1, 1, 1, 1, 1, 30, 0, 'system', 'system', b'0', 1),
('project_operation_log', 'operate_time', '操作时间', 'datetime', 1, 'operate_time', 1, 0, 1, 1, 1, 0, 1, 40, 0, 'system', 'system', b'0', 1),
('project_print_template', 'object_code', '业务对象', 'string', 1, 'object_code', 1, 0, 0, 1, 1, 1, 1, 10, 0, 'system', 'system', b'0', 1),
('project_print_template', 'template_code', '模板编码', 'string', 1, 'template_code', 1, 1, 0, 1, 1, 0, 1, 20, 0, 'system', 'system', b'0', 1),
('project_print_template', 'template_name', '模板名称', 'string', 1, 'template_name', 1, 0, 0, 1, 1, 0, 1, 30, 0, 'system', 'system', b'0', 1),
('project_print_template', 'active_flag', '启用状态', 'boolean', 1, 'active_flag', 1, 0, 0, 1, 1, 1, 1, 40, 0, 'system', 'system', b'0', 1)
ON DUPLICATE KEY UPDATE
  `field_name` = VALUES(`field_name`),
  `field_type` = VALUES(`field_type`),
  `core_flag` = VALUES(`core_flag`),
  `physical_column` = VALUES(`physical_column`),
  `required` = VALUES(`required`),
  `readonly_flag` = VALUES(`readonly_flag`),
  `searchable` = VALUES(`searchable`),
  `sortable` = VALUES(`sortable`),
  `groupable` = VALUES(`groupable`),
  `exportable` = VALUES(`exportable`),
  `sort_no` = VALUES(`sort_no`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

INSERT INTO `project_form_def` (`object_code`, `form_code`, `form_name`, `scene`, `version`, `active_flag`, `layout_config`, `creator`, `updater`, `deleted`, `tenant_id`) VALUES
('project_technical_prepare', 'project_technical_prepare_create', '技术准备创建表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1),
('project_dispatch_history', 'project_dispatch_history_create', '派工历史记录表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1),
('project_rework_record', 'project_rework_record_create', '返修记录表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1),
('project_stock_balance', 'project_stock_balance_create', '库存余额表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1),
('project_delivery_signoff', 'project_delivery_signoff_create', '客户签收表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1),
('project_plan_approval', 'project_plan_approval_create', '计划审批表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1),
('project_attachment_record', 'project_attachment_record_create', '附件记录表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1),
('project_operation_log', 'project_operation_log_create', '操作日志表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1),
('project_print_template', 'project_print_template_create', '打印模板表单', 'create', 1, 1, JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1)
ON DUPLICATE KEY UPDATE
  `object_code` = VALUES(`object_code`),
  `form_name` = VALUES(`form_name`),
  `scene` = VALUES(`scene`),
  `version` = VALUES(`version`),
  `active_flag` = VALUES(`active_flag`),
  `layout_config` = VALUES(`layout_config`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

INSERT INTO `project_form_group_def` (`form_id`, `group_code`, `group_name`, `icon`, `collapsible`, `default_expand`, `sort_no`, `tenant_id`)
SELECT f.`id`, x.`group_code`, x.`group_name`, x.`icon`, 1, 1, x.`sort_no`, 1
FROM `project_form_def` f
JOIN (
  SELECT 'project_technical_prepare_create' AS `form_code`, 'base' AS `group_code`, '技术准备信息' AS `group_name`, 'ep:document' AS `icon`, 10 AS `sort_no`
  UNION ALL SELECT 'project_dispatch_history_create', 'base', '派工历史信息', 'ep:connection', 10
  UNION ALL SELECT 'project_rework_record_create', 'base', '返修信息', 'ep:refresh', 10
  UNION ALL SELECT 'project_stock_balance_create', 'base', '库存余额信息', 'ep:box', 10
  UNION ALL SELECT 'project_delivery_signoff_create', 'base', '签收信息', 'ep:finished', 10
  UNION ALL SELECT 'project_plan_approval_create', 'base', '计划审批信息', 'ep:tickets', 10
  UNION ALL SELECT 'project_attachment_record_create', 'base', '附件信息', 'ep:paperclip', 10
  UNION ALL SELECT 'project_operation_log_create', 'base', '操作日志信息', 'ep:list', 10
  UNION ALL SELECT 'project_print_template_create', 'base', '打印模板信息', 'ep:printer', 10
) x ON x.`form_code` = f.`form_code`
WHERE f.`tenant_id` = 1
  AND NOT EXISTS (
    SELECT 1 FROM `project_form_group_def` g
    WHERE g.`form_id` = f.`id`
      AND g.`group_code` = x.`group_code`
      AND g.`tenant_id` = 1
  );

INSERT INTO `project_form_field_def` (`form_id`, `group_id`, `field_code`, `component_type`, `label`, `placeholder`, `span`, `required`, `readonly`, `hidden`, `visible_rule`, `linkage_rule`, `component_props`, `sort_no`, `tenant_id`)
SELECT f.`id`, g.`id`, x.`field_code`, x.`component_type`, x.`label`, x.`placeholder`, x.`span`, x.`required`, x.`readonly`, 0, NULL, NULL, JSON_OBJECT(), x.`sort_no`, 1
FROM `project_form_def` f
JOIN `project_form_group_def` g ON g.`form_id` = f.`id` AND g.`tenant_id` = 1
JOIN (
  SELECT 'project_technical_prepare_create' AS `form_code`, 'base' AS `group_code`, 'prepare_no' AS `field_code`, 'input' AS `component_type`, '技术准备单号' AS `label`, '请输入技术准备单号' AS `placeholder`, 12 AS `span`, 1 AS `required`, 0 AS `readonly`, 10 AS `sort_no`
  UNION ALL SELECT 'project_technical_prepare_create', 'base', 'project_id', 'project-select', '项目', '请选择项目', 12, 1, 0, 20
  UNION ALL SELECT 'project_technical_prepare_create', 'base', 'status', 'select', '技术准备状态', '技术准备状态', 12, 1, 1, 30
  UNION ALL SELECT 'project_dispatch_history_create', 'base', 'project_id', 'project-select', '项目', '请选择项目', 12, 1, 1, 10
  UNION ALL SELECT 'project_dispatch_history_create', 'base', 'process_task_id', 'process-task-select', '工序', '请选择工序', 12, 1, 1, 20
  UNION ALL SELECT 'project_dispatch_history_create', 'base', 'action_type', 'select', '派工动作', '派工动作', 12, 1, 1, 30
  UNION ALL SELECT 'project_rework_record_create', 'base', 'rework_no', 'input', '返修单号', '请输入返修单号', 12, 1, 0, 10
  UNION ALL SELECT 'project_rework_record_create', 'base', 'project_id', 'project-select', '项目', '请选择项目', 12, 1, 0, 20
  UNION ALL SELECT 'project_rework_record_create', 'base', 'round_no', 'number-input', '返修轮次', '返修轮次', 12, 1, 1, 30
  UNION ALL SELECT 'project_rework_record_create', 'base', 'status', 'select', '返修状态', '返修状态', 12, 1, 1, 40
  UNION ALL SELECT 'project_stock_balance_create', 'base', 'material_id', 'material-select', '物料', '请选择物料', 12, 1, 1, 10
  UNION ALL SELECT 'project_stock_balance_create', 'base', 'project_id', 'project-select', '项目', '请选择项目', 12, 1, 1, 20
  UNION ALL SELECT 'project_stock_balance_create', 'base', 'warehouse_code', 'input', '仓库编码', '请输入仓库编码', 12, 1, 1, 30
  UNION ALL SELECT 'project_stock_balance_create', 'base', 'current_qty', 'number-input', '当前库存', '当前库存', 12, 1, 1, 40
  UNION ALL SELECT 'project_stock_balance_create', 'base', 'available_qty', 'number-input', '可用库存', '可用库存', 12, 1, 1, 50
  UNION ALL SELECT 'project_delivery_signoff_create', 'base', 'signoff_no', 'input', '签收单号', '请输入签收单号', 12, 1, 0, 10
  UNION ALL SELECT 'project_delivery_signoff_create', 'base', 'project_id', 'project-select', '项目', '请选择项目', 12, 1, 0, 20
  UNION ALL SELECT 'project_delivery_signoff_create', 'base', 'outbound_id', 'outbound-select', '出库/送货单', '请选择出库/送货单', 12, 1, 0, 30
  UNION ALL SELECT 'project_delivery_signoff_create', 'base', 'status', 'select', '签收状态', '签收状态', 12, 1, 1, 40
  UNION ALL SELECT 'project_plan_approval_create', 'base', 'plan_no', 'input', '计划审批单号', '请输入计划审批单号', 12, 1, 0, 10
  UNION ALL SELECT 'project_plan_approval_create', 'base', 'project_id', 'project-select', '项目', '请选择项目', 12, 1, 0, 20
  UNION ALL SELECT 'project_plan_approval_create', 'base', 'plan_type', 'input', '计划类型', '请输入计划类型', 12, 1, 0, 30
  UNION ALL SELECT 'project_plan_approval_create', 'base', 'status', 'select', '审批状态', '审批状态', 12, 1, 1, 40
  UNION ALL SELECT 'project_attachment_record_create', 'base', 'object_code', 'input', '业务对象', '请输入业务对象', 12, 1, 1, 10
  UNION ALL SELECT 'project_attachment_record_create', 'base', 'biz_id', 'number-input', '业务 ID', '请输入业务 ID', 12, 1, 1, 20
  UNION ALL SELECT 'project_attachment_record_create', 'base', 'file_url', 'input', '文件地址', '请输入文件地址', 12, 1, 1, 30
  UNION ALL SELECT 'project_operation_log_create', 'base', 'object_code', 'input', '业务对象', '请输入业务对象', 12, 1, 1, 10
  UNION ALL SELECT 'project_operation_log_create', 'base', 'biz_id', 'number-input', '业务 ID', '请输入业务 ID', 12, 1, 1, 20
  UNION ALL SELECT 'project_operation_log_create', 'base', 'action_type', 'select', '操作类型', '操作类型', 12, 1, 1, 30
  UNION ALL SELECT 'project_operation_log_create', 'base', 'operate_time', 'datetime-picker', '操作时间', '操作时间', 12, 1, 1, 40
  UNION ALL SELECT 'project_print_template_create', 'base', 'object_code', 'input', '业务对象', '请输入业务对象', 12, 1, 0, 10
  UNION ALL SELECT 'project_print_template_create', 'base', 'template_code', 'input', '模板编码', '请输入模板编码', 12, 1, 0, 20
  UNION ALL SELECT 'project_print_template_create', 'base', 'template_name', 'input', '模板名称', '请输入模板名称', 12, 1, 0, 30
  UNION ALL SELECT 'project_print_template_create', 'base', 'active_flag', 'switch', '启用状态', '请选择启用状态', 12, 1, 0, 40
) x ON x.`form_code` = f.`form_code` AND x.`group_code` = g.`group_code`
WHERE f.`tenant_id` = 1
  AND NOT EXISTS (
    SELECT 1 FROM `project_form_field_def` ff
    WHERE ff.`form_id` = f.`id`
      AND ff.`field_code` = x.`field_code`
      AND ff.`tenant_id` = 1
  );

UPDATE `project_form_field_def` ff
JOIN `project_form_def` f ON f.`id` = ff.`form_id` AND f.`tenant_id` = ff.`tenant_id`
JOIN `project_form_group_def` g ON g.`id` = ff.`group_id` AND g.`tenant_id` = ff.`tenant_id`
SET ff.`component_type` = 'input', ff.`placeholder` = '请输入计划类型'
WHERE f.`form_code` = 'project_plan_approval_create'
  AND g.`group_code` = 'base'
  AND ff.`field_code` = 'plan_type'
  AND ff.`tenant_id` = 1;

INSERT INTO `project_list_view_def` (`object_code`, `view_code`, `view_name`, `scene`, `owner_type`, `owner_id`, `default_flag`, `filter_config`, `sort_config`, `page_size`, `creator`, `updater`, `deleted`, `tenant_id`) VALUES
('project_technical_prepare', 'project_technical_prepare_list', '技术准备默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'create_time', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_dispatch_history', 'project_dispatch_history_list', '派工历史默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'create_time', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_rework_record', 'project_rework_record_list', '返修记录默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'create_time', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_stock_balance', 'project_stock_balance_list', '库存余额默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'material_id', 'order', 'asc'), 20, 'system', 'system', b'0', 1),
('project_delivery_signoff', 'project_delivery_signoff_list', '客户签收默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'signoff_no', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_plan_approval', 'project_plan_approval_list', '计划审批默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'plan_no', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_attachment_record', 'project_attachment_record_list', '附件记录默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'create_time', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_operation_log', 'project_operation_log_list', '操作日志默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'operate_time', 'order', 'desc'), 20, 'system', 'system', b'0', 1),
('project_print_template', 'project_print_template_list', '打印模板默认列表', 'list', 0, NULL, 1, JSON_OBJECT(), JSON_OBJECT('field', 'template_code', 'order', 'asc'), 20, 'system', 'system', b'0', 1)
ON DUPLICATE KEY UPDATE
  `object_code` = VALUES(`object_code`),
  `view_name` = VALUES(`view_name`),
  `scene` = VALUES(`scene`),
  `owner_type` = VALUES(`owner_type`),
  `owner_id` = VALUES(`owner_id`),
  `default_flag` = VALUES(`default_flag`),
  `filter_config` = VALUES(`filter_config`),
  `sort_config` = VALUES(`sort_config`),
  `page_size` = VALUES(`page_size`),
  `updater` = 'system',
  `update_time` = CURRENT_TIMESTAMP,
  `deleted` = b'0';

INSERT INTO `project_list_column_def` (`view_id`, `field_code`, `title`, `width`, `fixed`, `align`, `visible`, `sortable`, `summary`, `format_config`, `sort_no`, `tenant_id`)
SELECT v.`id`, x.`field_code`, x.`title`, x.`width`, x.`fixed`, x.`align`, 1, x.`sortable`, x.`summary`, JSON_OBJECT(), x.`sort_no`, 1
FROM `project_list_view_def` v
JOIN (
  SELECT 'project_technical_prepare_list' AS `view_code`, 'prepare_no' AS `field_code`, '技术准备单号' AS `title`, 160 AS `width`, 'left' AS `fixed`, 'left' AS `align`, 1 AS `sortable`, 0 AS `summary`, 10 AS `sort_no`
  UNION ALL SELECT 'project_technical_prepare_list', 'project_id', '项目', 180, NULL, 'left', 0, 0, 20
  UNION ALL SELECT 'project_technical_prepare_list', 'status', '技术准备状态', 130, NULL, 'center', 1, 0, 30
  UNION ALL SELECT 'project_dispatch_history_list', 'project_id', '项目', 180, NULL, 'left', 0, 0, 10
  UNION ALL SELECT 'project_dispatch_history_list', 'process_task_id', '工序', 180, NULL, 'left', 0, 0, 20
  UNION ALL SELECT 'project_dispatch_history_list', 'action_type', '派工动作', 130, NULL, 'center', 1, 0, 30
  UNION ALL SELECT 'project_rework_record_list', 'rework_no', '返修单号', 160, 'left', 'left', 1, 0, 10
  UNION ALL SELECT 'project_rework_record_list', 'project_id', '项目', 180, NULL, 'left', 0, 0, 20
  UNION ALL SELECT 'project_rework_record_list', 'round_no', '返修轮次', 100, NULL, 'right', 1, 0, 30
  UNION ALL SELECT 'project_rework_record_list', 'status', '返修状态', 120, NULL, 'center', 1, 0, 40
  UNION ALL SELECT 'project_stock_balance_list', 'material_id', '物料', 180, 'left', 'left', 0, 0, 10
  UNION ALL SELECT 'project_stock_balance_list', 'project_id', '项目', 180, NULL, 'left', 0, 0, 20
  UNION ALL SELECT 'project_stock_balance_list', 'warehouse_code', '仓库编码', 120, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'project_stock_balance_list', 'current_qty', '当前库存', 120, NULL, 'right', 1, 1, 40
  UNION ALL SELECT 'project_stock_balance_list', 'available_qty', '可用库存', 120, NULL, 'right', 1, 1, 50
  UNION ALL SELECT 'project_delivery_signoff_list', 'signoff_no', '签收单号', 160, 'left', 'left', 1, 0, 10
  UNION ALL SELECT 'project_delivery_signoff_list', 'project_id', '项目', 180, NULL, 'left', 0, 0, 20
  UNION ALL SELECT 'project_delivery_signoff_list', 'outbound_id', '出库/送货单', 180, NULL, 'left', 0, 0, 30
  UNION ALL SELECT 'project_delivery_signoff_list', 'status', '签收状态', 120, NULL, 'center', 1, 0, 40
  UNION ALL SELECT 'project_plan_approval_list', 'plan_no', '计划审批单号', 160, 'left', 'left', 1, 0, 10
  UNION ALL SELECT 'project_plan_approval_list', 'project_id', '项目', 180, NULL, 'left', 0, 0, 20
  UNION ALL SELECT 'project_plan_approval_list', 'plan_type', '计划类型', 120, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'project_plan_approval_list', 'status', '审批状态', 120, NULL, 'center', 1, 0, 40
  UNION ALL SELECT 'project_attachment_record_list', 'object_code', '业务对象', 150, 'left', 'left', 1, 0, 10
  UNION ALL SELECT 'project_attachment_record_list', 'biz_id', '业务 ID', 120, NULL, 'right', 1, 0, 20
  UNION ALL SELECT 'project_attachment_record_list', 'file_url', '文件地址', 260, NULL, 'left', 0, 0, 30
  UNION ALL SELECT 'project_operation_log_list', 'object_code', '业务对象', 150, 'left', 'left', 1, 0, 10
  UNION ALL SELECT 'project_operation_log_list', 'biz_id', '业务 ID', 120, NULL, 'right', 1, 0, 20
  UNION ALL SELECT 'project_operation_log_list', 'action_type', '操作类型', 120, NULL, 'center', 1, 0, 30
  UNION ALL SELECT 'project_operation_log_list', 'operate_time', '操作时间', 160, NULL, 'center', 1, 0, 40
  UNION ALL SELECT 'project_print_template_list', 'object_code', '业务对象', 150, 'left', 'left', 1, 0, 10
  UNION ALL SELECT 'project_print_template_list', 'template_code', '模板编码', 160, NULL, 'left', 1, 0, 20
  UNION ALL SELECT 'project_print_template_list', 'template_name', '模板名称', 180, NULL, 'left', 1, 0, 30
  UNION ALL SELECT 'project_print_template_list', 'active_flag', '启用状态', 100, NULL, 'center', 1, 0, 40
) x ON x.`view_code` = v.`view_code`
WHERE v.`tenant_id` = 1
  AND NOT EXISTS (
    SELECT 1 FROM `project_list_column_def` c
    WHERE c.`view_id` = v.`id`
      AND c.`field_code` = x.`field_code`
      AND c.`tenant_id` = 1
  );

-- Reconcile pre-revised nested acceptance metadata. These tables have no natural unique key,
-- so the insert guards above prevent duplicates while these updates replace the superseded layout.
UPDATE `project_form_group_def` g
JOIN `project_form_def` f ON f.`id` = g.`form_id` AND f.`tenant_id` = g.`tenant_id`
SET g.`group_name` = '分批验收信息', g.`icon` = 'ep:checked', g.`sort_no` = 10, g.`deleted` = b'0'
WHERE f.`form_code` = 'project_acceptance_record_create'
  AND g.`group_code` = 'base'
  AND g.`tenant_id` = 1;

UPDATE `project_form_field_def` ff
JOIN `project_form_def` f ON f.`id` = ff.`form_id` AND f.`tenant_id` = ff.`tenant_id`
JOIN `project_form_group_def` g ON g.`id` = ff.`group_id` AND g.`tenant_id` = ff.`tenant_id`
JOIN (
  SELECT 'acceptance_no' AS `field_code`, 'input' AS `component_type`, '验收单号' AS `label`, '请输入验收单号' AS `placeholder`, 1 AS `required`, 0 AS `readonly`, 10 AS `sort_no`
  UNION ALL SELECT 'project_id', 'project-select', '订单/项目', '请选择订单/项目', 1, 0, 20
  UNION ALL SELECT 'status', 'select', '验收状态', '系统计算', 1, 1, 90
  UNION ALL SELECT 'result', 'select', '验收结果', '系统计算', 0, 1, 100
) x ON x.`field_code` = ff.`field_code`
SET ff.`component_type` = x.`component_type`, ff.`label` = x.`label`,
    ff.`placeholder` = x.`placeholder`, ff.`span` = 12, ff.`required` = x.`required`,
    ff.`readonly` = x.`readonly`, ff.`sort_no` = x.`sort_no`, ff.`deleted` = b'0'
WHERE f.`form_code` = 'project_acceptance_record_create'
  AND g.`group_code` = 'base'
  AND ff.`tenant_id` = 1;

UPDATE `project_list_column_def` c
JOIN `project_list_view_def` v ON v.`id` = c.`view_id` AND v.`tenant_id` = c.`tenant_id`
JOIN (
  SELECT 'acceptance_no' AS `field_code`, '验收单号' AS `title`, 160 AS `width`, 'left' AS `fixed`, 'left' AS `align`, 1 AS `sortable`, 10 AS `sort_no`
  UNION ALL SELECT 'project_id', '订单/项目', 180, NULL, 'left', 0, 20
  UNION ALL SELECT 'status', '验收状态', 110, NULL, 'center', 1, 70
  UNION ALL SELECT 'result', '验收结果', 110, NULL, 'center', 1, 80
) x ON x.`field_code` = c.`field_code`
SET c.`title` = x.`title`, c.`width` = x.`width`, c.`fixed` = x.`fixed`,
    c.`align` = x.`align`, c.`visible` = 1, c.`sortable` = x.`sortable`,
    c.`summary` = 0, c.`sort_no` = x.`sort_no`, c.`deleted` = b'0'
WHERE v.`view_code` = 'project_acceptance_record_list'
  AND c.`tenant_id` = 1;

-- Project outsourcing seed start.
-- New rows are inserted only when absent. Existing and soft-deleted runtime rows are preserved.
DROP PROCEDURE IF EXISTS `project_outsourcing_seed_guard`;
DELIMITER $$
CREATE PROCEDURE `project_outsourcing_seed_guard`()
BEGIN
  IF EXISTS (
    SELECT 1
    FROM (
      SELECT 7950 AS `id`, '外协管理' AS `name`, '' AS `permission`, 1 AS `type`, 7800 AS `parent_id`, 'outsourcing' AS `path`, NULL AS `component`
      UNION ALL SELECT 7951, '外协供应商', 'project:outsourcing-vendor:query', 2, 7950, 'vendor', 'project/outsourcing/vendor/index'
      UNION ALL SELECT 7952, '外协供应商新增', 'project:outsourcing-vendor:create', 3, 7951, '', NULL
      UNION ALL SELECT 7953, '外协供应商修改', 'project:outsourcing-vendor:update', 3, 7951, '', NULL
      UNION ALL SELECT 7954, '外协供应商删除', 'project:outsourcing-vendor:delete', 3, 7951, '', NULL
      UNION ALL SELECT 7955, '外协订单', 'project:outsourcing-order:query', 2, 7950, 'order', 'project/outsourcing/order/index'
      UNION ALL SELECT 7956, '外协订单新增', 'project:outsourcing-order:create', 3, 7955, '', NULL
      UNION ALL SELECT 7957, '外协订单修改', 'project:outsourcing-order:update', 3, 7955, '', NULL
      UNION ALL SELECT 7958, '外协订单删除', 'project:outsourcing-order:delete', 3, 7955, '', NULL
      UNION ALL SELECT 7959, '外协订单发布', 'project:outsourcing-order:release', 3, 7955, '', NULL
      UNION ALL SELECT 7960, '外协订单取消', 'project:outsourcing-order:cancel', 3, 7955, '', NULL
      UNION ALL SELECT 7961, '外协发料', 'project:outsourcing-issue:query', 2, 7950, 'issue', 'project/outsourcing/issue/index'
      UNION ALL SELECT 7962, '外协发料新增', 'project:outsourcing-issue:create', 3, 7961, '', NULL
      UNION ALL SELECT 7963, '外协发料修改', 'project:outsourcing-issue:update', 3, 7961, '', NULL
      UNION ALL SELECT 7964, '外协发料删除', 'project:outsourcing-issue:delete', 3, 7961, '', NULL
      UNION ALL SELECT 7965, '外协发料确认', 'project:outsourcing-issue:confirm', 3, 7961, '', NULL
      UNION ALL SELECT 7966, '外协发料反冲', 'project:outsourcing-issue:reverse', 3, 7961, '', NULL
      UNION ALL SELECT 7967, '外协收货', 'project:outsourcing-receipt:query', 2, 7950, 'receipt', 'project/outsourcing/receipt/index'
      UNION ALL SELECT 7968, '外协收货新增', 'project:outsourcing-receipt:create', 3, 7967, '', NULL
      UNION ALL SELECT 7969, '外协收货修改', 'project:outsourcing-receipt:update', 3, 7967, '', NULL
      UNION ALL SELECT 7970, '外协收货删除', 'project:outsourcing-receipt:delete', 3, 7967, '', NULL
      UNION ALL SELECT 7971, '外协收货确认', 'project:outsourcing-receipt:confirm', 3, 7967, '', NULL
      UNION ALL SELECT 7972, '外协收货反冲', 'project:outsourcing-receipt:reverse', 3, 7967, '', NULL
      UNION ALL SELECT 7973, '外协对账', 'project:outsourcing-reconciliation:query', 2, 7950, 'reconciliation', 'project/outsourcing/reconciliation/index'
      UNION ALL SELECT 7974, '外协对账新增', 'project:outsourcing-reconciliation:create', 3, 7973, '', NULL
      UNION ALL SELECT 7975, '外协对账修改', 'project:outsourcing-reconciliation:update', 3, 7973, '', NULL
      UNION ALL SELECT 7976, '外协对账删除', 'project:outsourcing-reconciliation:delete', 3, 7973, '', NULL
      UNION ALL SELECT 7977, '外协对账确认', 'project:outsourcing-reconciliation:confirm', 3, 7973, '', NULL
      UNION ALL SELECT 7978, '外协对账反冲', 'project:outsourcing-reconciliation:reverse', 3, 7973, '', NULL
    ) x
    JOIN `system_menu` m
      ON m.`id` = x.`id`
      OR (x.`permission` <> '' AND m.`permission` = x.`permission`)
    WHERE m.`id` <> x.`id`
       OR NOT (m.`name` <=> x.`name`)
       OR NOT (m.`permission` <=> x.`permission`)
       OR NOT (m.`type` <=> x.`type`)
       OR NOT (m.`parent_id` <=> x.`parent_id`)
       OR NOT (m.`path` <=> x.`path`)
       OR NOT (m.`component` <=> x.`component`)
  ) THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = 'outsourcing_menu_identity_conflict';
  END IF;
END$$
DELIMITER ;
CALL `project_outsourcing_seed_guard`();
DROP PROCEDURE IF EXISTS `project_outsourcing_seed_guard`;

INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`, `deleted`)
SELECT x.`id`, x.`name`, x.`permission`, x.`type`, x.`sort`, x.`parent_id`, x.`path`, x.`icon`,
       x.`component`, x.`component_name`, 0, b'1', b'1', x.`always_show`, 'system', 'system', b'0'
FROM (
  SELECT 7950 AS `id`, '外协管理' AS `name`, '' AS `permission`, 1 AS `type`, 76 AS `sort`, 7800 AS `parent_id`, 'outsourcing' AS `path`, 'ep:office-building' AS `icon`, NULL AS `component`, NULL AS `component_name`, b'1' AS `always_show`
  UNION ALL SELECT 7951, '外协供应商', 'project:outsourcing-vendor:query', 2, 10, 7950, 'vendor', 'ep:office-building', 'project/outsourcing/vendor/index', 'ProjectOutsourcingVendor', b'1'
  UNION ALL SELECT 7952, '外协供应商新增', 'project:outsourcing-vendor:create', 3, 10, 7951, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7953, '外协供应商修改', 'project:outsourcing-vendor:update', 3, 20, 7951, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7954, '外协供应商删除', 'project:outsourcing-vendor:delete', 3, 30, 7951, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7955, '外协订单', 'project:outsourcing-order:query', 2, 20, 7950, 'order', 'ep:document', 'project/outsourcing/order/index', 'ProjectOutsourcingOrder', b'1'
  UNION ALL SELECT 7956, '外协订单新增', 'project:outsourcing-order:create', 3, 10, 7955, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7957, '外协订单修改', 'project:outsourcing-order:update', 3, 20, 7955, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7958, '外协订单删除', 'project:outsourcing-order:delete', 3, 30, 7955, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7959, '外协订单发布', 'project:outsourcing-order:release', 3, 40, 7955, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7960, '外协订单取消', 'project:outsourcing-order:cancel', 3, 50, 7955, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7961, '外协发料', 'project:outsourcing-issue:query', 2, 30, 7950, 'issue', 'ep:upload', 'project/outsourcing/issue/index', 'ProjectOutsourcingIssue', b'1'
  UNION ALL SELECT 7962, '外协发料新增', 'project:outsourcing-issue:create', 3, 10, 7961, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7963, '外协发料修改', 'project:outsourcing-issue:update', 3, 20, 7961, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7964, '外协发料删除', 'project:outsourcing-issue:delete', 3, 30, 7961, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7965, '外协发料确认', 'project:outsourcing-issue:confirm', 3, 40, 7961, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7966, '外协发料反冲', 'project:outsourcing-issue:reverse', 3, 50, 7961, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7967, '外协收货', 'project:outsourcing-receipt:query', 2, 40, 7950, 'receipt', 'ep:download', 'project/outsourcing/receipt/index', 'ProjectOutsourcingReceipt', b'1'
  UNION ALL SELECT 7968, '外协收货新增', 'project:outsourcing-receipt:create', 3, 10, 7967, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7969, '外协收货修改', 'project:outsourcing-receipt:update', 3, 20, 7967, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7970, '外协收货删除', 'project:outsourcing-receipt:delete', 3, 30, 7967, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7971, '外协收货确认', 'project:outsourcing-receipt:confirm', 3, 40, 7967, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7972, '外协收货反冲', 'project:outsourcing-receipt:reverse', 3, 50, 7967, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7973, '外协对账', 'project:outsourcing-reconciliation:query', 2, 50, 7950, 'reconciliation', 'ep:money', 'project/outsourcing/reconciliation/index', 'ProjectOutsourcingReconciliation', b'1'
  UNION ALL SELECT 7974, '外协对账新增', 'project:outsourcing-reconciliation:create', 3, 10, 7973, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7975, '外协对账修改', 'project:outsourcing-reconciliation:update', 3, 20, 7973, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7976, '外协对账删除', 'project:outsourcing-reconciliation:delete', 3, 30, 7973, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7977, '外协对账确认', 'project:outsourcing-reconciliation:confirm', 3, 40, 7973, '', '', NULL, NULL, b'1'
  UNION ALL SELECT 7978, '外协对账反冲', 'project:outsourcing-reconciliation:reverse', 3, 50, 7973, '', '', NULL, NULL, b'1'
) x
WHERE NOT EXISTS (
  SELECT 1 FROM `system_menu` m
  WHERE m.`id` = x.`id`
     OR (x.`permission` <> '' AND m.`permission` = x.`permission`)
);

INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', 1
FROM (
  SELECT 'project_purchase' AS `role_code`
  UNION ALL SELECT 'project_prod_admin'
  UNION ALL SELECT 'project_finance'
  UNION ALL SELECT 'project_leader'
) x
JOIN `system_role` r
  ON r.`code` = x.`role_code` AND r.`tenant_id` = 1 AND r.`deleted` = b'0'
JOIN `system_menu` m
  ON m.`id` = 7950
 AND m.`name` = '外协管理'
 AND m.`permission` = ''
 AND m.`type` = 1
 AND m.`parent_id` = 7800
 AND m.`path` = 'outsourcing'
 AND m.`deleted` = b'0'
WHERE NOT EXISTS (
  SELECT 1 FROM `system_role_menu` rm
  WHERE rm.`role_id` = r.`id`
    AND rm.`menu_id` = m.`id`
    AND rm.`tenant_id` = 1
);

INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', 1
FROM (
  SELECT 'project_purchase' AS `role_code`, 'project:outsourcing-vendor:query' AS `permission_code`
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-vendor:create'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-vendor:update'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-vendor:delete'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-order:query'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-order:create'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-order:update'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-order:delete'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-issue:query'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-issue:create'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-issue:update'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-issue:delete'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-receipt:query'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-receipt:create'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-receipt:update'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-receipt:delete'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-reconciliation:query'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-reconciliation:create'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-reconciliation:update'
  UNION ALL SELECT 'project_purchase', 'project:outsourcing-reconciliation:delete'
  UNION ALL SELECT 'project_prod_admin', 'project:outsourcing-issue:query'
  UNION ALL SELECT 'project_prod_admin', 'project:outsourcing-issue:confirm'
  UNION ALL SELECT 'project_prod_admin', 'project:outsourcing-issue:reverse'
  UNION ALL SELECT 'project_prod_admin', 'project:outsourcing-receipt:query'
  UNION ALL SELECT 'project_prod_admin', 'project:outsourcing-receipt:confirm'
  UNION ALL SELECT 'project_prod_admin', 'project:outsourcing-receipt:reverse'
  UNION ALL SELECT 'project_finance', 'project:outsourcing-reconciliation:query'
  UNION ALL SELECT 'project_finance', 'project:outsourcing-reconciliation:confirm'
  UNION ALL SELECT 'project_finance', 'project:outsourcing-reconciliation:reverse'
  UNION ALL SELECT 'project_leader', 'project:outsourcing-order:query'
  UNION ALL SELECT 'project_leader', 'project:outsourcing-order:release'
  UNION ALL SELECT 'project_leader', 'project:outsourcing-order:cancel'
  UNION ALL SELECT 'project_purchase', 'project:attachment:create'
  UNION ALL SELECT 'project_purchase', 'project:attachment:delete'
  UNION ALL SELECT 'project_purchase', 'project:print-template:query'
  UNION ALL SELECT 'project_finance', 'project:print-template:query'
) x
JOIN `system_role` r
  ON r.`code` = x.`role_code` AND r.`tenant_id` = 1 AND r.`deleted` = b'0'
JOIN `system_menu` m
  ON m.`permission` = x.`permission_code` AND m.`deleted` = b'0'
WHERE NOT EXISTS (
  SELECT 1 FROM `system_role_menu` rm
  WHERE rm.`role_id` = r.`id`
    AND rm.`menu_id` = m.`id`
    AND rm.`tenant_id` = 1
);

UPDATE `system_role_menu` rm
JOIN `system_role` r ON r.`id` = rm.`role_id` AND r.`tenant_id` = 1
JOIN `system_menu` m ON m.`id` = rm.`menu_id`
JOIN (
  SELECT 'project_purchase' AS `role_code`, 'project:attachment:create' AS `permission_code`
  UNION ALL SELECT 'project_purchase', 'project:attachment:delete'
) x ON x.`role_code` = r.`code` AND x.`permission_code` = m.`permission`
SET rm.`deleted` = b'0',
    rm.`updater` = 'system',
    rm.`update_time` = CURRENT_TIMESTAMP
WHERE rm.`tenant_id` = 1;

INSERT INTO `project_form_def` (`object_code`, `form_code`, `form_name`, `scene`, `version`, `active_flag`, `layout_config`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT x.`object_code`, x.`form_code`, x.`form_name`, 'create', 1, 1,
       JSON_OBJECT('columns', 2, 'labelWidth', 120), 'system', 'system', b'0', 1
FROM (
  SELECT 'project_outsourcing_vendor' AS `object_code`, 'project_outsourcing_vendor_create' AS `form_code`, '外协供应商表单' AS `form_name`
  UNION ALL SELECT 'project_outsourcing_order', 'project_outsourcing_order_create', '外协订单表单'
  UNION ALL SELECT 'project_outsourcing_issue', 'project_outsourcing_issue_create', '外协发料表单'
  UNION ALL SELECT 'project_outsourcing_receipt', 'project_outsourcing_receipt_create', '外协收货表单'
  UNION ALL SELECT 'project_outsourcing_reconciliation', 'project_outsourcing_reconciliation_create', '外协对账表单'
) x
WHERE NOT EXISTS (
  SELECT 1 FROM `project_form_def` f
  WHERE f.`form_code` = x.`form_code` AND f.`tenant_id` = 1
);

INSERT INTO `project_form_group_def` (`form_id`, `group_code`, `group_name`, `icon`, `collapsible`, `default_expand`, `sort_no`, `tenant_id`)
SELECT f.`id`, 'base', x.`group_name`, x.`icon`, 1, 1, 10, 1
FROM `project_form_def` f
JOIN (
  SELECT 'project_outsourcing_vendor_create' AS `form_code`, '供应商信息' AS `group_name`, 'ep:office-building' AS `icon`
  UNION ALL SELECT 'project_outsourcing_order_create', '外协订单信息', 'ep:document'
  UNION ALL SELECT 'project_outsourcing_issue_create', '外协发料信息', 'ep:upload'
  UNION ALL SELECT 'project_outsourcing_receipt_create', '外协收货信息', 'ep:download'
  UNION ALL SELECT 'project_outsourcing_reconciliation_create', '外协对账信息', 'ep:money'
) x ON x.`form_code` = f.`form_code`
WHERE f.`tenant_id` = 1 AND f.`deleted` = b'0'
  AND NOT EXISTS (
    SELECT 1 FROM `project_form_group_def` g
    WHERE g.`form_id` = f.`id` AND g.`group_code` = 'base' AND g.`tenant_id` = 1
  );

INSERT INTO `project_form_field_def` (`form_id`, `group_id`, `field_code`, `component_type`, `label`, `placeholder`, `span`, `required`, `readonly`, `hidden`, `visible_rule`, `linkage_rule`, `component_props`, `sort_no`, `tenant_id`)
SELECT f.`id`, g.`id`, x.`field_code`, x.`component_type`, x.`label`, x.`placeholder`, 12,
       x.`required`, x.`readonly`, 0, NULL, NULL, JSON_OBJECT(), x.`sort_no`, 1
FROM `project_form_def` f
JOIN `project_form_group_def` g
  ON g.`form_id` = f.`id` AND g.`group_code` = 'base' AND g.`tenant_id` = 1
JOIN (
  SELECT 'project_outsourcing_vendor_create' AS `form_code`, 'base' AS `group_code`, 'vendor_code' AS `field_code`, 'input' AS `component_type`, '供应商编码' AS `label`, '请输入供应商编码' AS `placeholder`, 1 AS `required`, 0 AS `readonly`, 10 AS `sort_no`
  UNION ALL SELECT 'project_outsourcing_vendor_create', 'base', 'vendor_name', 'input', '供应商名称', '请输入供应商名称', 1, 0, 20
  UNION ALL SELECT 'project_outsourcing_vendor_create', 'base', 'status', 'select', '状态', '系统维护', 1, 1, 30
  UNION ALL SELECT 'project_outsourcing_vendor_create', 'base', 'contact_name', 'input', '联系人', '请输入联系人', 0, 0, 40
  UNION ALL SELECT 'project_outsourcing_vendor_create', 'base', 'contact_phone', 'input', '联系电话', '请输入联系电话', 0, 0, 50
  UNION ALL SELECT 'project_outsourcing_vendor_create', 'base', 'tax_number', 'input', '纳税人识别号', '请输入纳税人识别号', 0, 0, 60
  UNION ALL SELECT 'project_outsourcing_vendor_create', 'base', 'default_tax_rate', 'number-input', '默认税率', '请输入默认税率', 1, 0, 70
  UNION ALL SELECT 'project_outsourcing_vendor_create', 'base', 'remark', 'textarea', '备注', '请输入备注', 0, 0, 80
  UNION ALL SELECT 'project_outsourcing_order_create', 'base', 'order_no', 'input', '外协单号', '请输入外协单号', 1, 0, 10
  UNION ALL SELECT 'project_outsourcing_order_create', 'base', 'project_id', 'project-select', '项目', '请选择项目', 1, 0, 20
  UNION ALL SELECT 'project_outsourcing_order_create', 'base', 'plan_approval_id', 'number-input', '计划审批', '请选择已批准计划', 1, 0, 30
  UNION ALL SELECT 'project_outsourcing_order_create', 'base', 'vendor_id', 'number-input', '外协供应商', '请选择外协供应商', 1, 0, 40
  UNION ALL SELECT 'project_outsourcing_order_create', 'base', 'order_type', 'select', '外协类型', '请选择外协类型', 1, 0, 50
  UNION ALL SELECT 'project_outsourcing_order_create', 'base', 'planned_start_date', 'date-picker', '计划开始日期', '请选择计划开始日期', 0, 0, 60
  UNION ALL SELECT 'project_outsourcing_order_create', 'base', 'planned_end_date', 'date-picker', '计划结束日期', '请选择计划结束日期', 0, 0, 70
  UNION ALL SELECT 'project_outsourcing_order_create', 'base', 'status', 'select', '状态', '系统维护', 1, 1, 80
  UNION ALL SELECT 'project_outsourcing_order_create', 'base', 'remark', 'textarea', '备注', '请输入备注', 0, 0, 90
  UNION ALL SELECT 'project_outsourcing_issue_create', 'base', 'issue_no', 'input', '发料单号', '请输入发料单号', 1, 0, 10
  UNION ALL SELECT 'project_outsourcing_issue_create', 'base', 'order_id', 'number-input', '外协订单', '请选择外协订单', 1, 0, 20
  UNION ALL SELECT 'project_outsourcing_issue_create', 'base', 'project_id', 'project-select', '项目', '随外协订单带入', 1, 1, 30
  UNION ALL SELECT 'project_outsourcing_issue_create', 'base', 'status', 'select', '状态', '系统维护', 1, 1, 40
  UNION ALL SELECT 'project_outsourcing_issue_create', 'base', 'remark', 'textarea', '备注', '请输入备注', 1, 0, 50
  UNION ALL SELECT 'project_outsourcing_receipt_create', 'base', 'receipt_no', 'input', '收货单号', '请输入收货单号', 1, 0, 10
  UNION ALL SELECT 'project_outsourcing_receipt_create', 'base', 'order_id', 'number-input', '外协订单', '请选择外协订单', 1, 0, 20
  UNION ALL SELECT 'project_outsourcing_receipt_create', 'base', 'project_id', 'project-select', '项目', '随外协订单带入', 1, 1, 30
  UNION ALL SELECT 'project_outsourcing_receipt_create', 'base', 'status', 'select', '状态', '系统维护', 1, 1, 40
  UNION ALL SELECT 'project_outsourcing_receipt_create', 'base', 'remark', 'textarea', '备注', '请输入备注', 1, 0, 50
  UNION ALL SELECT 'project_outsourcing_reconciliation_create', 'base', 'reconciliation_no', 'input', '对账单号', '请输入对账单号', 1, 0, 10
  UNION ALL SELECT 'project_outsourcing_reconciliation_create', 'base', 'order_id', 'number-input', '外协订单', '请选择外协订单', 1, 0, 20
  UNION ALL SELECT 'project_outsourcing_reconciliation_create', 'base', 'project_id', 'project-select', '项目', '随外协订单带入', 1, 1, 30
  UNION ALL SELECT 'project_outsourcing_reconciliation_create', 'base', 'service_gross_amount', 'number-input', '服务含税金额', '系统计算', 1, 1, 40
  UNION ALL SELECT 'project_outsourcing_reconciliation_create', 'base', 'service_tax_amount', 'number-input', '服务税额', '系统计算', 1, 1, 50
  UNION ALL SELECT 'project_outsourcing_reconciliation_create', 'base', 'company_loss_cost', 'number-input', '公司承担损耗成本', '系统计算', 1, 1, 60
  UNION ALL SELECT 'project_outsourcing_reconciliation_create', 'base', 'vendor_loss_deduction', 'number-input', '供应商损耗扣款', '系统计算', 1, 1, 70
  UNION ALL SELECT 'project_outsourcing_reconciliation_create', 'base', 'adjustment_amount', 'number-input', '调整金额', '请输入调整金额', 0, 0, 80
  UNION ALL SELECT 'project_outsourcing_reconciliation_create', 'base', 'payable_amount', 'number-input', '应付金额', '系统计算', 1, 1, 90
  UNION ALL SELECT 'project_outsourcing_reconciliation_create', 'base', 'status', 'select', '状态', '系统维护', 1, 1, 100
  UNION ALL SELECT 'project_outsourcing_reconciliation_create', 'base', 'remark', 'textarea', '备注', '请输入备注', 1, 0, 110
) x ON x.`form_code` = f.`form_code` AND x.`group_code` = g.`group_code`
WHERE f.`tenant_id` = 1 AND f.`deleted` = b'0'
  AND NOT EXISTS (
    SELECT 1 FROM `project_form_field_def` ff
    WHERE ff.`form_id` = f.`id` AND ff.`field_code` = x.`field_code` AND ff.`tenant_id` = 1
  );

INSERT INTO `project_list_view_def` (`object_code`, `view_code`, `view_name`, `scene`, `owner_type`, `owner_id`, `default_flag`, `filter_config`, `sort_config`, `page_size`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT x.`object_code`, x.`view_code`, x.`view_name`, 'list', 0, NULL, 1, JSON_OBJECT(),
       JSON_OBJECT('field', 'create_time', 'order', 'desc'), 20, 'system', 'system', b'0', 1
FROM (
  SELECT 'project_outsourcing_vendor' AS `object_code`, 'project_outsourcing_vendor_list' AS `view_code`, '外协供应商默认列表' AS `view_name`
  UNION ALL SELECT 'project_outsourcing_order', 'project_outsourcing_order_list', '外协订单默认列表'
  UNION ALL SELECT 'project_outsourcing_issue', 'project_outsourcing_issue_list', '外协发料默认列表'
  UNION ALL SELECT 'project_outsourcing_receipt', 'project_outsourcing_receipt_list', '外协收货默认列表'
  UNION ALL SELECT 'project_outsourcing_reconciliation', 'project_outsourcing_reconciliation_list', '外协对账默认列表'
) x
WHERE NOT EXISTS (
  SELECT 1 FROM `project_list_view_def` v
  WHERE v.`view_code` = x.`view_code` AND v.`tenant_id` = 1
);

INSERT INTO `project_list_column_def` (`view_id`, `field_code`, `title`, `width`, `fixed`, `align`, `visible`, `sortable`, `summary`, `format_config`, `sort_no`, `tenant_id`)
SELECT v.`id`, x.`field_code`, x.`title`, x.`width`, x.`fixed`, x.`align`, 1, x.`sortable`, 0,
       JSON_OBJECT(), x.`sort_no`, 1
FROM `project_list_view_def` v
JOIN (
  SELECT 'project_outsourcing_vendor_list' AS `view_code`, 'vendor_code' AS `field_code`, '供应商编码' AS `title`, 150 AS `width`, 'left' AS `fixed`, 'left' AS `align`, 1 AS `sortable`, 10 AS `sort_no`
  UNION ALL SELECT 'project_outsourcing_vendor_list', 'vendor_name', '供应商名称', 200, NULL, 'left', 1, 20
  UNION ALL SELECT 'project_outsourcing_vendor_list', 'status', '状态', 100, NULL, 'center', 1, 30
  UNION ALL SELECT 'project_outsourcing_vendor_list', 'contact_name', '联系人', 120, NULL, 'left', 0, 40
  UNION ALL SELECT 'project_outsourcing_vendor_list', 'contact_phone', '联系电话', 150, NULL, 'left', 0, 50
  UNION ALL SELECT 'project_outsourcing_vendor_list', 'default_tax_rate', '默认税率', 110, NULL, 'right', 1, 60
  UNION ALL SELECT 'project_outsourcing_order_list', 'order_no', '外协单号', 160, 'left', 'left', 1, 10
  UNION ALL SELECT 'project_outsourcing_order_list', 'project_id', '项目', 160, NULL, 'right', 0, 20
  UNION ALL SELECT 'project_outsourcing_order_list', 'vendor_name_snapshot', '外协供应商', 200, NULL, 'left', 1, 30
  UNION ALL SELECT 'project_outsourcing_order_list', 'order_type', '外协类型', 110, NULL, 'center', 1, 40
  UNION ALL SELECT 'project_outsourcing_order_list', 'planned_start_date', '计划开始日期', 120, NULL, 'center', 1, 50
  UNION ALL SELECT 'project_outsourcing_order_list', 'planned_end_date', '计划结束日期', 120, NULL, 'center', 1, 60
  UNION ALL SELECT 'project_outsourcing_order_list', 'status', '状态', 110, NULL, 'center', 1, 70
  UNION ALL SELECT 'project_outsourcing_issue_list', 'issue_no', '发料单号', 160, 'left', 'left', 1, 10
  UNION ALL SELECT 'project_outsourcing_issue_list', 'order_id', '外协订单', 140, NULL, 'right', 0, 20
  UNION ALL SELECT 'project_outsourcing_issue_list', 'project_id', '项目', 140, NULL, 'right', 0, 30
  UNION ALL SELECT 'project_outsourcing_issue_list', 'status', '状态', 110, NULL, 'center', 1, 40
  UNION ALL SELECT 'project_outsourcing_issue_list', 'confirmed_at', '确认时间', 160, NULL, 'center', 1, 50
  UNION ALL SELECT 'project_outsourcing_issue_list', 'reversed_at', '反冲时间', 160, NULL, 'center', 1, 60
  UNION ALL SELECT 'project_outsourcing_receipt_list', 'receipt_no', '收货单号', 160, 'left', 'left', 1, 10
  UNION ALL SELECT 'project_outsourcing_receipt_list', 'order_id', '外协订单', 140, NULL, 'right', 0, 20
  UNION ALL SELECT 'project_outsourcing_receipt_list', 'project_id', '项目', 140, NULL, 'right', 0, 30
  UNION ALL SELECT 'project_outsourcing_receipt_list', 'status', '状态', 110, NULL, 'center', 1, 40
  UNION ALL SELECT 'project_outsourcing_receipt_list', 'confirmed_at', '确认时间', 160, NULL, 'center', 1, 50
  UNION ALL SELECT 'project_outsourcing_receipt_list', 'reversed_at', '反冲时间', 160, NULL, 'center', 1, 60
  UNION ALL SELECT 'project_outsourcing_reconciliation_list', 'reconciliation_no', '对账单号', 170, 'left', 'left', 1, 10
  UNION ALL SELECT 'project_outsourcing_reconciliation_list', 'order_id', '外协订单', 140, NULL, 'right', 0, 20
  UNION ALL SELECT 'project_outsourcing_reconciliation_list', 'project_id', '项目', 140, NULL, 'right', 0, 30
  UNION ALL SELECT 'project_outsourcing_reconciliation_list', 'service_gross_amount', '服务含税金额', 130, NULL, 'right', 1, 40
  UNION ALL SELECT 'project_outsourcing_reconciliation_list', 'vendor_loss_deduction', '供应商损耗扣款', 140, NULL, 'right', 1, 50
  UNION ALL SELECT 'project_outsourcing_reconciliation_list', 'adjustment_amount', '调整金额', 120, NULL, 'right', 1, 60
  UNION ALL SELECT 'project_outsourcing_reconciliation_list', 'payable_amount', '应付金额', 120, NULL, 'right', 1, 70
  UNION ALL SELECT 'project_outsourcing_reconciliation_list', 'status', '状态', 110, NULL, 'center', 1, 80
) x ON x.`view_code` = v.`view_code`
WHERE v.`tenant_id` = 1 AND v.`deleted` = b'0'
  AND NOT EXISTS (
    SELECT 1 FROM `project_list_column_def` c
    WHERE c.`view_id` = v.`id` AND c.`field_code` = x.`field_code` AND c.`tenant_id` = 1
  );

-- Keep the PC work-report update permission available to the same project roles
-- as the existing work-report create permission.
INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', r.`tenant_id`
FROM `system_role` r
JOIN `system_menu` m ON m.`permission` = 'project:work-report:update' AND m.`deleted` = b'0'
WHERE r.`tenant_id` = 1
  AND r.`deleted` = b'0'
  AND r.`code` IN ('project_leader', 'project_prod_admin', 'project_dispatcher',
                   'project_workshop_manager', 'project_workshop_stat', 'tenant_admin')
  AND NOT EXISTS (
      SELECT 1
      FROM `system_role_menu` rm
      WHERE rm.`role_id` = r.`id`
        AND rm.`menu_id` = m.`id`
        AND rm.`tenant_id` = r.`tenant_id`
  );
-- Project outsourcing seed end.

INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', r.`tenant_id`
FROM `system_role` r
JOIN `system_menu` m ON m.`permission` IN (
  'project:acceptance-application:query',
  'project:acceptance-application:create',
  'project:acceptance-application:update'
) AND m.`deleted` = b'0'
WHERE r.`tenant_id` = 1 AND r.`deleted` = b'0'
  AND r.`code` IN ('project_leader', 'project_prod_admin', 'project_dispatcher',
                   'project_workshop_manager', 'project_workshop_stat', 'tenant_admin')
  AND NOT EXISTS (
      SELECT 1 FROM `system_role_menu` rm
      WHERE rm.`role_id` = r.`id` AND rm.`menu_id` = m.`id` AND rm.`tenant_id` = r.`tenant_id`
  );

-- Warranty permissions follow the existing project role boundary.
INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', r.`tenant_id`
FROM `system_role` r
JOIN `system_menu` m ON m.`permission` IN (
  'project:warranty:query',
  'project:warranty:create',
  'project:warranty:update'
) AND m.`deleted` = b'0'
WHERE r.`tenant_id` = 1 AND r.`deleted` = b'0'
  AND r.`code` IN ('project_leader', 'project_prod_admin', 'project_dispatcher',
                   'project_workshop_manager', 'project_workshop_stat', 'tenant_admin')
  AND NOT EXISTS (
      SELECT 1 FROM `system_role_menu` rm
      WHERE rm.`role_id` = r.`id` AND rm.`menu_id` = m.`id` AND rm.`tenant_id` = r.`tenant_id`
  );

UPDATE `system_role_menu` rm
JOIN `system_role` r ON r.`id` = rm.`role_id`
JOIN `system_menu` m ON m.`id` = rm.`menu_id`
SET rm.`deleted` = b'0',
    rm.`updater` = 'system',
    rm.`update_time` = CURRENT_TIMESTAMP
WHERE rm.`tenant_id` = 1
  AND r.`tenant_id` = 1 AND r.`deleted` = b'0'
  AND r.`code` IN ('project_leader', 'project_prod_admin', 'project_dispatcher',
                   'project_workshop_manager', 'project_workshop_stat', 'tenant_admin')
  AND m.`permission` IN (
    'project:warranty:query',
    'project:warranty:create',
    'project:warranty:update'
  )
  AND m.`deleted` = b'0';

-- Existing tenant administrators must stay aligned with their tenant package.
-- New menus can be added to a package after a tenant was created; restore any
-- matching soft-deleted bindings first, then add bindings that never existed.
UPDATE `system_role_menu` rm
JOIN `system_role` r ON r.`id` = rm.`role_id`
JOIN `system_tenant` t ON t.`id` = r.`tenant_id` AND t.`deleted` = b'0'
JOIN `system_tenant_package` tp ON tp.`id` = t.`package_id` AND tp.`deleted` = b'0'
JOIN `system_menu` m ON m.`id` = rm.`menu_id` AND m.`deleted` = b'0'
SET rm.`deleted` = b'0',
    rm.`updater` = 'system',
    rm.`update_time` = CURRENT_TIMESTAMP
WHERE r.`code` = 'tenant_admin'
  AND r.`deleted` = b'0'
  AND JSON_CONTAINS(tp.`menu_ids`, CAST(m.`id` AS JSON));

INSERT INTO `system_role_menu` (`role_id`, `menu_id`, `creator`, `updater`, `deleted`, `tenant_id`)
SELECT r.`id`, m.`id`, 'system', 'system', b'0', r.`tenant_id`
FROM `system_role` r
JOIN `system_tenant` t ON t.`id` = r.`tenant_id` AND t.`deleted` = b'0'
JOIN `system_tenant_package` tp ON tp.`id` = t.`package_id` AND tp.`deleted` = b'0'
JOIN `system_menu` m ON m.`deleted` = b'0'
  AND JSON_CONTAINS(tp.`menu_ids`, CAST(m.`id` AS JSON))
WHERE r.`code` = 'tenant_admin'
  AND r.`deleted` = b'0'
  AND NOT EXISTS (
    SELECT 1
    FROM `system_role_menu` rm
    WHERE rm.`role_id` = r.`id`
      AND rm.`menu_id` = m.`id`
  );
