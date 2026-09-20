# 全局前端 UI 参考图索引

本目录保存用户确认的全局前端视觉参考。参考图用于确定视觉语言、信息层级、页面母版、布局密度和动效方向；它们不是业务字段、权限、状态机、接口或示例数据的权威来源。

开发前必须同时阅读：

- [全局前端视觉与动效开发规范](./FRONTEND_DEVELOPMENT_STANDARD.md)
- [前端设计](../07_Frontend_Design.md)
- [开发规范](../08_Development_Rules.md)
- [手动验收任务](../MANUAL_ACCEPTANCE_TASKS.md)

## 参考优先级

1. 业务字段、权限、状态、金额精度和操作规则：以现有代码、接口契约和权威业务文档为准。
2. 页面结构与交互：以本索引指定的页面母版参考图为准。
3. 色彩、卡片、阴影、图标和信息密度：以全部参考图的共同视觉语言为准。
4. 参考图之间发生冲突时，按本索引的“用途与裁决”执行，不得自行混合第三种风格。

## 全局裁决

- PC 默认使用多数运营页面中的金色盾牌标识。经营驾驶舱参考图中的抽象折线标识只控制布局，不作为最终 Logo 依据。
- `01-pc-dashboard-primary.png` 是 PC 经营驾驶舱静态基准。
- `02-pc-dashboard-interaction.png` 只补充图表悬浮提示、风险卡和交互态，不覆盖静态基准。
- PC 采用深海军蓝侧栏、白色顶部工具栏、浅灰蓝画布、白色卡片、香槟金选中态和品牌蓝主操作。
- H5 采用卡片化单列布局，不允许把 PC 表格直接缩放到手机。
- 图片中的数字、姓名、日期和示例状态只用于视觉占位，不得写死到实现。

## 参考图清单

| 文件 | 页面/母版 | 用途与裁决 |
|---|---|---|
| [01-pc-dashboard-primary.png](./images/01-pc-dashboard-primary.png) | PC 经营驾驶舱 | 全局 PC 外壳、KPI 卡、图表密度、风险侧栏和底部管理卡的主基准 |
| [02-pc-dashboard-interaction.png](./images/02-pc-dashboard-interaction.png) | PC 经营驾驶舱交互态 | 图表 Tooltip、数据高亮和指标交互状态参考 |
| [03-pc-project-ledger.png](./images/03-pc-project-ledger.png) | PC 项目台账 | 指标卡、筛选卡、数据表、分页、详情抽屉和抽屉底部动作 |
| [04-pc-contract-receivables.png](./images/04-pc-contract-receivables.png) | PC 合同与回款 | 合同筛选、列表、回款计划、逾期提醒、附件和页内详情 |
| [05-pc-expense-application.png](./images/05-pc-expense-application.png) | PC 费用申请 | 复杂表单、类型侧栏、预算摘要、流程预览、校验、上传和固定操作栏 |
| [06-pc-approval-center.png](./images/06-pc-approval-center.png) | PC 审批中心 | 左侧队列、中部单据、右侧流程/意见、固定审批操作和撤回门禁 |
| [07-pc-project-report.png](./images/07-pc-project-report.png) | PC 项目报表 | 报表目录、财务指标、宽表、合计行、图表和导出工具 |
| [08-h5-home.png](./images/08-h5-home.png) | H5 工作台 | 移动欢迎区、待办卡、快捷入口、项目卡、风险列表和底部导航 |
| [09-pc-contract-detail.png](./images/09-pc-contract-detail.png) | PC 合同详情 | 摘要指标、合同信息、回款轨迹、执行状态、提醒、附件和操作记录 |
| [10-h5-material-requisition.png](./images/10-h5-material-requisition.png) | H5 领料申请 | 移动分段表单、物料卡、数量步进、库存风险、上传、审批预览和固定动作 |

## 快速预览

### PC 经营驾驶舱

![PC 经营驾驶舱](./images/01-pc-dashboard-primary.png)

### PC 项目台账

![PC 项目台账](./images/03-pc-project-ledger.png)

### PC 复杂表单

![PC 费用申请](./images/05-pc-expense-application.png)

### PC 审批中心

![PC 审批中心](./images/06-pc-approval-center.png)

### H5 工作台

![H5 工作台](./images/08-h5-home.png)

### H5 领料申请

![H5 领料申请](./images/10-h5-material-requisition.png)

## 使用要求

- 新页面必须先归类到驾驶舱、标准列表、复杂表单、业务详情、审批中心、报表或 H5 单列页面之一，再开始实现。
- 不允许逐像素硬编码整页；必须提取并复用全局令牌和公共组件。
- 不允许从截图裁剪按钮、图标、Logo 或文字作为代码资产。
- 没有直接参考图的页面，使用最接近的母版组合，不新增视觉体系。
- 每批前端改动均需提供真实页面截图，与对应参考图进行结构、密度和视觉对比。
