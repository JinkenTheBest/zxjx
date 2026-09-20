# Project Approval Business Detail Implementation Plan

> **For agentic workers:** Execute inline in the current shared workspace; do not dispatch subagents because the user did not request delegation.

**Goal:** 让 PC“我的审批”直接加载费用、领料、计划/外协业务详情，不再依赖打印模板。

**Architecture:** 在现有审批页中增加按业务类型选择已有详情 API 的确定性查找表，将结果转为统一展示行。不改审批任务归属、附件、轨迹和后端。

**Tech Stack:** Vue 3, TypeScript, Element Plus, Node test runner, Vite HMR.

---

### Task 1: 用真实业务详情 API 取代打印预览

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/approval/index.vue`
- Test: `yudao-ui/yudao-ui-admin-vue3/tests/project/projectApprovalCenterPc.test.mjs`

- [ ] 在审批专项测试中断言页面引入并调用费用、领料、计划详情 API，且不引用 `ProjectPrintApi`。
- [ ] 运行 `node --test tests/project/projectApprovalCenterPc.test.mjs`，确认断言因当前打印预览实现而失败。
- [ ] 在审批页增加三类详情 API 查找表和字段转换，删除打印预览状态及调用。
- [ ] 重跑审批专项回归，然后运行三个审批关联测试文件。
- [ ] 请求 5173 的审批页模块并运行 `git diff --check`，记录手验边界。
