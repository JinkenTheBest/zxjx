-- PH2-036 C1：只新增独立数量冲销申请表，不修改原单、库存或旧业务数据。
-- 本脚本不配置审批节点、不授予权限。共享库执行须在备份及脚本审核后单独授权。
-- 独立对象 project_inbound_reversal 的 enable_process/default_process_key 由实际审批配置办理；
-- 本迁移不插入对象配置数据，缺配置时提交明确拒绝，其他业务流程不受影响。
CREATE TABLE IF NOT EXISTS project_inbound_reversal (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '每次冲销申请ID',
  source_type VARCHAR(64) NOT NULL COMMENT '原业务类型，沿用既有业务常量',
  source_document_id BIGINT NOT NULL COMMENT '原入库单ID',
  source_no VARCHAR(100) NOT NULL COMMENT '原入库单号快照',
  warehouse_id BIGINT NOT NULL COMMENT '实际仓库ID',
  project_id BIGINT NULL COMMENT '原单项目ID',
  request_key VARCHAR(100) COLLATE utf8mb4_bin NOT NULL COMMENT '同次提交幂等键，拒绝再申请使用新键',
  reason VARCHAR(500) NOT NULL COMMENT '本次冲销原因',
  applicant_user_id BIGINT NOT NULL COMMENT '申请人',
  submit_time DATETIME NOT NULL COMMENT '实际提交时间',
  process_definition_key VARCHAR(100) NOT NULL COMMENT '提交时实际流程key',
  process_instance_id VARCHAR(64) NULL COMMENT '真实流程实例，允许同事务启动时暂未绑定',
  approval_status VARCHAR(30) NOT NULL COMMENT 'processing/approved/rejected，通过与冲销同事务',
  decision_user_id BIGINT NULL COMMENT '实际审批操作人',
  decision_reason VARCHAR(500) NULL COMMENT '原始审批意见',
  decision_time DATETIME NULL COMMENT '实际处理时间',
  creator VARCHAR(64) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updater VARCHAR(64) NULL,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted BIT(1) NOT NULL DEFAULT b'0',
  tenant_id BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_inbound_reversal_request (tenant_id, request_key),
  UNIQUE KEY uk_inbound_reversal_process (tenant_id, process_instance_id),
  KEY idx_inbound_reversal_source (tenant_id, source_type, source_document_id, approval_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='入库数量冲销独立申请';
