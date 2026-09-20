# PC 成品出库创建编号兼容 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 修复创建成品出库草稿成功后，安全整数型 Long 编号被前端误判为无效的问题。

**Architecture:** 保持后端及请求封装不变，只扩展成品出库 API 边界的 `normalizePositiveLong`。数字仅在为安全正整数时转换为十进制字符串，其余现有字符串校验继续保留。

**Tech Stack:** Vue 3、TypeScript、Vite

---

### Task 1: 编号标准化修复

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/api/project/productOutbound/index.ts:6-10`

- [ ] **Step 1: 最小实现**

将标准化入口改为：

```ts
export const normalizePositiveLong = (value: unknown) => {
  const normalized = typeof value === 'number'
    ? Number.isSafeInteger(value) && value > 0 ? String(value) : ''
    : typeof value === 'string' ? value.trim().replace(/^0+/, '') : ''
  if (!normalized || !POSITIVE_LONG_PATTERN.test(normalized)) return undefined
  if (normalized.length === LONG_MAX.length && normalized > LONG_MAX) return undefined
  return normalized
}
```

- [ ] **Step 2: 验证模块和差异**

Run: `Invoke-WebRequest -UseBasicParsing 'http://127.0.0.1:5173/src/api/project/productOutbound/index.ts'`

Expected: HTTP 200；随后源码检查确认 number 分支只接受安全正整数，`git diff --check` 无错误。按 `docs/MANUAL_ACCEPTANCE_TASKS.md` 的手动验收规则，不新增或运行自动测试。

- [ ] **Step 3: 更新 MAT-021 状态并提交目标改动**

将 `docs/MANUAL_ACCEPTANCE_TASKS.md` 中 MAT-021 更新为“已修复，待手验”，记录源码检查与 Vite 模块证据，仅暂存本任务文件并提交。
