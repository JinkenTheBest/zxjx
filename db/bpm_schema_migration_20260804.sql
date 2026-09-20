-- Yudao BPM schema for MySQL 8.x.
-- Schema-only migration: intentionally excludes vendor demo records and DROP TABLE statements.

CREATE TABLE IF NOT EXISTS `bpm_category` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '分类编号',
  `name` VARCHAR(30) NULL DEFAULT '' COMMENT '分类名',
  `code` VARCHAR(30) NULL DEFAULT '' COMMENT '分类标志',
  `description` VARCHAR(255) NOT NULL DEFAULT '' COMMENT '分类描述',
  `status` TINYINT NULL DEFAULT NULL COMMENT '分类状态',
  `sort` INT NULL DEFAULT NULL COMMENT '分类排序',
  `creator` VARCHAR(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` VARCHAR(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='BPM 流程分类';

CREATE TABLE IF NOT EXISTS `bpm_form` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '编号',
  `name` VARCHAR(64) NOT NULL COMMENT '表单名',
  `status` TINYINT NOT NULL COMMENT '开启状态',
  `conf` TEXT NOT NULL COMMENT '表单的配置',
  `fields` TEXT NOT NULL COMMENT '表单项的数组',
  `remark` VARCHAR(255) NULL DEFAULT NULL COMMENT '备注',
  `creator` VARCHAR(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` VARCHAR(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='BPM 表单定义表';

CREATE TABLE IF NOT EXISTS `bpm_oa_leave` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '请假表单主键',
  `user_id` BIGINT NOT NULL COMMENT '申请人的用户编号',
  `type` TINYINT NOT NULL COMMENT '请假类型',
  `reason` VARCHAR(200) NOT NULL COMMENT '请假原因',
  `start_time` DATETIME NOT NULL COMMENT '开始时间',
  `end_time` DATETIME NOT NULL COMMENT '结束时间',
  `day` TINYINT NOT NULL COMMENT '请假天数',
  `status` TINYINT NOT NULL COMMENT '审批结果',
  `process_instance_id` VARCHAR(64) NULL DEFAULT NULL COMMENT '流程实例的编号',
  `creator` VARCHAR(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` VARCHAR(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='OA 请假申请表';

CREATE TABLE IF NOT EXISTS `bpm_process_definition_info` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '编号',
  `process_definition_id` VARCHAR(64) NOT NULL COMMENT '流程定义的编号',
  `model_id` VARCHAR(64) NOT NULL COMMENT '流程模型的编号',
  `model_type` TINYINT NOT NULL DEFAULT 10 COMMENT '流程模型的类型',
  `category` VARCHAR(64) NOT NULL COMMENT '流程分类的编码',
  `icon` VARCHAR(512) NULL DEFAULT NULL COMMENT '图标',
  `description` VARCHAR(255) NULL DEFAULT NULL COMMENT '描述',
  `form_type` TINYINT NOT NULL COMMENT '表单类型',
  `form_id` BIGINT NULL DEFAULT NULL COMMENT '表单编号',
  `form_conf` TEXT NULL COMMENT '表单的配置',
  `form_fields` TEXT NULL COMMENT '表单项的数组',
  `form_custom_create_path` VARCHAR(255) NULL DEFAULT NULL COMMENT '自定义表单的提交路径',
  `form_custom_view_path` VARCHAR(255) NULL DEFAULT NULL COMMENT '自定义表单的查看路径',
  `simple_model` TEXT NULL COMMENT 'SIMPLE 设计器模型数据 JSON 格式',
  `sort` BIGINT NULL DEFAULT 0 COMMENT '排序值',
  `visible` BIT(1) NOT NULL DEFAULT b'1' COMMENT '是否可见',
  `start_user_ids` VARCHAR(256) NULL DEFAULT NULL COMMENT '可发起用户编号数组',
  `start_dept_ids` VARCHAR(256) NULL DEFAULT NULL COMMENT '可发起部门编号数组',
  `manager_user_ids` VARCHAR(256) NULL DEFAULT NULL COMMENT '可管理用户编号数组',
  `allow_cancel_running_process` BIT(1) NOT NULL DEFAULT b'1' COMMENT '是否允许撤销审批中的申请',
  `allow_withdraw_task` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否允许审批人撤回任务',
  `process_id_rule` VARCHAR(255) NULL DEFAULT NULL COMMENT '流程 ID 规则',
  `auto_approval_type` TINYINT NOT NULL DEFAULT 0 COMMENT '自动去重类型',
  `title_setting` VARCHAR(512) NULL DEFAULT NULL COMMENT '标题设置',
  `summary_setting` VARCHAR(512) NULL DEFAULT NULL COMMENT '摘要设置',
  `process_before_trigger_setting` VARCHAR(1024) NULL DEFAULT NULL COMMENT '流程前置通知设置',
  `process_after_trigger_setting` VARCHAR(1024) NULL DEFAULT NULL COMMENT '流程后置通知设置',
  `task_before_trigger_setting` VARCHAR(1024) NULL DEFAULT NULL COMMENT '任务前置通知设置',
  `task_after_trigger_setting` VARCHAR(1024) NULL DEFAULT NULL COMMENT '任务后置通知设置',
  `print_template_setting` VARCHAR(4096) NULL DEFAULT NULL COMMENT '自定义打印模板设置',
  `creator` VARCHAR(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` VARCHAR(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  UNIQUE KEY `idx_process_definition_id` (`process_definition_id`),
  KEY `idx_model_id` (`model_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='BPM 流程定义的信息表';

CREATE TABLE IF NOT EXISTS `bpm_process_expression` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '编号',
  `name` VARCHAR(64) NOT NULL DEFAULT '' COMMENT '表达式名字',
  `status` TINYINT NOT NULL COMMENT '表达式状态',
  `expression` VARCHAR(1024) NOT NULL COMMENT '表达式',
  `creator` VARCHAR(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` VARCHAR(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='BPM 流程表达式表';

CREATE TABLE IF NOT EXISTS `bpm_process_instance_copy` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '编号',
  `user_id` BIGINT NOT NULL DEFAULT 0 COMMENT '用户编号，被抄送人',
  `start_user_id` BIGINT NOT NULL DEFAULT 0 COMMENT '发起流程的用户编号',
  `process_instance_id` VARCHAR(64) NOT NULL DEFAULT '' COMMENT '流程实例的编号',
  `process_instance_name` VARCHAR(64) NOT NULL DEFAULT '' COMMENT '流程实例的名字',
  `process_definition_id` VARCHAR(64) NOT NULL COMMENT '流程定义的编号',
  `category` VARCHAR(64) NOT NULL COMMENT '流程定义的分类',
  `activity_id` VARCHAR(64) NOT NULL DEFAULT '' COMMENT '流程活动的编号',
  `activity_name` VARCHAR(64) NOT NULL COMMENT '流程活动的名字',
  `task_id` VARCHAR(64) NULL DEFAULT '' COMMENT '流程任务的编号',
  `reason` VARCHAR(256) NULL DEFAULT '' COMMENT '抄送意见',
  `creator` VARCHAR(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` VARCHAR(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_process_instance_id` (`process_instance_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='BPM 流程实例抄送表';

CREATE TABLE IF NOT EXISTS `bpm_process_listener` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '编号',
  `name` VARCHAR(30) NOT NULL DEFAULT '' COMMENT '监听器名字',
  `type` VARCHAR(255) NOT NULL COMMENT '监听器类型',
  `status` TINYINT NOT NULL COMMENT '监听器状态',
  `event` VARCHAR(30) NOT NULL DEFAULT '' COMMENT '监听事件',
  `value_type` VARCHAR(64) NOT NULL DEFAULT '' COMMENT '监听器值类型',
  `value` VARCHAR(1024) NOT NULL COMMENT '监听器值',
  `creator` VARCHAR(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` VARCHAR(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='BPM 流程监听器表';

CREATE TABLE IF NOT EXISTS `bpm_user_group` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '编号',
  `name` VARCHAR(30) NOT NULL DEFAULT '' COMMENT '组名',
  `description` VARCHAR(255) NOT NULL DEFAULT '' COMMENT '描述',
  `user_ids` VARCHAR(1024) NULL DEFAULT NULL COMMENT '成员编号数组',
  `status` TINYINT NOT NULL COMMENT '状态（0正常 1停用）',
  `creator` VARCHAR(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` VARCHAR(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` BIT(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` BIGINT NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='BPM 用户组表';
