import { beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  get: vi.fn(),
  post: vi.fn(),
  put: vi.fn(),
  delete: vi.fn(),
  upload: vi.fn()
}))

vi.mock('@/utils/request', () => ({
  request: {
    get: mocks.get,
    post: mocks.post,
    put: mocks.put,
    delete: mocks.delete,
    upload: mocks.upload
  }
}))

describe('mobile outbound and delivery signoff api', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('uses the existing outbound and signoff endpoints without sending operator identity', async () => {
    const {
      confirmProductOutbound,
      createProductOutbound,
      createDeliverySignoff,
      getDeliverySignoff,
      getDeliverySignoffPage,
      getProductOutbound,
      getProductOutboundPage
      , reverseProductOutbound, updateProductOutbound
    } = await import('@/api/mobileOutbound')
    const outboundParams = {
      pageNo: 1,
      pageSize: 10,
      outboundNo: 'CK-2026-001',
      status: 'draft'
    }
    const signoffParams = {
      pageNo: 2,
      pageSize: 10,
      outboundId: 9,
      status: 'signed'
    }
    const signoffPayload = {
      signoffNo: 'QS-2026-001',
      projectId: 10,
      outboundId: 9,
      customerName: '华东客户',
      signoffUser: '张三',
      signoffDate: '2026-07-22',
      warrantyStartDate: '2026-07-22',
      warrantyEndDate: '2027-07-21',
      attachmentUrls: ['https://files.example/signoff.pdf'],
      remark: '客户现场签收'
    }
    const outboundPayload = {
      outboundNo: 'CK-2026-001',
      projectId: '9007199254740993',
      customerName: '华东客户',
      outboundDate: '2026-07-22',
      vehicleNo: '沪A12345',
      warehouseCode: 'A01',
      warehouseName: '成品仓',
      remark: '第一批送货',
      items: [{
        materialId: '9007199254740993',
        productName: '成品轴',
        specModel: 'ZX-1',
        unit: '件',
        qty: '2.0000',
        unitPrice: '0.10',
        remark: ''
      }]
    }

    await getProductOutboundPage(outboundParams)
    await getProductOutbound(9)
    await createProductOutbound(outboundPayload)
    await updateProductOutbound({ id: '9007199254740993', ...outboundPayload })
    await confirmProductOutbound(9)
    await reverseProductOutbound('9007199254740993', '客户取消发货')
    await getDeliverySignoffPage(signoffParams)
    await getDeliverySignoff(18)
    await createDeliverySignoff(signoffPayload)

    expect(mocks.get).toHaveBeenNthCalledWith(1, {
      url: '/project/product-outbound/page',
      params: outboundParams
    })
    expect(mocks.get).toHaveBeenNthCalledWith(2, {
      url: '/project/product-outbound/get',
      params: { id: 9 }
    })
    expect(mocks.post).toHaveBeenNthCalledWith(1, {
      url: '/project/product-outbound/create',
      data: outboundPayload
    })
    expect(mocks.put).toHaveBeenCalledWith({
      url: '/project/product-outbound/update',
      data: { id: '9007199254740993', ...outboundPayload }
    })
    expect(mocks.post).toHaveBeenNthCalledWith(2, {
      url: '/project/product-outbound/confirm',
      params: { id: 9 }
    })
    expect(mocks.post).toHaveBeenNthCalledWith(3, {
      url: '/project/product-outbound/reverse',
      params: { id: '9007199254740993', reason: '客户取消发货' }
    })
    expect(mocks.get).toHaveBeenNthCalledWith(3, {
      url: '/project/delivery-signoff/page',
      params: signoffParams
    })
    expect(mocks.get).toHaveBeenNthCalledWith(4, {
      url: '/project/delivery-signoff/get',
      params: { id: 18 }
    })
    expect(mocks.post).toHaveBeenNthCalledWith(4, {
      url: '/project/delivery-signoff/create',
      data: signoffPayload
    })
    expect(JSON.stringify(mocks.post.mock.calls)).not.toMatch(/operator|userId/i)
  })

  it('uploads signoff attachments through the formal infra file endpoint', async () => {
    const { uploadDeliverySignoffAttachment } = await import('@/api/mobileOutbound')
    const file = new File(['receipt'], 'receipt.pdf', { type: 'application/pdf' })
    const onProgress = vi.fn()
    mocks.upload.mockResolvedValueOnce('https://files.example/signoff/receipt.pdf')

    await uploadDeliverySignoffAttachment(file, onProgress)

    expect(mocks.upload).toHaveBeenCalledWith({
      url: '/infra/file/upload',
      file,
      directory: 'project/delivery-signoff',
      onProgress
    })
  })

  it('uses the pending signoff update, confirm and cancel endpoints with exact Long IDs', async () => {
    const {
      cancelDeliverySignoff,
      confirmDeliverySignoff,
      updateDeliverySignoff
    } = await import('@/api/mobileOutbound')
    const id = '9007199254740993'
    const payload = {
      id,
      signoffNo: 'QS-HIGH',
      projectId: '9007199254740995',
      outboundId: '9007199254740997',
      signoffDate: '2026-08-27'
    }

    await updateDeliverySignoff(payload)
    await confirmDeliverySignoff(id)
    await cancelDeliverySignoff(id, '客户取消签收')

    expect(mocks.put).toHaveBeenCalledWith({
      url: '/project/delivery-signoff/update',
      data: payload
    })
    expect(mocks.post).toHaveBeenNthCalledWith(1, {
      url: '/project/delivery-signoff/confirm',
      params: { id }
    })
    expect(mocks.post).toHaveBeenNthCalledWith(2, {
      url: '/project/delivery-signoff/cancel',
      params: { id, reason: '客户取消签收' }
    })
  })
})
