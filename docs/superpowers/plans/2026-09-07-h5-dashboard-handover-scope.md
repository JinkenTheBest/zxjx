# H5 经营驾驶舱与交接审核范围修复实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 新增权限与 PC 一致的 H5 经营驾驶舱，并保证交接审核所有状态只对当前审核人可见。

**Architecture:** 驾驶舱复用既有 `/project/dashboard/*` 聚合接口，H5 只做移动端展示编排；权限同时在 H5 路由、入口和后端 Controller 落实。交接审核在共享 Mapper 和 Service 详情校验处按 `reviewer_user_id` 收口，避免前端参数绕过。

**Tech Stack:** Vue 3、Vant、TypeScript、Spring Boot、MyBatis-Plus。

## MAT-080 交接审核本人范围

- [ ] 将 `ProjectProcessHandoverReviewMapper.selectScopedPage` 改为所有状态固定匹配当前审核人。
- [ ] 将 `ProjectProcessHandoverServiceImpl.getHandoverReview` 改为所有状态校验当前审核人。
- [ ] 静态核对审批提交时 `reviewer_user_id` 来源仍为下一工序负责人。

## MAT-079 H5 经营驾驶舱

- [ ] 新增 `mobileDashboard.ts`，声明并调用 PC 已有七组驾驶舱响应。
- [ ] 新增移动端驾驶舱页面，展示经营指标、项目状态、验收进度、回款、成本、库存预警和延期提醒；接口失败必须可见并可重试。
- [ ] 新增 `/dashboard` 路由和首页快捷入口，均使用 `project:dashboard:query`。
- [ ] 为后端驾驶舱接口补 `project:dashboard:query` 权限守卫。

## 验证与部署

- [ ] H5 目标模块经 5175 Vite 请求返回 HTTP 200。
- [ ] `git diff --check` 通过，权限值和交接查询条件静态复扫通过。
- [ ] 后端按已授权方式跳过测试编译，重建并部署 server，48080 健康检查为 UP。
- [ ] 按仓库手动验收规则不运行自动测试，记录真实页面待验范围。
