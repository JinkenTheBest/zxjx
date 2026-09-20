# 12 使用说明

## 12.1 启动与初始化

1. 执行 Yudao 基础 MySQL 脚本。
2. 执行 `db/schema.sql` 创建项目 ERP 表。
3. 执行 `db/seed.sql` 初始化项目角色、菜单权限、配置元数据、AI 默认规则和 BPM key 元数据。
4. 使用 Docker Compose 启动 MySQL、Redis、PostgreSQL+pgvector、后端和 Nginx。

常用开发验证命令：

```text
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -Dsurefire.failIfNoSpecifiedTests=false test
docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-server -am -DskipTests compile
```

## 12.2 角色准备

初始化后给用户分配项目角色：

- 项目领导：查看全局经营、配置、报表、AI。
- 生产部管理员：维护项目、工序、物料、配置、报表和 AI。
- 生产调度：维护项目、工序、物料，查看报工、台账和报表。
- 车间主管/统计：查看本部门相关项目、工序、报工、物料和库存。
- 维修人员：使用 H5 查看自己的工序并提交报工。
- 采购人员：处理 BPM 中的领料相关节点，查看领料和库存信息。
- 财务人员：处理 BPM 中的费用相关节点，维护回款，查看成本。

## 12.3 基础业务流程

1. 生产管理员或调度创建项目档案。
2. 生产管理员维护工序模板。
3. 调度按模板生成项目工序，并分配责任部门和责任人。
4. 维修人员在 H5 查看自己的工序，提交报工和照片。
5. 报工创建后更新工序进度，并触发项目进度重算。
6. 调度或管理人员通过 PC 侧后端管理 API 查看报工、进度和看板；PC admin shell 待确认，未作为当前可运行前端交付。

## 12.4 费用与领料审批

1. 创建费用申请或领料申请草稿。
2. 草稿确认无误后提交 BPM。
3. 审批人在项目审批中心查看待办、历史、版本链和 AI 辅助结果。
4. 审批通过后，费用或领料进入确认状态。
5. 费用确认后生成成本台账；领料确认后扣减库存、写库存流水并生成成本台账。
6. 如需变更，必须撤回或取消当前流程，由系统生成新版本并重新提交 BPM。

禁止做法：

- 不允许对同一申请版本重复提交 BPM。
- 不允许在 BPM 外新增采购或财务 `/confirm` 接口。
- 不允许修改运行中的申请版本来代替版本变更。

## 12.5 报表与 AI

1. 看板接口从项目、工序、报工、申请、台账、回款等事实表聚合数据。
2. 报表定义复用 `project_list_view_def` 和 `project_list_column_def`，其中 `scene=report`。
3. 报表查询支持配置列投影、过滤、排序和有限分组汇总。
4. AI 分析当前使用确定性规则，结果保存到 `project_ai_analysis_result`。
5. AI 反馈支持采纳、忽略、纠正，用于沉淀后续优化依据。
6. pgvector 已提供向量存储边界；接入真实模型、检索和聊天前需要先确认模型提供方、embedding 维度和检索策略。

## 12.6 前端使用

- 当前可运行前端为 `mobile-h5`。
- H5 已覆盖登录、首页、我的工序、报工、申请、审批和 AI 洞察。
- UI 风格使用白色、米白底和香槟金强调色，面向生产现场和管理审批场景。
- PC admin shell 待确认，未作为当前可运行前端交付；当前 PC 侧交付为后端管理 API、权限/菜单约定。

## 12.7 运维注意事项

- `db/schema.sql` 是项目模块结构权威，后续迁移必须以它为准。
- `db/seed.sql` 可重复执行，但不要用 seed 覆盖运行期由管理员维护的 AI 规则启用状态、排序或配置。
- BPM 流程定义需要与 `project_cost_apply`、`project_material_requisition` 等 key 对齐。
- 核心资源级数据权限规则已实现，但仍需结合真实组织和项目责任关系做端到端验证。
- 非项目库存流水、report/inventory AI 目标等缺少行级归属证明的场景，仍需业务决策后再收敛权限策略。
