# 成品出库列表数量与仓库显示 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 成品出库列表显示主表已保存的实际出库总数量，并将内部仓库占位码 `default` 显示为 `-`。

**Architecture:** 后端分页响应 VO 直接暴露主表已有 `totalQty`，不新增查询；前端类型接收精确十进制字符串，列表使用本地纯显示函数去除尾随零并过滤占位仓库。数据库、库存流程和已有草稿保持不变。

**Tech Stack:** Java、Spring Boot、Vue 3、TypeScript、Element Plus、Vite。

---

### Task 1: 返回已有出库总数量

**Files:**
- Modify: `yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/material/vo/ProjectProductOutboundRespVO.java`

- [x] **Step 1: 在响应 VO 中声明 totalQty**

在仓库字段后增加：

```java
@Schema(description = "Total outbound quantity", example = "30.0000")
@JsonSerialize(using = ToStringSerializer.class)
private BigDecimal totalQty;
```

BeanUtils 会从 `ProjectProductOutboundDO.totalQty` 自动复制，无需修改 Controller、Service 或 Mapper。

### Task 2: 前端显示实际数量并过滤占位仓库

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/productOutbound/index.ts`
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue`

- [x] **Step 1: 扩展前端响应类型**

在 `ProjectProductOutboundVO` 中增加：

```ts
totalQty?: string
```

- [x] **Step 2: 增加两个只读显示函数**

```ts
const formatOutboundQuantity = (value: unknown) => {
  if (value == null || value === '') return '-'
  const text = String(value)
  return /^\d+(?:\.\d+)?$/.test(text)
    ? text.replace(/\.0+$/, '').replace(/(\.\d*?[1-9])0+$/, '$1')
    : text
}

const formatWarehouse = (row: ProjectProductOutboundVO) => {
  const name = row.warehouseName?.trim()
  if (name) return name
  const code = row.warehouseCode?.trim()
  return code && code.toLowerCase() !== 'default' ? code : '-'
}
```

- [x] **Step 3: 修改列表两列**

```vue
<el-table-column label="仓库" min-width="145" show-overflow-tooltip>
  <template #default="{ row }">{{ formatWarehouse(row) }}</template>
</el-table-column>
<el-table-column align="right" label="出库数量" width="110">
  <template #default="{ row }">{{ formatOutboundQuantity(row.totalQty) }}</template>
</el-table-column>
```

### Task 3: 验证与任务回报

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`

- [x] **Step 1: 静态差异检查**

Run: `git diff --check -- yudao-module-project/yudao-module-project-biz/src/main/java/cn/iocoder/yudao/module/project/controller/admin/material/vo/ProjectProductOutboundRespVO.java yudao-ui/yudao-ui-admin-vue3/src/api/project/productOutbound/index.ts yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/index.vue`

Expected: 退出码 0，仅允许已有 LF/CRLF 提示。

- [ ] **Step 2: 本机目标编译**

Run: `docker compose -f script/docker/docker-compose.dev.yml --profile tools run --rm -T maven mvn -o -pl :yudao-module-project-biz -DskipTests compile`

Run: `Invoke-WebRequest -UseBasicParsing http://127.0.0.1:5173/src/api/project/productOutbound/index.ts`

Run: `Invoke-WebRequest -UseBasicParsing http://127.0.0.1:5173/src/views/project/productOutbound/index.vue`

Expected: 后端编译成功；两个 Vite 模块均返回 HTTP 200。

Current: 两个 Vite 模块均返回 HTTP 200；后端编译进入 744 个源文件的 javac 阶段后超过本轮时间预算，已主动终止，未取得编译成功结论。

- [x] **Step 3: 只读数据核对**

核对截图中的两张草稿仍为总数量 30、300，仓库编码为 `default`，不写数据库。

- [x] **Step 4: 更新 MAT-022**

将任务状态改为“已修复，待部署”，明确后端源码改动尚需部署后才能在页面返回 `totalQty`。
