# H5工序分类与固定底栏 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 默认展示未完工工序，支持待开始和已完工分类，并固定H5公共底部导航。

**Architecture:** `category`作为独立查询维度进入项目工序分页VO，Mapper按确定性状态集合过滤，H5分段标签只负责切换分类与重置分页。公共 `BottomTabs` 显式固定，不在各页面重复写定位样式。

**Tech Stack:** Java 8、MyBatis-Plus、JUnit 5、Vue 3、TypeScript、Vitest、Vant

---

### Task 1: 服务端分类分页

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/process/vo/ProjectProcessTaskPageReqVO.java`
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/dal/mysql/process/ProjectProcessTaskMapper.java`
- Test: `yudao-module-project/yudao-module-project-biz/src/test/java/cn/iocoder/yudao/module/project/dal/mysql/process/ProjectProcessTaskMapperSqlContractTest.java`

- [ ] **Step 1:** 新增Mapper回归，分别断言`unfinished`只返回进行中/暂停/待交接/返工，`pending`只返回待开始，`finished`返回已完工/已取消。
- [ ] **Step 2:** 运行定向测试确认分类未实现时失败。
- [ ] **Step 3:** 在分页VO增加`category`，Mapper使用固定状态集合组装查询，不改变精确`status`筛选的既有语义。
- [ ] **Step 4:** 运行定向测试确认通过。

### Task 2: H5分类交互

**Files:**
- Modify: `mobile-h5/src/api/mobileReport.ts`
- Modify: `mobile-h5/src/views/MyProcessPage.vue`
- Test: `mobile-h5/tests/processAndWorkReportPages.test.ts`

- [ ] **Step 1:** 新增回归，断言首次请求`category=unfinished`，点击待开始和已完工后清空列表并分别从第1页请求对应分类。
- [ ] **Step 2:** 运行定向测试确认失败。
- [ ] **Step 3:** 增加三项分段分类，默认`unfinished`；切换时复用`reload`，移除重复的状态下拉。
- [ ] **Step 4:** 运行定向测试确认通过。

### Task 3: 固定公共底部导航

**Files:**
- Modify: `mobile-h5/src/views/components/BottomTabs.vue`
- Test: `mobile-h5/tests/accessibilityFoundation.test.ts`

- [ ] **Step 1:** 新增样式契约回归，断言公共底栏包含`position: fixed`、`bottom: 0`和明确`z-index`。
- [ ] **Step 2:** 运行定向测试确认失败。
- [ ] **Step 3:** 在公共组件显式固定底栏并保持安全区，不修改页面级业务内容。
- [ ] **Step 4:** 运行定向测试确认通过，并请求5175两个Vue模块确认编译。

