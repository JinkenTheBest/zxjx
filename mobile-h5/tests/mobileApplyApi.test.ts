import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

import { describe, expect, expectTypeOf, it, vi } from 'vitest'

import type {
  ApiId,
  CostApply,
  MaterialRequisition,
  MaterialRequisitionCreateReq,
  MaterialRequisitionItemReq
} from '@/api/mobileApply'

const mobileH5Root = resolve(dirname(fileURLToPath(import.meta.url)), '..')

vi.mock('@/utils/request', () => ({
  request: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn()
  }
}))

describe('mobile apply and approval api', () => {
  it('keeps cost response amounts as strings while Long IDs remain mixed boundary values', () => {
    expectTypeOf<CostApply['amount']>().toEqualTypeOf<string>()
    expectTypeOf<CostApply['id']>().toEqualTypeOf<ApiId>()
    expectTypeOf<CostApply['planApprovalId']>().toEqualTypeOf<ApiId | undefined>()
    expectTypeOf<ApiId>().toEqualTypeOf<string | number>()
  })

  it('keeps material Long and Decimal request/response boundaries as strings', () => {
    expectTypeOf<MaterialRequisitionCreateReq['projectId']>().toEqualTypeOf<string>()
    expectTypeOf<MaterialRequisitionItemReq['materialId']>().toEqualTypeOf<string>()
    expectTypeOf<MaterialRequisitionItemReq['qty']>().toEqualTypeOf<string>()
    expectTypeOf<MaterialRequisitionItemReq['unitPrice']>().toEqualTypeOf<string | undefined>()
    expectTypeOf<MaterialRequisition['id']>().toEqualTypeOf<string>()
    expectTypeOf<NonNullable<MaterialRequisition['items']>[number]['amount']>().toEqualTypeOf<string | undefined>()
  })

  it('uses project application and approval endpoints', async () => {
    const { request } = await import('@/utils/request')
    const mobileApply = await import('@/api/mobileApply')
    const {
      approveApprovalTask,
      createCostApply,
      createMaterialRequisition,
      getApprovalDonePage,
      getApprovalTaskDetail,
      getApprovalTodoPage,
      getCostApply,
      getCostApplyPage,
      getCostApplyVersionChain,
      getMaterialRequisition,
      getMaterialRequisitionPage,
      getMaterialRequisitionVersionChain,
      rejectApprovalTask,
      submitCostApply,
      submitMaterialRequisition
    } = mobileApply

    const costPayload = {
      applyNo: 'FY-2026-001',
      projectId: '9007199254740993',
      costType: 'transport',
      amount: '0.10',
      occurDate: '2026-07-01',
      description: 'Project transport'
    }
    const materialPayload = {
      requisitionNo: 'LL-2026-001',
      projectId: '10',
      reason: 'Repair use',
      items: [{ materialId: '100', qty: '2', unitPrice: '5', remark: 'Oil' }]
    }

    await getCostApplyPage({ pageNo: 1, pageSize: 20, approvalStatus: 'draft' })
    await getCostApply('9007199254740993')
    await createCostApply(costPayload)
    await submitCostApply('9007199254740993')
    await getCostApplyVersionChain('9007199254740993')
    await getMaterialRequisitionPage({ pageNo: 1, pageSize: 20, approvalStatus: 'approved' })
    await getMaterialRequisition('22')
    await createMaterialRequisition(materialPayload)
    await submitMaterialRequisition('22')
    await getMaterialRequisitionVersionChain('22')
    await getApprovalTodoPage({ pageNo: 1, pageSize: 20, applicationType: 'cost_apply' })
    await getApprovalDonePage({ pageNo: 1, pageSize: 20 })
    await getApprovalTaskDetail('process-1', 'task-1')
    await approveApprovalTask({ id: 'task-1', reason: 'Agree' })
    await rejectApprovalTask({ id: 'task-2', reason: 'Need changes' })

    expect(request.get).toHaveBeenNthCalledWith(1, {
      url: '/project/mobile/cost-apply/page',
      params: { pageNo: 1, pageSize: 20, approvalStatus: 'draft' }
    })
    expect(request.get).toHaveBeenNthCalledWith(2, {
      url: '/project/mobile/cost-apply/get',
      params: { id: '9007199254740993' }
    })
    expect(request.post).toHaveBeenNthCalledWith(1, {
      url: '/project/mobile/cost-apply/create',
      data: costPayload
    })
    expect(request.post).toHaveBeenNthCalledWith(2, {
      url: '/project/mobile/cost-apply/submit',
      data: { id: '9007199254740993' }
    })
    expect(request.get).toHaveBeenNthCalledWith(3, {
      url: '/project/mobile/cost-apply/version-chain',
      params: { id: '9007199254740993' }
    })
    expect(request.get).toHaveBeenNthCalledWith(4, {
      url: '/project/mobile/material-requisition/page',
      params: { pageNo: 1, pageSize: 20, approvalStatus: 'approved' }
    })
    expect(request.get).toHaveBeenNthCalledWith(5, {
      url: '/project/mobile/material-requisition/get',
      params: { id: '22' }
    })
    expect(request.post).toHaveBeenNthCalledWith(3, {
      url: '/project/mobile/material-requisition/create',
      data: materialPayload
    })
    expect(request.post).toHaveBeenNthCalledWith(4, {
      url: '/project/mobile/material-requisition/submit',
      data: { id: '22' }
    })
    expect(request.get).toHaveBeenNthCalledWith(6, {
      url: '/project/mobile/material-requisition/version-chain',
      params: { id: '22' }
    })
    expect(request.get).toHaveBeenNthCalledWith(7, {
      url: '/project/approval/task/todo-page',
      params: { pageNo: 1, pageSize: 20, applicationType: 'cost_apply' }
    })
    expect(request.get).toHaveBeenNthCalledWith(8, {
      url: '/project/approval/task/done-page',
      params: { pageNo: 1, pageSize: 20 }
    })
    expect(request.get).toHaveBeenNthCalledWith(9, {
      url: '/project/approval/task/detail',
      params: { processInstanceId: 'process-1', taskId: 'task-1' }
    })
    expect(request.put).toHaveBeenNthCalledWith(1, {
      url: '/project/approval/task/approve',
      data: { id: 'task-1', reason: 'Agree' }
    })
    expect(request.put).toHaveBeenNthCalledWith(2, {
      url: '/project/approval/task/reject',
      data: { id: 'task-2', reason: 'Need changes' }
    })
    expect(Object.keys(mobileApply).sort()).toEqual([
      'approveApprovalTask',
      'createCostApply',
      'createMaterialRequisition',
      'getApprovalDonePage',
      'getApprovalTaskDetail',
      'getApprovalTodoPage',
      'getCostApply',
      'getCostApplyPage',
      'getCostApplyVersionChain',
      'getMaterialRequisition',
      'getMaterialRequisitionPage',
      'getMaterialRequisitionVersionChain',
      'rejectApprovalTask',
      'submitCostApply',
      'submitMaterialRequisition'
    ])
  })

  it('keeps frozen withdraw and delete operations out of api urls and entry pages', () => {
    const apiSource = readFileSync(resolve(mobileH5Root, 'src/api/mobileApply.ts'), 'utf8')
    const entryPageSources = [
      readFileSync(resolve(mobileH5Root, 'src/views/ApplyListPage.vue'), 'utf8'),
      readFileSync(resolve(mobileH5Root, 'src/views/ApprovalDetailPage.vue'), 'utf8')
    ]
    const frozenOperationPath = /['"`][^'"`]*\/(?:cancel|delete|remove|revoke|withdraw)(?:\/|['"`])/i

    expect(apiSource).not.toMatch(frozenOperationPath)
    for (const pageSource of entryPageSources) {
      expect(pageSource).not.toMatch(/from\s+['"](?:@\/utils\/request|axios)['"]/)
      expect(pageSource).not.toMatch(/(?:fetch|XMLHttpRequest|\$fetch)\s*\(/)
      expect(pageSource).not.toMatch(/import\s*\(\s*['"][^'"]*(?:request|axios)[^'"]*['"]\s*\)/)
      expect(pageSource).not.toMatch(frozenOperationPath)
    }
  })
})
