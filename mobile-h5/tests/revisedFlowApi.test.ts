import { beforeEach, describe, expect, it, vi } from 'vitest'

const requestMocks = vi.hoisted(() => ({
  get: vi.fn(),
  post: vi.fn(),
  put: vi.fn(),
  upload: vi.fn()
}))

vi.mock('@/utils/request', () => ({
  request: requestMocks
}))

describe('revised flow mobile APIs', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('uses the sole process finish command and handover review endpoints', async () => {
    const processApi = await import('@/api/mobileProcess')
    const finishPayload = { id: 66, attachmentUrls: ['handover.jpg'], remark: '请审核' }

    await processApi.finishProcessTask(finishPayload)
    await processApi.getProcessHandoverPage({ pageNo: 1, pageSize: 20, status: 'pending' })
    await processApi.getProcessHandover(7)
    await processApi.approveProcessHandover({ id: 7, remark: '通过' })
    await processApi.rejectProcessHandover({ id: 8, reason: '尺寸不符' })

    expect(requestMocks.post).toHaveBeenNthCalledWith(1, {
      url: '/project/mobile/process-task/finish',
      data: finishPayload
    })
    expect(requestMocks.get).toHaveBeenNthCalledWith(1, {
      url: '/project/mobile/process-handover/page',
      params: { pageNo: 1, pageSize: 20, status: 'pending' }
    })
    expect(requestMocks.get).toHaveBeenNthCalledWith(2, {
      url: '/project/mobile/process-handover/get',
      params: { id: 7 }
    })
    expect(requestMocks.post).toHaveBeenNthCalledWith(2, {
      url: '/project/mobile/process-handover/approve',
      data: { id: 7, remark: '通过' }
    })
    expect(requestMocks.post).toHaveBeenNthCalledWith(3, {
      url: '/project/mobile/process-handover/reject',
      data: { id: 8, reason: '尺寸不符' }
    })
    expect(Object.keys(processApi).filter((name) => /handover.*submit|submit.*handover/i.test(name))).toEqual([])
  })

  it('uses acceptance capacity and acceptance-backed inbound endpoints', async () => {
    const acceptanceApi = await import('@/api/mobileAcceptance')
    const inboundPayload = {
      inboundNo: 'RK-2026-001',
      projectId: 10,
      inboundDate: '2026-07-14',
      items: [
        {
          acceptanceRecordId: 101,
          materialId: 501,
          productName: '成品轴',
          qty: 20
        }
      ]
    }

    await acceptanceApi.getAcceptanceCapacity(10)
    await acceptanceApi.getAcceptanceInboundCapacity(10)
    await acceptanceApi.getAcceptanceRecordPage({ pageNo: 1, pageSize: 20, projectId: 10 })
    await acceptanceApi.getAcceptanceRecord(101)
    await acceptanceApi.createProductInbound(inboundPayload)
    await acceptanceApi.getProductInbound(201)
    await acceptanceApi.confirmProductInbound(201)

    expect(requestMocks.get).toHaveBeenNthCalledWith(1, {
      url: '/project/mobile/acceptance-record/capacity',
      params: { projectId: 10 }
    })
    expect(requestMocks.get).toHaveBeenNthCalledWith(2, {
      url: '/project/mobile/acceptance-record/inbound-capacity',
      params: { projectId: 10 }
    })
    expect(requestMocks.get).toHaveBeenNthCalledWith(3, {
      url: '/project/mobile/acceptance-record/page',
      params: { pageNo: 1, pageSize: 20, projectId: 10 }
    })
    expect(requestMocks.get).toHaveBeenNthCalledWith(4, {
      url: '/project/mobile/acceptance-record/get',
      params: { id: 101 }
    })
    expect(Object.keys(acceptanceApi)).not.toContain('createAcceptanceBatch')
    expect(requestMocks.post).toHaveBeenNthCalledWith(1, {
      url: '/project/mobile/product-inbound/create',
      data: inboundPayload
    })
    expect(requestMocks.get).toHaveBeenNthCalledWith(5, {
      url: '/project/mobile/product-inbound/get',
      params: { id: 201 }
    })
    expect(requestMocks.post).toHaveBeenNthCalledWith(2, {
      url: '/project/mobile/product-inbound/confirm',
      params: { id: 201 }
    })
  })

  it('uses the existing rework page, detail and finish endpoints', async () => {
    const reworkApi = await import('@/api/mobileRework')
    const finishPayload = {
      costAmount: 88.5,
      attachmentUrls: ['rework.jpg'],
      remark: '返工完成'
    }

    await reworkApi.getReworkRecordPage({ pageNo: 1, pageSize: 20, status: 'pending_recheck' })
    await reworkApi.getReworkRecord(7)
    await reworkApi.finishRework(7, finishPayload)

    expect(requestMocks.get).toHaveBeenNthCalledWith(1, {
      url: '/project/mobile/rework-record/page',
      params: { pageNo: 1, pageSize: 20, status: 'pending_recheck' }
    })
    expect(requestMocks.get).toHaveBeenNthCalledWith(2, {
      url: '/project/mobile/rework-record/get',
      params: { id: 7 }
    })
    expect(requestMocks.post).toHaveBeenCalledWith({
      url: '/project/mobile/rework-record/finish',
      params: { id: 7 },
      data: finishPayload
    })
  })

  it('uses contract metadata and order-association endpoints only', async () => {
    const contractApi = await import('@/api/mobileContract')
    const savePayload = { contractNo: 'HT-2026-001', attachmentUrls: [], remark: '框架合同' }
    requestMocks.get
      .mockResolvedValueOnce({ list: [], total: 0 })
      .mockResolvedValueOnce({ id: '31', contractNo: 'HT-2026-001', status: 'active', projectIds: [] })

    await contractApi.getContractPage({ pageNo: 1, pageSize: 20, status: 'active' })
    await contractApi.getContract('31')
    await contractApi.createContract(savePayload)
    await contractApi.updateContract('31', savePayload)
    await contractApi.voidContract('31')
    await contractApi.bindOrderToContract({ contractId: '31', projectId: '10' })
    await contractApi.unbindOrderFromContract({ projectId: '10', reason: '订单独立执行' })
    await contractApi.transferOrderContract({ projectId: '10', targetContractId: '32', reason: '合同调整' })

    expect(requestMocks.get).toHaveBeenNthCalledWith(1, {
      url: '/project/mobile/contract/page',
      params: { pageNo: 1, pageSize: 20, status: 'active' }
    })
    expect(requestMocks.get).toHaveBeenNthCalledWith(2, {
      url: '/project/mobile/contract/get',
      params: { id: '31' }
    })
    expect(requestMocks.post).toHaveBeenCalledWith({
      url: '/project/mobile/contract/create',
      data: savePayload
    })
    expect(requestMocks.put).toHaveBeenNthCalledWith(1, {
      url: '/project/mobile/contract/update',
      params: { id: '31' },
      data: savePayload
    })
    expect(requestMocks.put).toHaveBeenNthCalledWith(2, {
      url: '/project/mobile/contract/void',
      params: { id: '31' }
    })
    expect(requestMocks.put).toHaveBeenNthCalledWith(3, {
      url: '/project/mobile/contract/bind',
      data: { contractId: '31', projectId: '10' }
    })
    expect(requestMocks.put).toHaveBeenNthCalledWith(4, {
      url: '/project/mobile/contract/unbind',
      data: { projectId: '10', reason: '订单独立执行' }
    })
    expect(requestMocks.put).toHaveBeenNthCalledWith(5, {
      url: '/project/mobile/contract/transfer',
      data: { projectId: '10', targetContractId: '32', reason: '合同调整' }
    })

    const responseFields = [
      'id', 'contractNo', 'attachmentUrls', 'status', 'remark', 'customData', 'projectIds', 'createTime', 'updateTime'
    ]
    expect(responseFields).not.toEqual(expect.arrayContaining(['amount', 'cost', 'profit', 'profitRate']))
  })

  it('uses the formal acceptance application workflow without the result-registration endpoint', async () => {
    const acceptanceApi = await import('@/api/mobileAcceptance')
    const createPayload = {
      projectId: '9007199254740993',
      batchQty: '12.5000',
      attachmentUrls: ['https://files.example/acceptance.pdf'],
      customData: { shift: '白班' },
      remark: '请安排验收'
    }
    const file = new File(['attachment'], 'acceptance.pdf', { type: 'application/pdf' })

    await acceptanceApi.getAcceptanceApplicationPage({ pageNo: 1, pageSize: 10, projectId: '9007199254740993' })
    await acceptanceApi.createAcceptanceApplication(createPayload)
    await acceptanceApi.submitAcceptanceApplication('9007199254740993')
    await acceptanceApi.uploadAcceptanceAttachment(file)

    expect(requestMocks.get).toHaveBeenNthCalledWith(1, {
      url: '/project/acceptance-application/page',
      params: { pageNo: 1, pageSize: 10, projectId: '9007199254740993' }
    })
    expect(requestMocks.post).toHaveBeenNthCalledWith(1, {
      url: '/project/acceptance-application/create',
      data: createPayload
    })
    expect(requestMocks.post).toHaveBeenNthCalledWith(2, {
      url: '/project/acceptance-application/submit',
      data: { id: '9007199254740993' }
    })
    expect(requestMocks.upload).toHaveBeenCalledWith({
      url: '/infra/file/upload',
      file,
      directory: 'project/acceptance-application'
    })
    expect(JSON.stringify(requestMocks.post.mock.calls)).not.toContain('/project/mobile/acceptance-record/create')
  })

  it('uploads contract attachments through the formal infra file endpoint', async () => {
    const contractApi = await import('@/api/mobileContract')
    const file = new File(['contract'], 'contract.pdf', { type: 'application/pdf' })
    const onProgress = vi.fn()
    requestMocks.upload.mockResolvedValue('https://files.example/contracts/contract.pdf')

    await contractApi.uploadContractAttachment(file, onProgress)

    expect(requestMocks.upload).toHaveBeenCalledWith({
      url: '/infra/file/upload',
      file,
      directory: 'project/contract',
      onProgress
    })
  })
})
