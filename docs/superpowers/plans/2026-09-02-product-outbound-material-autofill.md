# Product Outbound Material Autofill Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make PC product-outbound item fields populate and lock from the selected material archive while preserving editable fields whose archive values are empty.

**Architecture:** Keep the behavior inside `ProductOutboundForm.vue`: consume the complete `ProjectMaterialVO` already emitted by `MaterialSelect`, map four known fields, and store the selected archive only as transient row state. The existing payload builder whitelists persisted fields, so no API or backend change is needed.

**Tech Stack:** Vue 3 SFC, TypeScript, Element Plus, existing `MaterialSelect` component

---

### Task 1: Wire material archive autofill into the outbound row

**Files:**
- Modify: `yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue:34-40,106-137,180-190`
- Test: none; the user explicitly requested direct manual acceptance and no automated component test changes for `MAT-013`

- [x] **Step 1: Subscribe to the selector's material event**

Change the material cell to pass the complete material record into the row handler:

```vue
<MaterialSelect
  v-model="row.materialId"
  :data-field="`items.${$index}.materialId`"
  placeholder="请选择或检索物料"
  @change="handleOutboundMaterialChange(row, $event)"
/>
```

- [x] **Step 2: Mark archive-backed inputs read-only**

Keep the existing required markers on `物料 *`、`产品名称 *`、`数量 *`. Add `:disabled` only to the four archive-backed inputs:

```vue
:disabled="isMaterialFieldLocked(row, 'materialName')"
:disabled="isMaterialFieldLocked(row, 'specModel')"
:disabled="isMaterialFieldLocked(row, 'unit')"
:disabled="isMaterialFieldLocked(row, 'referencePrice')"
```

- [x] **Step 3: Add transient row state and deterministic mapping**

Import the material type, extend the local editable row, and add local helpers:

```ts
import type { ProjectMaterialVO } from '@/api/project/material'

type EditableOutboundItem = Omit<ProjectProductOutboundRespItemVO, 'materialId' | 'outboundId'> & {
  materialId?: string
  outboundId?: string
  selectedMaterial?: ProjectMaterialVO
}

type MaterialAutofillField = 'materialName' | 'specModel' | 'unit' | 'referencePrice'
const materialFieldValue = (material: ProjectMaterialVO | undefined, field: MaterialAutofillField) => {
  const value = material?.[field]
  return value == null ? '' : String(value).trim()
}
const isMaterialFieldLocked = (row: EditableOutboundItem, field: MaterialAutofillField) =>
  Boolean(materialFieldValue(row.selectedMaterial, field))
const handleOutboundMaterialChange = (row: EditableOutboundItem, material?: ProjectMaterialVO) => {
  row.selectedMaterial = material
  if (!material) return
  const fields = [
    ['materialName', 'productName'],
    ['specModel', 'specModel'],
    ['unit', 'unit'],
    ['referencePrice', 'unitPrice']
  ] as const
  for (const [source, target] of fields) {
    const value = materialFieldValue(material, source)
    if (value) row[target] = value
  }
}
```

- [x] **Step 4: Check the surgical diff**

Run:

```powershell
git diff --check -- yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue
git diff -- yudao-ui/yudao-ui-admin-vue3/src/views/project/productOutbound/ProductOutboundForm.vue
```

Expected: no whitespace errors; diff contains only event wiring, four disabled bindings, the type import, transient property, and local mapping helpers in addition to the user's pre-existing selector change.

### Task 2: Verify module loading and hand off manual acceptance

**Files:**
- Modify: `docs/MANUAL_ACCEPTANCE_TASKS.md`
- Do not modify: `yudao-ui/yudao-ui-admin-vue3/tests/project/o7-pc-product-outbound.test.mjs`

- [x] **Step 1: Verify the changed SFC compiles through the existing Vite module graph**

Use the already-running PC Vite server at `http://127.0.0.1:5173` if available, requesting the changed SFC module. If no server is running, report that module verification was not executed rather than starting a deployment build.

Expected: HTTP 200/module transform succeeds with no TypeScript/Vue compilation error.

- [x] **Step 2: Mark `MAT-013` ready for manual acceptance**

After static/module verification, change only the `MAT-013` status and evidence cell to:

```text
`已修复，待手验` | 物料档案中的产品名称、规格型号、单位和参考单价已自动回填并锁定；档案空字段保留原输入且可编辑；物料、产品名称和数量保留必填 `*`；按用户要求未新增或运行自动组件测试
```

- [x] **Step 3: Give the user the direct acceptance path**

Ask the user to open a new or editable product-outbound draft, select one complete material and one material with missing archive fields, then verify the four mappings, lock states, and required markers. Do not claim these browser interactions passed until the user confirms them.
