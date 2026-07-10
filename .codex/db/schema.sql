-- MySQL 8 schema for 维修/加工项目管理系统 V1.0
-- 第一版不接钉钉，不接库存，不接财务。
-- 除 sys_role_permission 外，不设计业务 N:N 中间表。

CREATE DATABASE IF NOT EXISTS repair_project DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE repair_project;

CREATE TABLE sys_dept (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  parent_id BIGINT NOT NULL DEFAULT 0 COMMENT '上级部门ID，0表示根',
  ancestors VARCHAR(255) NOT NULL DEFAULT '0' COMMENT '祖级路径，如0,1,3',
  dept_name VARCHAR(100) NOT NULL,
  dept_type VARCHAR(30) NOT NULL DEFAULT 'OTHER' COMMENT 'COMPANY/PRODUCTION/WORKSHOP/PURCHASE/FINANCE/OTHER',
  manager_user_id BIGINT NULL COMMENT '部门负责人',
  sort_no INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0禁用',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_parent (parent_id),
  KEY idx_manager (manager_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='部门表';

CREATE TABLE sys_role (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  role_code VARCHAR(50) NOT NULL UNIQUE,
  role_name VARCHAR(100) NOT NULL,
  sort_no INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(255) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色表';

CREATE TABLE sys_permission (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  parent_id BIGINT NOT NULL DEFAULT 0,
  permission_type VARCHAR(20) NOT NULL COMMENT 'MENU/BUTTON/API',
  permission_code VARCHAR(100) NOT NULL UNIQUE,
  permission_name VARCHAR(100) NOT NULL,
  route_path VARCHAR(255) NULL,
  component_path VARCHAR(255) NULL,
  api_method VARCHAR(20) NULL,
  api_path VARCHAR(255) NULL,
  sort_no INT NOT NULL DEFAULT 0,
  visible TINYINT NOT NULL DEFAULT 1,
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_parent (parent_id),
  KEY idx_type (permission_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='权限表';

CREATE TABLE sys_role_permission (
  role_id BIGINT NOT NULL,
  permission_id BIGINT NOT NULL,
  PRIMARY KEY (role_id, permission_id),
  CONSTRAINT fk_role_permission_role FOREIGN KEY (role_id) REFERENCES sys_role(id),
  CONSTRAINT fk_role_permission_perm FOREIGN KEY (permission_id) REFERENCES sys_permission(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色权限关联，唯一允许的N:N';

CREATE TABLE sys_role_data_scope (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  role_id BIGINT NOT NULL,
  resource_code VARCHAR(50) NOT NULL COMMENT 'PROJECT/PROCESS/WORK_REPORT/MATERIAL_APPLY/EXPENSE_APPLY/APPROVAL_TASK/DASHBOARD',
  scope_type VARCHAR(30) NOT NULL COMMENT 'ALL/DEPT_TREE/DEPT/ASSIGNED/SELF/NONE',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_role_resource (role_id, resource_code),
  CONSTRAINT fk_data_scope_role FOREIGN KEY (role_id) REFERENCES sys_role(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色数据权限范围';

CREATE TABLE sys_user (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  dept_id BIGINT NOT NULL COMMENT '主部门ID，一个用户一个主部门',
  role_id BIGINT NOT NULL COMMENT '主角色ID，一个用户一个主角色',
  username VARCHAR(50) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,
  real_name VARCHAR(50) NOT NULL,
  mobile VARCHAR(30) NULL,
  position_name VARCHAR(100) NULL,
  status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0禁用',
  last_login_time DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_user_dept (dept_id),
  KEY idx_user_role (role_id),
  CONSTRAINT fk_user_dept FOREIGN KEY (dept_id) REFERENCES sys_dept(id),
  CONSTRAINT fk_user_role FOREIGN KEY (role_id) REFERENCES sys_role(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';

CREATE TABLE biz_project (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  project_no VARCHAR(50) NOT NULL UNIQUE,
  project_name VARCHAR(200) NOT NULL,
  project_type VARCHAR(30) NOT NULL COMMENT 'REPAIR/PROCESS',
  customer_name VARCHAR(200) NULL,
  business_user_id BIGINT NULL COMMENT '业务员',
  registrar_user_id BIGINT NOT NULL COMMENT '登记人',
  owner_dept_id BIGINT NOT NULL COMMENT '主负责部门',
  owner_user_id BIGINT NULL COMMENT '主负责人',
  project_content TEXT NULL,
  planned_start_date DATE NULL,
  planned_finish_date DATE NULL,
  actual_start_time DATETIME NULL,
  actual_finish_time DATETIME NULL,
  progress_percent DECIMAL(5,2) NOT NULL DEFAULT 0,
  status VARCHAR(30) NOT NULL DEFAULT 'REGISTERED' COMMENT 'REGISTERED/ASSIGNED/IN_PROGRESS/FINISHED/WAREHOUSED/CLOSED/CANCELLED',
  remark VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_project_status_dept (status, owner_dept_id),
  KEY idx_project_owner_user (owner_user_id),
  KEY idx_project_plan_finish (planned_finish_date),
  CONSTRAINT fk_project_owner_dept FOREIGN KEY (owner_dept_id) REFERENCES sys_dept(id),
  CONSTRAINT fk_project_owner_user FOREIGN KEY (owner_user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_project_registrar FOREIGN KEY (registrar_user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='项目表';

CREATE TABLE biz_process_template (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  template_name VARCHAR(100) NOT NULL,
  project_type VARCHAR(30) NOT NULL COMMENT 'REPAIR/PROCESS',
  status TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工序模板';

CREATE TABLE biz_process_template_step (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  template_id BIGINT NOT NULL,
  step_no INT NOT NULL,
  step_name VARCHAR(100) NOT NULL,
  standard_hours DECIMAL(8,2) NULL,
  need_report TINYINT NOT NULL DEFAULT 1,
  need_material_apply TINYINT NOT NULL DEFAULT 1,
  need_expense_apply TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_template_step (template_id, step_no),
  CONSTRAINT fk_template_step_template FOREIGN KEY (template_id) REFERENCES biz_process_template(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工序模板步骤';

CREATE TABLE biz_project_process (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  project_id BIGINT NOT NULL,
  template_step_id BIGINT NULL,
  step_no INT NOT NULL,
  step_name VARCHAR(100) NOT NULL,
  assigned_dept_id BIGINT NOT NULL COMMENT '分配部门',
  assigned_user_id BIGINT NULL COMMENT '主负责人',
  planned_start_date DATE NULL,
  planned_finish_date DATE NULL,
  actual_start_time DATETIME NULL,
  actual_finish_time DATETIME NULL,
  progress_percent DECIMAL(5,2) NOT NULL DEFAULT 0,
  status VARCHAR(30) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/IN_PROGRESS/PAUSED/FINISHED/REWORK/CANCELLED',
  remark VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_process_project (project_id),
  KEY idx_process_assigned (assigned_dept_id, assigned_user_id),
  KEY idx_process_status (status),
  CONSTRAINT fk_process_project FOREIGN KEY (project_id) REFERENCES biz_project(id),
  CONSTRAINT fk_process_template_step FOREIGN KEY (template_step_id) REFERENCES biz_process_template_step(id),
  CONSTRAINT fk_process_dept FOREIGN KEY (assigned_dept_id) REFERENCES sys_dept(id),
  CONSTRAINT fk_process_user FOREIGN KEY (assigned_user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='项目工序';

CREATE TABLE biz_work_report (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  project_id BIGINT NOT NULL,
  process_id BIGINT NOT NULL,
  report_user_id BIGINT NOT NULL,
  report_dept_id BIGINT NOT NULL,
  report_date DATE NOT NULL,
  work_hours DECIMAL(8,2) NOT NULL,
  progress_percent DECIMAL(5,2) NOT NULL,
  report_content TEXT NOT NULL,
  problem_desc TEXT NULL,
  next_plan TEXT NULL,
  status VARCHAR(30) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/REVOKED',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_report_project_process (project_id, process_id),
  KEY idx_report_user_date (report_user_id, report_date),
  KEY idx_report_dept_date (report_dept_id, report_date),
  CONSTRAINT fk_report_project FOREIGN KEY (project_id) REFERENCES biz_project(id),
  CONSTRAINT fk_report_process FOREIGN KEY (process_id) REFERENCES biz_project_process(id),
  CONSTRAINT fk_report_user FOREIGN KEY (report_user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_report_dept FOREIGN KEY (report_dept_id) REFERENCES sys_dept(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='报工记录';

CREATE TABLE biz_apply (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  root_apply_id BIGINT NULL COMMENT '版本链根申请单',
  parent_apply_id BIGINT NULL COMMENT '上一版本',
  version_no INT NOT NULL DEFAULT 1,
  latest_flag TINYINT NOT NULL DEFAULT 1,
  apply_no VARCHAR(50) NOT NULL,
  apply_type VARCHAR(30) NOT NULL COMMENT 'MATERIAL/EXPENSE',
  project_id BIGINT NOT NULL,
  process_id BIGINT NOT NULL,
  applicant_user_id BIGINT NOT NULL,
  applicant_dept_id BIGINT NOT NULL,
  title VARCHAR(200) NOT NULL,
  apply_reason TEXT NULL,
  total_amount DECIMAL(12,2) NOT NULL DEFAULT 0,
  status VARCHAR(30) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/SUBMITTED/APPROVING/APPROVED/REJECTED/CANCELLED/SUPERSEDED/CONFIRMED',
  submitted_at DATETIME NULL,
  approved_at DATETIME NULL,
  confirmed_at DATETIME NULL,
  remark VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_apply_no (apply_no),
  KEY idx_apply_project_process (project_id, process_id),
  KEY idx_apply_user_status (applicant_user_id, status),
  KEY idx_apply_type_status (apply_type, status),
  KEY idx_apply_root (root_apply_id),
  CONSTRAINT fk_apply_project FOREIGN KEY (project_id) REFERENCES biz_project(id),
  CONSTRAINT fk_apply_process FOREIGN KEY (process_id) REFERENCES biz_project_process(id),
  CONSTRAINT fk_apply_user FOREIGN KEY (applicant_user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_apply_dept FOREIGN KEY (applicant_dept_id) REFERENCES sys_dept(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='申请单主表';

CREATE TABLE biz_apply_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  apply_id BIGINT NOT NULL,
  item_no INT NOT NULL,
  item_type VARCHAR(30) NOT NULL COMMENT 'MATERIAL/EXPENSE',
  material_name VARCHAR(200) NULL,
  material_spec VARCHAR(200) NULL,
  material_unit VARCHAR(50) NULL,
  material_qty DECIMAL(12,3) NULL,
  material_unit_price DECIMAL(12,2) NULL,
  expense_type VARCHAR(100) NULL,
  expense_amount DECIMAL(12,2) NULL,
  remark VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_item_apply (apply_id),
  CONSTRAINT fk_apply_item_apply FOREIGN KEY (apply_id) REFERENCES biz_apply(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='申请单明细';

CREATE TABLE approval_flow (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  flow_code VARCHAR(50) NOT NULL UNIQUE,
  flow_name VARCHAR(100) NOT NULL,
  biz_type VARCHAR(50) NOT NULL COMMENT 'MATERIAL_APPLY/EXPENSE_APPLY',
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批流程配置';

CREATE TABLE approval_flow_step (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  flow_id BIGINT NOT NULL,
  step_no INT NOT NULL,
  step_name VARCHAR(100) NOT NULL,
  approver_type VARCHAR(30) NOT NULL COMMENT 'DEPT_MANAGER/PROJECT_OWNER/PROCESS_OWNER/FIXED_ROLE/FIXED_USER',
  approver_role_id BIGINT NULL,
  approver_user_id BIGINT NULL,
  approval_mode VARCHAR(20) NOT NULL DEFAULT 'ANY' COMMENT 'ANY/ALL',
  amount_min DECIMAL(12,2) NULL,
  amount_max DECIMAL(12,2) NULL,
  reject_to VARCHAR(30) NOT NULL DEFAULT 'START' COMMENT 'START/PREVIOUS/END',
  required_flag TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_flow_step (flow_id, step_no),
  CONSTRAINT fk_flow_step_flow FOREIGN KEY (flow_id) REFERENCES approval_flow(id),
  CONSTRAINT fk_flow_step_role FOREIGN KEY (approver_role_id) REFERENCES sys_role(id),
  CONSTRAINT fk_flow_step_user FOREIGN KEY (approver_user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批节点配置';

CREATE TABLE approval_instance (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  flow_id BIGINT NOT NULL,
  biz_type VARCHAR(50) NOT NULL,
  biz_id BIGINT NOT NULL COMMENT '对应 biz_apply.id',
  biz_version_no INT NOT NULL,
  starter_user_id BIGINT NOT NULL,
  starter_dept_id BIGINT NOT NULL,
  status VARCHAR(30) NOT NULL DEFAULT 'APPROVING' COMMENT 'APPROVING/APPROVED/REJECTED/CANCELLED/SUPERSEDED',
  current_step_no INT NULL,
  started_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  ended_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_instance_biz (biz_type, biz_id),
  KEY idx_instance_status (status),
  CONSTRAINT fk_instance_flow FOREIGN KEY (flow_id) REFERENCES approval_flow(id),
  CONSTRAINT fk_instance_user FOREIGN KEY (starter_user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_instance_dept FOREIGN KEY (starter_dept_id) REFERENCES sys_dept(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批实例';

CREATE TABLE approval_task (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  instance_id BIGINT NOT NULL,
  step_id BIGINT NOT NULL,
  step_no INT NOT NULL,
  approver_user_id BIGINT NOT NULL,
  status VARCHAR(30) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED/CANCELLED/SKIPPED',
  approve_comment VARCHAR(1000) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  acted_at DATETIME NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_task_approver_status (approver_user_id, status),
  KEY idx_task_instance (instance_id),
  CONSTRAINT fk_task_instance FOREIGN KEY (instance_id) REFERENCES approval_instance(id),
  CONSTRAINT fk_task_step FOREIGN KEY (step_id) REFERENCES approval_flow_step(id),
  CONSTRAINT fk_task_approver FOREIGN KEY (approver_user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批任务';

CREATE TABLE file_attachment (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  biz_type VARCHAR(50) NOT NULL COMMENT 'PROJECT/PROCESS/WORK_REPORT/APPLY/APPLY_ITEM',
  biz_id BIGINT NOT NULL,
  usage_type VARCHAR(50) NOT NULL DEFAULT 'DOCUMENT' COMMENT 'IMAGE/DOCUMENT/RECEIPT/BEFORE_PHOTO/AFTER_PHOTO',
  file_name VARCHAR(255) NOT NULL,
  file_url VARCHAR(500) NOT NULL,
  file_size BIGINT NOT NULL DEFAULT 0,
  mime_type VARCHAR(100) NULL,
  uploader_user_id BIGINT NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_file_biz (biz_type, biz_id),
  KEY idx_file_uploader (uploader_user_id),
  CONSTRAINT fk_file_uploader FOREIGN KEY (uploader_user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='附件表';

CREATE TABLE sys_operation_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NULL,
  module_name VARCHAR(100) NOT NULL,
  operation_type VARCHAR(100) NOT NULL,
  biz_type VARCHAR(50) NULL,
  biz_id BIGINT NULL,
  request_method VARCHAR(20) NULL,
  request_path VARCHAR(255) NULL,
  request_ip VARCHAR(50) NULL,
  operation_result VARCHAR(20) NOT NULL DEFAULT 'SUCCESS',
  error_message TEXT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_log_user_time (user_id, created_at),
  KEY idx_log_biz (biz_type, biz_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作日志';
