import { formatDisplayNumber } from '@/utils/numberDisplay'
import { request } from '@/utils/request'
import {
  ProjectOutsourcingVendorApi,
  ProjectOutsourcingOrderApi,
  ProjectOutsourcingIssueApi,
} from '@/api/mobileOutsourcing'
export async function allVendorOptions(pageNo: number, name: string) {
  const page = await ProjectOutsourcingVendorApi.getVendorPage({
    pageNo,
    pageSize: 20,
    name: name || undefined,
  })
  return {
    list: page.list.map((x) => ({
      id: String(x.id),
      label: `${x.vendorName} · ${x.vendorCode}`,
    })),
    total: page.total,
  }
}
export async function vendorOptions(pageNo: number, name: string) {
  const page = await ProjectOutsourcingVendorApi.getVendorPage({
    pageNo,
    pageSize: 20,
    name: name || undefined,
    status: 'ACTIVE',
  })
  return {
    list: page.list.map((x) => ({
      id: String(x.id),
      label: `${x.vendorName} · ${x.vendorCode}`,
    })),
    total: page.total,
  }
}
export async function orderOptions(pageNo: number, orderNo: string, disableReconciled = false) {
  const page = await ProjectOutsourcingOrderApi.getOrderPage({
    pageNo,
    pageSize: 20,
    orderNo: orderNo || undefined,
  })
  return {
    list: page.list.map((x) => ({
      id: String(x.id),
      label: `${x.orderNo} · ${x.projectName || x.vendorNameSnapshot}${disableReconciled && x.status === 'RECONCILED' ? '（已对账）' : ''}`,
      disabled: disableReconciled && x.status === 'RECONCILED',
    })),
    total: page.total,
  }
}
export const receiptOrderOptions = (pageNo: number, orderNo: string) => orderOptions(pageNo, orderNo, true)

export async function planOptions(
  projectId: string,
  pageNo: number,
  planNo: string,
) {
  if (!projectId) return { list: [], total: 0 }
  const page = await request.get<{
    list: { id: string; planNo: string; planType: string }[]
    total: number
  }>({
    url: '/project/plan-approval/page',
    params: {
      pageNo,
      pageSize: 20,
      planNo: planNo || undefined,
      projectId,
      planType: 'outsourcing',
      status: 'approved',
    },
  })
  return {
    list: page.list.map((x) => ({
      id: String(x.id),
      label: x.planNo,
    })),
    total: page.total,
  }
}
export async function issueItemOptions(
  orderId: string,
  pageNo: number,
  keyword: string,
) {
  const page = await ProjectOutsourcingIssueApi.getIssuePage({
    pageNo,
    pageSize: 20,
    orderId,
    status: 'CONFIRMED',
    issueNo: keyword || undefined,
  })
  const details = await Promise.all(
    page.list.map((x) => ProjectOutsourcingIssueApi.getIssue(x.id)),
  )
  return {
    list: details.flatMap((x) =>
      (x.items || []).map((item) => ({
        id: String(item.id),
        label: `${x.issueNo} · ${item.materialNameSnapshot || item.materialCodeSnapshot || '物料'} · ${formatDisplayNumber(item.quantity)}${item.unitSnapshot || ''}`,
      })),
    ),
    total: page.total > pageNo * 20 ? Number.MAX_SAFE_INTEGER : 0,
  }
}
