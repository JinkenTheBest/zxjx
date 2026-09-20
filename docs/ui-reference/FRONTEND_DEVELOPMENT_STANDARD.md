# 全局前端视觉、布局与动效开发规范

## 1. 适用范围与权威边界

本规范适用于：

- PC：`yudao-ui/yudao-ui-admin-vue3`
- H5：`mobile-h5`

目标是把 [全局 UI 参考图](./README.md) 落地为统一、可维护、可访问、具有明显品牌识别度的 Vue 3 产品界面。

参考图决定视觉语言和页面母版；现有代码、接口契约、权限定义以及权威业务文档决定业务行为。任何图片内容都不得用于修改业务状态机、权限、字段精度、库存副作用或审批规则。

技术栈保持：

- PC：Vue 3、TypeScript、Element Plus、ECharts。
- H5：Vue 3、TypeScript、Vant。
- 协调型动效：GSAP。
- 简单颜色、阴影、焦点和按压过渡：CSS transition。

## 2. 视觉方向

### 2.1 设计主题

主题为“工业项目经营驾驶舱”：明亮、稳重、可信、数据密集但清晰。视觉来自项目进度、资金流、物料流和审批轨迹，而不是通用科技装饰。

唯一签名元素是“金色业务流轨迹”：一条细、低对比、带少量节点的香槟金轨迹，可用于 KPI 卡底部、回款节点或审批流程。它表达资金/物料/流程的可追溯性，不得每张卡都出现。

### 2.2 禁止风格

- 禁止暗色大屏、霓虹发光、赛博科技、玻璃拟态和强烈 3D。
- 禁止把页面做成宣传海报、PPT、组件陈列板或纯概念稿。
- 禁止大面积金色、所有按钮金色或无业务含义的装饰线。
- 禁止 emoji、卡通插画和混杂图标风格。
- 禁止把截图裁剪为 UI 元素，所有界面必须使用真实 DOM、SVG 和图表实现。

## 3. 全局设计令牌

令牌必须集中定义为 CSS Custom Properties/SCSS variables，不得在业务页面重复散落魔法值。

```css
:root {
  --ui-navy-950: #06244a;
  --ui-navy-900: #0b2a55;
  --ui-navy-800: #173f73;
  --ui-blue-600: #2878e8;
  --ui-blue-500: #3488f4;
  --ui-gold-700: #b97712;
  --ui-gold-600: #c88a24;
  --ui-gold-400: #e6b95c;
  --ui-gold-050: #fff7e8;
  --ui-success: #1f9d6a;
  --ui-warning: #e59622;
  --ui-danger: #e34949;
  --ui-info: #2878e8;
  --ui-canvas: #f4f7fb;
  --ui-surface: #ffffff;
  --ui-border: #dde5ef;
  --ui-text: #102a4c;
  --ui-text-secondary: #60738d;
  --ui-text-disabled: #a8b4c3;
  --ui-radius-sm: 8px;
  --ui-radius-md: 12px;
  --ui-radius-lg: 16px;
  --ui-shadow-card: 0 2px 8px rgb(14 42 82 / 6%), 0 12px 30px rgb(14 42 82 / 5%);
  --ui-shadow-float: 0 12px 32px rgb(14 42 82 / 14%);
  --ui-motion-fast: 160ms;
  --ui-motion-base: 240ms;
  --ui-motion-slow: 360ms;
  --ui-ease-out: cubic-bezier(.22, 1, .36, 1);
}
```

使用规则：

- 品牌蓝用于主要操作、链接、进度和主数据系列。
- 香槟金用于品牌标识、当前导航、合同/利润等价值强调和业务流节点。
- 成功、警告、危险色只表达真实状态，不用于装饰。
- 正文对比度应达到 WCAG AA；浅金背景上的文字使用深金或海军蓝。

### 3.1 字体

- 中文正文：`HarmonyOS Sans SC`, `PingFang SC`, `Microsoft YaHei`, sans-serif。
- 数字/金额：优先 `DIN Alternate` 或项目可用的等宽数字特性；必须保证小数点和千分位对齐。
- 页面标题：28–32px / 700。
- 区块标题：16–18px / 600–700。
- 正文和表格：13–14px / 400–500。
- 辅助说明：12px；不得小于 12px。
- KPI 数字：24–32px / 700。

## 4. PC 应用外壳与布局

### 4.1 桌面结构

- 设计基准：1920×1080；必须同时验证 1440×900 和 1280×720。
- 左侧导航：展开态 208–224px，折叠态 64px；深海军蓝背景。
- 顶部工具栏：64px；白色背景；面包屑在左，全局搜索和用户工具在右。
- 内容区：浅灰蓝画布；24px 外边距；16px 卡片间距；12 栅格。
- 页面头：56–64px，包含标题、简短说明、筛选上下文和不超过 3 个主要操作。
- 数据卡圆角 16px，筛选/表格大卡圆角 12–16px。

### 4.2 导航

- 使用金色盾牌作为默认品牌标识；不得直接裁剪参考图 Logo。
- 一级菜单使用 44–48px 行高；当前项使用金色渐变或浅金底，必须保证文字对比度。
- 只有存在真实子菜单时显示展开箭头；展开收起保持用户状态。
- 折叠导航仍需 Tooltip 和可见焦点。

### 4.3 页面母版

#### 驾驶舱

参考 `01`、`02`：页面头 → 6–8 张 KPI 卡 → 3–4 张分析图表 → 1 张宽趋势图 → 风险侧栏 → 经营摘要/建议卡。一个视口内主要图表不超过 5 个，卡片不超过 18 张。

#### 标准列表

参考 `03`、`04`：页面头 → KPI（可选）→ 独立筛选卡 → 数据表 → 分页。详情优先使用右侧 440–520px 抽屉；复杂详情跳转独立路由。

#### 复杂表单

参考 `05`：类型/步骤导航（可选）→ 基础信息 → 明细 → 附件 → 流程预览/预算摘要 → 底部固定操作栏。标签始终可见，不能仅依赖 placeholder。

#### 业务详情

参考 `09`：摘要 KPI → 两列基础信息 → 计划/进度轨迹 → 业务明细 → 附件 → 操作记录。只读字段使用描述布局，不模拟禁用输入框。

#### 审批中心

参考 `06`：左侧 300–340px 待办队列，中部弹性单据正文，右侧 300–340px 流程和意见；通过/驳回/撤回固定在内容底部。审批按钮不因滚动消失。

#### 报表中心

参考 `07`：左侧 180–220px 报表目录，中部指标、筛选、宽表、合计和 1–2 张解释性图表。金额右对齐，合计行固定视觉层级。

### 4.4 卡片、表格和表单

- 卡片使用 1px 冷灰边框和双层轻阴影，不使用强发光。
- KPI 卡最小高度 108px；图标、标签、数字、单位和趋势须形成固定对齐网格。
- 表格表头 40–44px，数据行 44–48px；操作列固定右侧，金额和数量右对齐。
- 筛选控件默认 36–40px 高；主要按钮最小 36×36px。
- 表单控件 40px 高；多行明细必须支持横向滚动或拆分卡片，不能压缩到不可读。
- 删除、冲销、作废和驳回使用危险色，并执行二次确认。
- Skeleton、空数据、搜索无结果、网络错误、无权限、只读和禁用状态必须独立设计。

## 5. H5 布局

- 设计基准：390×844，同时验证 360×800、375×812、430×932。
- 内容左右边距 12px，卡片间距 12px，圆角 14–16px。
- 顶部安全区 + 56px 标题栏；工作台可使用欢迎区，表单页使用紧凑标题栏。
- 底部导航固定 5 项；表单/审批固定操作栏必须包含 `env(safe-area-inset-bottom)`。
- 触控目标不得小于 44×44px；输入和主按钮高度不得小于 48px。
- PC 表格在 H5 必须改造成摘要卡、分组列表或逐项明细。
- 参考 `08` 组织工作台；参考 `10` 组织多段表单、物料明细、上传和流程预览。

## 6. 图标、图表和背景

- 图标统一使用项目现有 SVG/Icon 体系，线宽约 1.8–2px；同一页面禁止混合描边与拟物图标。
- 工业线稿背景只允许出现在登录、驾驶舱和空状态，透明度 2%–5%，不得影响文字。
- ECharts 使用蓝、金、绿为主序列；红色仅表示风险和负向数据。
- 禁止 3D 饼图；环图中心必须显示可解释的总量或金额。
- 图表必须有单位、图例、Tooltip、空数据和窗口 Resize 行为。
- 图表颜色、字体、轴线和 Tooltip 样式必须封装为统一主题。

## 7. 动效规范

### 7.1 原则

- 动效表达“数据载入、业务流转、状态反馈”，不作为无意义装饰。
- 用户操作即时生效；动画不得阻塞查询、保存、提交、审批和页面跳转。
- 一个页面只设置一个主入场编排，避免每个组件各自动画造成眩晕。
- CSS 负责简单 Hover/Focus/Press；GSAP 负责页面入场、错峰、抽屉/队列编排和复杂时间线；ECharts 负责图表绘制和数据过渡。
- 不使用无限循环呼吸、漂浮、闪烁；通知红点不脉冲。

### 7.2 动效参数表

| 场景 | 实现 | 参数 |
|---|---|---|
| 页面主内容入场 | GSAP timeline | `autoAlpha: 0→1`, `y: 16→0`, 280–360ms, `power3.out` |
| KPI 卡错峰 | GSAP stagger | 每张 30–40ms；总时长不超过 650ms |
| KPI 数字递增 | GSAP 对数字代理对象补间 | 650–900ms, `power2.out`；最终值必须来自原始精确数据 |
| 金色业务流轨迹 | SVG/CSS 或 GSAP | 500–700ms，仅主页面首次进入播放一次 |
| 图表首次绘制 | ECharts | 700–1000ms；在 KPI 入场后约 120ms 开始 |
| 图表数据更新 | ECharts `setOption` | 300–500ms，保持图例和坐标稳定 |
| 卡片 Hover | CSS/GSAP | `y: -3px`, 阴影增强，160–180ms |
| 按钮 Press | CSS | `scale(.98)`, 100–120ms；释放即恢复 |
| 筛选展开/收起 | GSAP | `autoAlpha` + `y`, 200–240ms；禁止动画高度导致抖动，优先网格/裁剪方案 |
| 表格刷新 | GSAP + Skeleton | 旧内容 100–140ms 淡出；新行 200–260ms，stagger 20–30ms |
| 详情抽屉 | Element Plus + GSAP/CSS | 遮罩 160–200ms；面板 `xPercent: 8→0`, 280–320ms |
| 弹窗 | Element Plus + CSS/GSAP | `autoAlpha` + `scale: .98→1`, 220–260ms |
| 标签页切换 | CSS/GSAP | 内容 `autoAlpha` + `x: 8→0`, 160–200ms |
| 审批流程当前节点 | GSAP/SVG | 连接线 300–450ms，节点 180–220ms；只在状态变化时播放 |
| 成功反馈 | CSS/GSAP | 勾选描画 260–360ms；Toast 2–3s 后退出 |
| 错误反馈 | CSS | 边框/提示淡入 160ms；禁止强烈左右抖动 |
| H5 底部面板 | Vant + GSAP/CSS | `yPercent: 100→0`, 280–340ms, `power3.out` |
| H5 列表卡 | GSAP | `autoAlpha` + `y: 10→0`, 220–280ms，stagger 25ms，最多首屏 8 项 |
| 路由切换 | GSAP/CSS | 旧页 100ms 淡出，新页 200–240ms 淡入；不做大幅横移 |

### 7.3 推荐的页面编排

PC 驾驶舱首次进入：

1. 页面标题和工具区进入。
2. KPI 卡按左到右错峰进入，同时开始数字递增。
3. 图表卡进入后由 ECharts 绘制数据。
4. 风险侧栏和底部建议卡最后进入。
5. 总编排在约 900ms 内结束；用户可在任意时刻操作。

列表/表单页面不使用完整驾驶舱编排，仅播放页面头、主卡片和首屏数据三段，控制在 500ms 内。

### 7.4 Vue 3 + GSAP 生命周期

动画只能在 DOM 可用后创建。选择器必须限定在当前组件根节点；组件卸载时必须恢复并清理。

```ts
import { onMounted, onUnmounted, ref } from 'vue'
import { gsap } from 'gsap'

const pageRoot = ref<HTMLElement | null>(null)
let media: gsap.MatchMedia | undefined

onMounted(() => {
  if (!pageRoot.value) return

  media = gsap.matchMedia()
  media.add(
    {
      normal: '(prefers-reduced-motion: no-preference)',
      reduced: '(prefers-reduced-motion: reduce)'
    },
    (context) => {
      const { reduced } = context.conditions as { reduced: boolean }
      const cards = pageRoot.value?.querySelectorAll('[data-motion-card]') ?? []

      if (reduced) {
        gsap.set(cards, { autoAlpha: 1, clearProps: 'transform' })
        return
      }

      const timeline = gsap.timeline({
        defaults: { duration: 0.32, ease: 'power3.out' }
      })
      timeline.from(cards, {
        autoAlpha: 0,
        y: 16,
        stagger: 0.035,
        clearProps: 'transform,opacity,visibility'
      })

      return () => timeline.kill()
    },
    pageRoot.value
  )
})

onUnmounted(() => {
  media?.revert()
})
```

实现要求：

- 不在 `setup` 顶层、渲染函数或 Watcher 中无界创建 Tween。
- 不使用无作用域的 `.card`、`.row` 等全局选择器。
- 可重复交互使用 `overwrite: 'auto'`，避免 Hover/Press Tween 堆积。
- 多步骤编排使用 `gsap.timeline()` 与位置参数，不用多个 `delay` 拼接。
- 路由离开、抽屉关闭和组件卸载必须 `revert()`/`kill()`。
- ECharts 容器入场由 GSAP 负责，图形绘制由 ECharts 负责；禁止双方同时缩放图形造成双重动画。

### 7.5 数字动画与精度

- 金额和数量的最终展示值必须来自接口原始值，使用既有 BigDecimal/Long 安全转换和格式化逻辑。
- GSAP 只能补间展示代理值，不能把补间中的浮点值写回业务状态。
- 动画结束时强制渲染原始精确字符串，避免金额尾差。
- 新旧数据相同不重复播放数字动画；表格金额不逐单元格滚动。

### 7.6 Reduced Motion

必须同时提供 CSS 与 JavaScript 降级：

```css
@media (prefers-reduced-motion: reduce) {
  *, *::before, *::after {
    scroll-behavior: auto !important;
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
    transition-duration: 0.01ms !important;
  }
}
```

减少动态时：

- 元素直接出现在最终位置，不做位移、缩放和数字滚动。
- 图表允许短暂淡入，但不做长时间路径绘制。
- 抽屉、弹窗和底部面板保留即时显隐，不影响焦点管理。

### 7.7 性能预算

- 动画优先使用 `x`、`y`、`scale`、`autoAlpha`；避免 `top`、`left`、`width`、`height`、`margin`。
- `will-change` 只用于确实会动画的元素，结束后移除或 `clearProps`。
- 首屏同时动画的 DOM 元素建议不超过 40；长表格只动画首屏可见行。
- 不为每一行创建 ScrollTrigger；业务后台默认不使用滚动视差。
- 目标 60fps；常用 PC/H5 设备上不应出现持续掉帧、滚动卡顿和输入延迟。
- 页面隐藏或路由离开时停止非必要 Tween，图表 Resize 进行防抖。

## 8. 响应式规则

- `≥1440px`：完整导航与 12 栅格；驾驶舱 KPI 可 8 列。
- `1280–1439px`：压缩内容间距至 16–20px；KPI 可 4 列换行；风险栏不得挤压图表文字。
- `<1280px` PC：允许折叠导航；详情侧栏改抽屉；宽表横向滚动，不压缩列文字。
- H5 使用独立布局组件，不通过 PC CSS 断点强行缩小。
- 缩放和窗口调整后，图表、抽屉、固定操作栏和 Safe Area 必须重新计算。

## 9. 状态、可访问性与文案

- 所有交互元素具有可见 `:focus-visible`，键盘顺序与视觉顺序一致。
- 状态不能只靠颜色，必须同时使用文字或图标。
- 错误信息说明具体字段与修复方式；提交失败保留已填写内容。
- 空状态提供与权限一致的下一步操作；无权限状态不伪装为空数据。
- Hover 才能看到的信息必须同时可通过键盘聚焦或点击获得。
- Toast、Dialog、Drawer 保持正确焦点进入与返回；动画不得破坏焦点。
- 界面文案使用业务人员理解的主动表达，同一动作在按钮、确认框和成功提示中保持同名。

## 10. 组件与代码边界

建议按职责拆分：

- 基础视觉：`AppPageHeader`、`MetricCard`、`StatusTag`、`FilterCard`、`DataCard`。
- 业务结构：`ProjectSummary`、`ContractPaymentTrack`、`ApprovalTimeline`、`AttachmentList`。
- 图表：统一主题、Tooltip、空态和 Resize composable。
- 动效：轻量 `usePageMotion`/`useCountMotion` composable；不得把业务状态机写进动效模块。
- PC 和 H5 复用令牌与数据格式化，不强行共用布局组件。

禁止创建万能页面组件或在单文件中堆叠导航、业务表单、审批、图表和动画。动画只观察已确定的 UI 状态，不决定权限、审批结果、库存阈值和路由逻辑。

## 11. 开发与验收顺序

1. 提取令牌和应用外壳。
2. 实现 KPI、筛选、数据卡、状态标签、图表主题和动效基础设施。
3. 优先落地经营驾驶舱、项目台账、费用申请、审批中心、H5 首页和 H5 领料申请。
4. 截图评审通过后，再组合实现其余业务页面。
5. 每批运行已有单元/组件测试、构建检查和真实 UI 验收。

视觉验收至少包含：

- PC：1920×1080、1440×900、1280×720。
- H5：390×844、360×800、430×932。
- 正常、加载、空、错误、无权限、只读、校验失败和危险确认状态。
- 正常动态与 `prefers-reduced-motion: reduce` 两种模式。
- 对照相应参考图检查导航、信息密度、卡片层级、字号、金色使用比例和可读性。

## 12. 完成定义

页面只有同时满足以下条件才算完成：

- 业务字段、权限、状态和精度符合现有实现与权威文档。
- 页面能够明确映射到本规范的一个母版，且视觉与参考图一致。
- 动画遵守参数、生命周期、性能和 reduced-motion 要求。
- 主要操作可通过键盘或触控完成，焦点和错误反馈正确。
- 目标视口无截断、遮挡、横向溢出（允许明确设计的宽表滚动）和不可读文字。
- 提供真实页面截图与验证结果，而不是只报告代码完成。
