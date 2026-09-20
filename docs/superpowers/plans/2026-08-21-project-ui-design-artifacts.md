# Project UI Design Artifacts Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Produce deterministic, high-fidelity PNG design screens and a frontend implementation prompt for every approved PC and mobile business surface without modifying production frontend code.

**Architecture:** Build a standalone HTML/CSS/JavaScript design renderer under `outputs/ui-design/`. Screen definitions are data-driven and render through a small set of PC and mobile templates; a validation script checks coverage, and bundled Playwright captures each screen at its approved viewport. This keeps text, tables, spacing, and route coverage deterministic while isolating the design artifact from the Vue applications.

**Tech Stack:** HTML5, CSS custom properties, vanilla JavaScript, bundled Playwright/Chromium, Node.js; target implementation guidance for Vue 3, Element Plus, Vant, ECharts, and GSAP.

---

### Task 1: Scaffold the standalone renderer and coverage contract

**Files:**
- Create: `outputs/ui-design/source/index.html`
- Create: `outputs/ui-design/source/screen-data.js`
- Create: `outputs/ui-design/source/app.js`
- Create: `outputs/ui-design/scripts/validate.cjs`

- [ ] **Step 1: Write the failing coverage validator**

Create a validator that imports screen data and asserts exact IDs for 25 current PC screens, 5 approved planned PC screens, 20 mobile screens, and 3 specification/state boards.

```javascript
const assert = require('node:assert/strict')
const { pcScreens, plannedPcScreens, mobileScreens, boards } = require('../source/screen-data.cjs')

assert.equal(pcScreens.length, 25)
assert.equal(plannedPcScreens.length, 5)
assert.equal(mobileScreens.length, 20)
assert.equal(boards.length, 3)
assert.equal(new Set([...pcScreens, ...plannedPcScreens, ...mobileScreens, ...boards].map((x) => x.id)).size, 53)
console.log('screen coverage: 53/53')
```

- [ ] **Step 2: Run the validator and verify RED**

Run: `node outputs/ui-design/scripts/validate.cjs`  
Expected: failure because `screen-data.cjs` does not exist.

- [ ] **Step 3: Add the HTML shell and complete screen manifest**

The page reads `?screen=<id>` and mounts a single `.design-frame`. The manifest exports four arrays and includes `id`, `title`, `subtitle`, `template`, `domain`, `status`, `metrics`, `filters`, `columns`, `rows`, `sections`, and `actions` as applicable.

- [ ] **Step 4: Run the validator and verify GREEN**

Run: `node outputs/ui-design/scripts/validate.cjs`  
Expected: `screen coverage: 53/53`.

### Task 2: Implement visual tokens and reusable design primitives

**Files:**
- Create: `outputs/ui-design/source/styles.css`
- Modify: `outputs/ui-design/source/app.js`
- Create: `outputs/ui-design/scripts/dom-contract.cjs`

- [ ] **Step 1: Write the DOM contract**

Assert that rendering a representative list produces a shell, sidebar, page hero, metric cards, filter card, data card, table, and action buttons; assert that a mobile form produces mobile header, section cards, fields, uploader, bottom action bar, and bottom tabs.

```javascript
const required = ['app-shell', 'sidebar', 'page-hero', 'metric-card', 'filter-card', 'data-card', 'data-table']
for (const token of required) assert.match(pcHtml, new RegExp(`class="[^"]*${token}`))
```

- [ ] **Step 2: Run the contract and verify RED**

Run: `node outputs/ui-design/scripts/dom-contract.cjs`  
Expected: failure because primitives are absent.

- [ ] **Step 3: Implement the primitives**

Define navy/gold tokens, 12-column PC grid, 224px/72px navigation, 64px top bar, 18px cards, compact tables, sectioned forms, approval timeline, chart mockups built with CSS/SVG, mobile card lists, upload tiles, fixed action bars, skeletons, empty/error/permission states, and industrial line-art backgrounds using CSS gradients and inline SVG only.

- [ ] **Step 4: Run contracts**

Run: `node outputs/ui-design/scripts/dom-contract.cjs`  
Expected: `DOM contracts: pass`.

### Task 3: Render all PC business screens

**Files:**
- Modify: `outputs/ui-design/source/screen-data.cjs`
- Modify: `outputs/ui-design/source/app.js`

- [ ] **Step 1: Add dashboard and standard list/detail/form templates**

Implement renderers for `dashboard`, `list`, `form`, `detail`, `approval`, `report`, and `config`. Each renderer uses the same shell and card primitives; screen data supplies only business-specific labels and content.

- [ ] **Step 2: Populate 25 current PC screens**

Add exact entries for dashboard, project, contract, cost apply/ledger, delivery signoff, dispatch history, material/inbound/requisition, five outsourcing pages, plan approval, process handover/task, product outbound, quality acceptance, report, rework, stock ledger, technical preparation, and work report.

- [ ] **Step 3: Populate five approved planned PC screens**

Add acceptance workflow, warranty/after-sales, BPM mapping, Qwen/threshold configuration, and AI analysis. Render a visible `已批准规划` badge and do not label them implemented.

- [ ] **Step 4: Validate coverage**

Run: `node outputs/ui-design/scripts/validate.cjs`  
Expected: `screen coverage: 53/53`.

### Task 4: Render all mobile H5 screens

**Files:**
- Modify: `outputs/ui-design/source/screen-data.cjs`
- Modify: `outputs/ui-design/source/app.js`

- [ ] **Step 1: Implement mobile templates**

Implement `mobile-login`, `mobile-dashboard`, `mobile-list`, `mobile-detail`, `mobile-form`, and `mobile-approval` using a 390×844 layout, safe areas, 44px targets, bottom navigation, status chips, upload cards, and sticky primary actions.

- [ ] **Step 2: Populate 20 route screens**

Add login, home, AI insights, process list/detail/handover, acceptance/inbound, contract list/detail, work report create/list, apply list/cost/material, approval list/detail, outbound, delivery signoff, and rework.

- [ ] **Step 3: Validate mobile contracts**

Run: `node outputs/ui-design/scripts/dom-contract.cjs`  
Expected: `DOM contracts: pass`.

### Task 5: Add motion and state specification boards

**Files:**
- Modify: `outputs/ui-design/source/screen-data.cjs`
- Modify: `outputs/ui-design/source/app.js`
- Modify: `outputs/ui-design/source/styles.css`

- [ ] **Step 1: Add deterministic motion hooks**

Use CSS keyframes in the design preview for card entry, count-up proxy, chart drawing, row update highlight, drawer/dialog transitions, and mobile bottom-sheet motion. Add `@media (prefers-reduced-motion: reduce)` that removes displacement, scale, stagger, and count animation.

- [ ] **Step 2: Add three boards**

Create `board-visual-system`, `board-motion-system`, and `board-states`, showing tokens/components; exact durations/eases; loading/empty/error/no-permission/read-only/danger states.

- [ ] **Step 3: Verify reduced-motion CSS**

Run: `rg -n "prefers-reduced-motion|animation: none|transition-duration" outputs/ui-design/source/styles.css`  
Expected: all three patterns present.

### Task 6: Write the frontend development prompt and handoff

**Files:**
- Create: `outputs/ui-design/frontend-development-prompt.md`
- Create: `outputs/ui-design/README.md`

- [ ] **Step 1: Write the prompt**

The prompt must name the current Vue 3/Element Plus/Vant/ECharts stack, recommend GSAP for coordinated motion, list token values, define PC/H5 templates, state handling, permissions, BigDecimal/Long preservation, component boundaries, animation cleanup, `prefers-reduced-motion`, and route-by-route coverage. It must explicitly prohibit changes to backend rules and generic demo modules.

- [ ] **Step 2: Write the artifact README**

Document how to open a screen (`index.html?screen=<id>` through a local server), how to validate coverage, where PNGs are stored, viewport sizes, and which screens are planned rather than currently implemented.

- [ ] **Step 3: Scan for placeholders**

Run: `rg -n "TBD|TODO|待定|placeholder" outputs/ui-design`  
Expected: no matches.

### Task 7: Capture PNGs and perform visual QA

**Files:**
- Create: `outputs/ui-design/scripts/capture.cjs`
- Create: `outputs/ui-design/renders/pc/*.png`
- Create: `outputs/ui-design/renders/mobile/*.png`
- Create: `outputs/ui-design/renders/boards/*.png`
- Create: `outputs/ui-design/manifest.json`

- [ ] **Step 1: Implement the capture script**

Use bundled Playwright from `CODEX_NODE_MODULES`. Start Chromium, load the local HTTP server, set 1920×1080 for PC/boards and 390×844 for mobile, disable animation after the settled preview state, capture one PNG per screen, and record width, height, file size, and SHA-256 in `manifest.json`.

```javascript
const { chromium } = require(require('node:path').join(process.env.CODEX_NODE_MODULES, 'playwright'))
const browser = await chromium.launch({ headless: true })
```

- [ ] **Step 2: Start the local renderer**

Run: `python -m http.server 4178 --directory outputs/ui-design/source`  
Expected: server listens on `127.0.0.1:4178`.

- [ ] **Step 3: Capture all screens**

Run: `$env:CODEX_NODE_MODULES='C:\Users\11242\.cache\codex-runtimes\codex-primary-runtime\dependencies\node\node_modules'; node outputs/ui-design/scripts/capture.cjs`  
Expected: `captured 53/53 screens` and exit 0.

- [ ] **Step 4: Validate PNG dimensions and hashes**

Run: `node outputs/ui-design/scripts/validate.cjs --renders`  
Expected: `render validation: 53/53` with no missing or zero-byte files.

- [ ] **Step 5: Visually inspect representative outputs**

Inspect visual-system board, PC dashboard, PC project list, PC complex form, PC approval center, mobile home, mobile form, and mobile approval. Confirm no clipping, overlap, unreadable text, accidental dark theme, missing gold accents, or viewport overflow. Permit at most two targeted correction rounds.

- [ ] **Step 6: Final verification**

Run: `git diff --check -- outputs/ui-design docs/superpowers/plans/2026-08-21-project-ui-design-artifacts.md`  
Expected: no whitespace errors. Confirm production paths `yudao-ui/yudao-ui-admin-vue3/src` and `mobile-h5/src` are unchanged.
