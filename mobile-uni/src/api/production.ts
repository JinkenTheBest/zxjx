import { normalizeLongId } from '@/domain/longId'
import { request } from '@/platform/request'
type RawPage<T>={list?:T[];records?:T[];total?:number}
export interface PageResult<T>{list:T[];total:number}
const longId=(value:unknown,node:string)=>{const result=normalizeLongId(value);if(!result)throw new Error(`${node}：服务返回了无效编号`);return result}
const page=<T>(value:RawPage<T>):PageResult<T>=>({list:value.list||value.records||[],total:Number(value.total||0)})
export const getMyProcessProjectOptions = async () => {
  const projects: { id: unknown; projectName: string }[] = []
  let pageNo = 1
  let total = 0
  do {
    const raw = await request<RawPage<{ id: unknown; projectName: string }>>({
      url: '/project/mobile/project-option/my-process-page',
      query: { pageNo, pageSize: 100 },
      businessNode: '报工项目选项读取'
    })
    const result = page(raw)
    if (!result.list.length && projects.length < result.total) {
      throw new Error('报工项目选项读取：分页数据不完整，请重试')
    }
    projects.push(...result.list)
    total = result.total
    pageNo++
  } while (projects.length < total)
  return projects.map((item) => ({
    id: longId(item.id, '报工本人项目选项读取'),
    name: item.projectName.trim() || '项目名称不可用'
  }))
}
export interface MyProcess{id:string;projectId:string;processCode?:string;processName:string;projectCode?:string;projectName?:string;status?:string;ownerDeptName?:string;ownerUserName?:string;progressPercent?:string;targetQty?:string;reportedQty?:string;remainingQty?:string;quantitySummaryError?:string;weightPercent?:string;planStartDate?:unknown;planFinishDate?:unknown;startTime?:unknown;finishTime?:unknown;remark?:string}
type RawProcess=Omit<MyProcess,'id'|'projectId'>&{id:unknown;projectId:unknown}
const process=(value:RawProcess):MyProcess=>({...value,id:longId(value.id,'我的工序读取'),projectId:longId(value.projectId,'工序项目读取')})
export const getMyProcessPage=async(query:Record<string,string|number|undefined>)=>{const raw=await request<RawPage<RawProcess>>({url:'/project/mobile/process-task/page',query,businessNode:'我的工序列表读取'});const result=page(raw);return{...result,list:result.list.map(process)}}
export const getMyProcess=async(id:string)=>process(await request<RawProcess>({url:'/project/mobile/process-task/get',query:{id},businessNode:'我的工序详情读取'}))
export const startProcess=(id:string)=>request<boolean>({url:'/project/mobile/process-task/start',method:'POST',query:{id},businessNode:'工序开始',preventDuplicate:true})
export const pauseProcess=(id:string)=>request<boolean>({url:'/project/mobile/process-task/pause',method:'POST',query:{id},businessNode:'工序暂停',preventDuplicate:true})
export const finishProcess=(id:string,attachmentUrls:string[],remark:string)=>request<boolean>({url:'/project/mobile/process-task/finish',method:'POST',data:{id,attachmentUrls,remark},businessNode:'完成工序',preventDuplicate:true})
export interface WorkReport{id:string;projectId:string;projectName?:string;projectCode?:string;processTaskId:string;processName?:string;reportUserId?:string;reportUserName?:string;reportDeptId?:string;reportDeptName?:string;reportDate:unknown;completedQty?:string;processStatus?:string;currentProgressPercent?:string;progressPercent?:string;reportContent?:string;problemDesc?:string;nextPlan?:string;attachmentUrls?:string[];customData?:Record<string,unknown>;status?:string}
type RawReport=Omit<WorkReport,'id'|'projectId'|'processTaskId'>&{id:unknown;projectId:unknown;processTaskId:unknown}
const report=(value:RawReport):WorkReport=>({...value,id:longId(value.id,'报工记录读取'),projectId:longId(value.projectId,'报工项目读取'),processTaskId:longId(value.processTaskId,'报工工序读取'),reportUserId:value.reportUserId == null ? undefined : longId(value.reportUserId,'报工人读取')})
export const createWorkReport=(data:{requestId:string;processTaskId:string;reportDate:string;completedQty:string;reportContent?:string;problemDesc?:string;nextPlan?:string;attachmentUrls?:string[];customData?:Record<string,unknown>})=>request<string>({url:'/project/mobile/work-report/create',method:'POST',data,businessNode:'数量报工提交',preventDuplicate:true})
export const updateWorkReport=(data:{id:string;processTaskId:string;reportUserId?:string;reportDeptId?:string;reportDate:string;completedQty:string;reportContent?:string;problemDesc?:string;nextPlan?:string;attachmentUrls?:string[];customData?:Record<string,unknown>})=>request<boolean>({url:'/project/work-report/update',method:'PUT',data,businessNode:'报工记录修改',preventDuplicate:true})
export const getWorkReportPage=async(query:Record<string,string|number|undefined>)=>{const raw=await request<RawPage<RawReport>>({url:'/project/mobile/work-report/page',query,businessNode:'报工记录列表读取'});const result=page(raw);return{...result,list:result.list.map(report)}}
export const getWorkReport=async(id:string)=>report(await request<RawReport>({url:'/project/mobile/work-report/get',query:{id},businessNode:'报工记录详情读取'}))
export interface Handover{id:string;projectId:string;projectName?:string;previousTaskId:string;previousTaskName?:string;nextTaskId:string;nextTaskName?:string;reviewRound:number;status:'pending'|'approved'|'rejected';submittedByName?:string;submittedAt?:unknown;reviewerUserName?:string;reviewedAt?:unknown;rejectReason?:string;attachmentUrls?:string[];remark?:string;reviewRemark?:string}
type RawHandover=Omit<Handover,'id'|'projectId'|'previousTaskId'|'nextTaskId'>&{id:unknown;projectId:unknown;previousTaskId:unknown;nextTaskId:unknown}
const handover=(value:RawHandover):Handover=>({...value,id:longId(value.id,'交接审核读取'),projectId:longId(value.projectId,'交接项目读取'),previousTaskId:longId(value.previousTaskId,'交接前序工序读取'),nextTaskId:longId(value.nextTaskId,'交接后序工序读取')})
export const getHandoverPage=async(query:Record<string,string|number|undefined>)=>{const raw=await request<RawPage<RawHandover>>({url:'/project/mobile/process-handover/page',query,businessNode:'交接审核列表读取'});const result=page(raw);return{...result,list:result.list.map(handover)}}
export const getHandover=async(id:string)=>handover(await request<RawHandover>({url:'/project/mobile/process-handover/get',query:{id},businessNode:'交接审核详情读取'}))
export const approveHandover=(id:string,remark:string)=>request<boolean>({url:'/project/mobile/process-handover/approve',method:'POST',data:{id,remark},businessNode:'交接审核通过',preventDuplicate:true})
export const rejectHandover=(id:string,reason:string)=>request<boolean>({url:'/project/mobile/process-handover/reject',method:'POST',data:{id,reason},businessNode:'交接审核拒绝',preventDuplicate:true})
