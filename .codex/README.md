# 维修/加工项目管理系统 - Codex 开发资料包

本资料包用于交给 Codex 作为开发目标。项目采用前后端分离架构，第一版不接钉钉，审批全部在本系统内完成。

## 文件说明

```text
AGENTS.md                       Codex 项目总指令，建议放在仓库根目录
docs/01_Project_Goal.md          项目目标与范围
docs/02_Architecture.md          架构设计
docs/03_Database_Design.md       数据库设计，重点说明 1:N 与禁止 N:N
docs/04_RBAC_DataScope.md        部门、用户、角色、权限、数据权限
docs/05_Local_Approval.md        系统内审批流与申请单版本设计
docs/06_API_Spec.md              API 设计规范
docs/07_Frontend_Design.md       PC 后台与手机 H5 设计
docs/08_Development_Rules.md     编码规范和禁止事项
docs/09_Task_Plan.md             开发计划与里程碑
docs/10_Acceptance.md            验收标准
docs/ER.mmd                      Mermaid ER 图
db/schema.sql                    MySQL 建表脚本
db/seed.sql                      初始化角色、部门、权限、审批流样例
api/openapi.yaml                 OpenAPI 草案
```

## 给 Codex 的使用方式

1. 创建新仓库。
2. 将 `AGENTS.md` 放在仓库根目录。
3. 将 `docs/`、`db/`、`api/` 目录完整复制到仓库。
4. 要求 Codex 先阅读 `AGENTS.md`，然后按 `docs/09_Task_Plan.md` 的顺序开发。
5. 每次数据库变更必须同步修改 `docs/03_Database_Design.md` 和 `db/schema.sql`。
6. 如果 Codex 想新增 N:N 中间表，必须先说明业务理由；第一版原则上拒绝。

## 当前版本范围

包含：

- 部门、用户、角色、权限
- 数据权限
- 项目管理
- 工序模板
- 项目工序
- 手机报工
- 领料申请
- 费用申请
- 系统内审批流
- 申请单版本
- 报表看板
- 附件上传

不包含：

- 钉钉审批
- 库存扣减
- 财务凭证
- 采购订单
- 多租户 SaaS
- 原生 App
