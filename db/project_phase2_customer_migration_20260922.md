# PH2-004 客户档案增量结构

执行前备份目标库，核对目标数据库与成本基础迁移已完成。使用 mysql 指定数据库执行同名 SQL，禁止 `--force`。本脚本仅新增 `project_customer`，不修改现有项目、不归集客户文本、不授予角色权限。

字段对应客户 DO：`id`、`customerName`、`customerDate` 与标准租户、逻辑删除、系统审计字段。名称沿库的 `utf8mb4_unicode_ci` 比较规则，唯一键包含 `tenant_id,customer_name,deleted`。未新增客户删除能力。

成功条件：退出码0、输出中文结构核对结果。重复执行必须保留客户及审计时间；既有同名表不兼容、缺前置结构时必须报错退出。

MySQL DDL 隐式提交，失败不能假定已自动回滚。保留现场，检查已生效结构，修复缺失依赖后重跑；禁止自动清库或删除客户表。共享业务库执行需要单独确认，专用测试容器结果不等同部署完成。

## 菜单权限脚本

`project_phase2_customer_permission_migration_20260922.sql` 在客户页面与接口可用后执行。要求现有 `/project` 目录唯一；新增客户页面及 `project:customer:query/create/update` 三项权限。脚本使用数据库自增 ID，重复执行不重复插入；同名权限、路由或层级冲突时报错并回滚菜单事务。

不修改 `system_role_menu` 或租户套餐。具体角色与套餐授权沿管理系统配置；需要批量授予时单独确认。未单独增加客户财务权限。
