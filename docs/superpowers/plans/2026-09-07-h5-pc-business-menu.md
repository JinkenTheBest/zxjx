# MAT-083 H5 PC Business Menu Implementation Plan

**Goal:** 将已批准设计中的 PC 业务菜单及对应操作适配到 H5，保持原权限。
**Architecture:** 当前登录菜单树作为入口授权来源，明确组件映射 H5 路由。领域页面调用原 API，不在前端重建业务状态机。协调整合公共文件；各领域独立路由导出 RouteRecordRaw[]。
**Tech Stack:** Vue 3、Vant、Pinia、TypeScript、现有 Java 业务 API。

- [ ] A：补全 auth 菜单类型、账号隔离存储与菜单读取状态；新增全部功能页与明确组件映射；首页入口；公共路由整合。
- [ ] B：新增 `src/views/warehouse`、`src/api/mobileWarehouse.ts`、`src/router/warehouseRoutes.ts`，按 PC 物料、入库、库存台账文件逐项适配查询和操作。
- [ ] C：新增 `src/views/projectBusiness`、`src/api/mobileProjectBusiness.ts`、`src/router/projectBusinessRoutes.ts`，覆盖项目、技术、模板、调度及工序管理。
- [ ] D：新增 `src/views/applicationBusiness`、`src/api/mobileApplicationBusiness.ts`、`src/router/applicationBusinessRoutes.ts`，补分别列表、验收申请及质量验收；保留现有审批业务。
- [ ] E：新增 `src/views/outsourcing`、`src/api/mobileOutsourcing.ts`、`src/router/outsourcingRoutes.ts`，按 PC 五项外协业务完整适配。
- [x] F：用户追加要求排除报表类页面；停止成本台账及项目报表适配，不接入报表入口或导出。
- [ ] 各领域交付路由、组件到路由对照、操作权限覆盖表及未验证项；协调审核每份回报，拒绝假数据、桌面跳转与空入口。
- [ ] 宿主 Vite 模块检查与源码类型检查；登录页面窄屏核验。按任务表禁自动测试，不作后端/数据库/镜像修改。

每个领域最多两轮修正后汇报检查点。公共导航只允许协调写入。新增业务字段必须先读 PC 实现及 API，不能推测接口或权限名。
