import { readFile } from 'node:fs/promises'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'

const readSource = (file: string) => readFile(resolve(process.cwd(), file), 'utf8')

describe('MAT-062 project-level acceptance contract', () => {
  it('creates applications with projectId and no process-task eligibility endpoint', async () => {
    const api = await readSource('src/api/mobileAcceptance.ts')
    expect(api).toContain('export interface AcceptanceApplicationCreateReq')
    expect(api).toMatch(/AcceptanceApplicationCreateReq \{[\s\S]*?projectId: string/)
    expect(api).not.toContain('getAcceptanceEntryEligibility')
    expect(api).not.toContain('/acceptance-record/entry-eligible')
  })

  it('uses a project selector and removes the acceptance action from process detail', async () => {
    const applicationPage = await readSource('src/views/AcceptanceApplicationPage.vue')
    const processDetail = await readSource('src/views/ProcessDetailPage.vue')
    expect(applicationPage).toContain('<ProjectSelectField v-model="selectedProjectId"')
    expect(applicationPage).toContain('projectId: selectedProjectId.value')
    expect(applicationPage).not.toContain('selectedProcessTaskId')
    expect(processDetail).not.toContain('aria-label="申请验收"')
    expect(processDetail).not.toContain('getAcceptanceEntryEligibility')
    expect(processDetail).toContain('>新增报工</van-button>')
    expect(processDetail).toContain('openReport')
  })
})
