# MAT-039/041/044 业务可读字段 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. 状态和派工只维护在 `docs/MANUAL_ACCEPTANCE_TASKS.md`。

**Goal:** 仅项目业务 PC/H5 列表、详情、明细、日志和附件显示中文业务含义、真实名称/单号和连字符日期，不直接输出内部ID/枚举/日期数组。

**Architecture:** 已授权的业务响应按领域批量补齐最小名称字段，前端复用这些字段和已有日期工具。内部ID、提交、导航和业务状态不变；枚举使用明确映射，用户自由文本不翻译。

**Tech Stack:** Java/Spring/MyBatis-Plus、Vue3、现有 dateDisplay、Node/Vue SFC 编译器。

## A. 清单、响应和写集

- [ ] PC/H5/后端独立只读核对入口，按申请财务、外协仓库、生产质量交付、公共日志附件分组；每项明确响应字段来源。入口清单是证据，不产生新需求。
- [ ] 后端命名遵从原字段：`applicantUserId -> applicantUserName`、`applicantDeptId -> applicantDeptName`、`materialId -> materialName`、`vendorId -> vendorName`、`sourceId -> sourceName`（已有单号可单独 sourceNo）、`confirmedBy -> confirmedByName`，已有名称字段优先复用，不新建同义字段。
- [ ] 每个领域使用显式类型组装器；查询只取当前返回记录的关联ID集合，保持租户/原数据权限，不引入全局反射响应过滤。组装器依赖现有系统用户/部门API、项目物料/供应商/单据Mapper，不能前端逐行请求管理接口。

```java
Set<Long> ids = items.stream().map(ProjectMaterialRequisitionRespVO.Item::getMaterialId)
        .filter(Objects::nonNull).collect(Collectors.toSet());
// 使用该领域既有Mapper批量查当前租户可见关联记录；返回后按ID映射填 materialName。
```

- [ ] 先写各领域组装回归用例：重复ID只批量查一次；空集合不执行查询；不存在关联不伪造；原ID/金额/排序/分页保持；跨租户不返回名称。遵从用户手验安排，不将未执行用例记作通过。

## B. PC 改造规则

Files:
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/costLedger/index.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/shared/ProjectOperationLogPanel.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/shared/ProjectAttachmentPanel.vue`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/materialRequisition/index.vue`
- Create when no existing mapping fits: `yudao-ui/yudao-ui-admin-vue3/src/views/project/shared/businessDisplay.ts`
- Other project list/detail callers use identical rules in independently assigned <=12-file batches; exact paths are recorded in task-table write sets before dispatch.

- [ ] 读当前组件及API再改；保留表单/筛选、row-key、路由、提交ID，不修改 yudao 原生工具/模块。
- [ ] 内部纯ID列删除，明细主键列改 `type="index"`；关联改用真实名称和明确缺失提示。

```vue
<el-table-column type="index" label="序号" width="70" />
<el-table-column label="物料名称" prop="materialName">
  <template #default="{ row }">{{ row.materialName || (row.materialId ? '名称不可用' : '—') }}</template>
</el-table-column>
<el-table-column label="发生日期" prop="occurDate"
  :formatter="(row) => formatDisplayDate(row.occurDate, row.occurDate == null ? '—' : '日期异常')" />
```

- [ ] 成本来源/费用类型采用既有业务映射：`work_report -> 报工`、`labor -> 人工`；其它值对照项目枚举与实际生成来源逐一映射。未知受控值明确提示，不能默认为通过/正常；自由计划类型原样保留。
- [ ] 操作日志显示操作人/部门名称，隐藏日志技术主键，业务来源用单号/描述；日期显示格式化时间；动态快照字段按明确业务字段元数据渲染，禁止盲目stringify原始ID/日期。
- [ ] 其余项目目录逐项清单核对，同页面由一个责任方同时处理 MAT-045，避免相互覆盖。

## C. H5 改造规则

Files:
- Modify: `mobile-h5/src/views/ApplyListPage.vue`
- Modify: `mobile-h5/src/views/ApprovalDetailPage.vue`
- Modify: `mobile-h5/src/views/ContractDetailPage.vue`
- Modify: `mobile-h5/src/views/ProcessHandoverReviewPage.vue`
- Modify: `mobile-h5/src/api/mobileApply.ts`
- Test: `mobile-h5/tests/businessReadableDisplay.test.ts`
- Other existing business details follow the explicitly inventoried <=12-file write batches.

- [ ] 更新相应API类型后使用真实响应名称，保持Long字符串类型，不能Number转换大ID。
- [ ] 明细不输出materialId/taskId等技术值；日期全部调用既有 formatDisplayDate/formatDisplayDateTime；名称和内部码的空/异常处理与PC一致。
- [ ] 先写组件行为用例断言真实名称/中文值/`2026-08-31`，页面不能出现样例内部ID/`work_report`/`2026,8,31`；原导航和提交仍带ID。
- [ ] 与MAT-045同一责任方处理共享页面，保留原按钮权限/上传/错误重试行为。

## D. 检查、审核、交付

- [ ] 每批至多12个源文件完成后规格核对，再代码质量核对；没过则原责任方修订，最多2轮。记录真实修改，不把旧dirty改动算本次贡献。
- [ ] 宿主静态检查 Vue 模板/TS、`git diff --check`，然后Vite模块HTTP200。补充用例但未执行的明确记录；不使用源码文本断言冒充交互验证。
- [ ] 回扫全部项目业务入口，剩余命中逐项说明是内部参数、表单筛选、真实业务编号还是未解决展示。不修改原生模块来使扫描归零。
- [ ] 后端名称响应与MAT-045统一编译更新一次，前端保持热更新。交付报告代码/静态核验/运行版本/未手验风险分开，用户负责业务手验。
