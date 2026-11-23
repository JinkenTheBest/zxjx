package cn.iocoder.yudao.module.project.service.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectReworkLaborDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostRevisionDO;
import cn.iocoder.yudao.module.project.dal.mysql.labor.ProjectReworkLaborMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostRevisionMapper;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import cn.iocoder.yudao.module.project.service.cost.*;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService.LockedScope;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.service.labor.ProjectReworkLaborPrice.validateEffectiveAmount;
import static cn.iocoder.yudao.module.project.service.labor.ProjectReworkLaborPrice.validateGrossAmount;

/** 逐月实际返工工费；完成流转与旧单笔更正分别保留原入口。 */
@Service
@Slf4j
public class ProjectReworkLaborService {
    private static final String CREATE="返工工费上报", REVISE="返工工费更正", QUERY="返工工费查询";
    private static final String SOURCE="rework_labor";
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectReworkRecordMapper reworkMapper;
    @Resource private ProjectReworkLaborMapper laborMapper;
    @Resource private ProjectCostLedgerMapper ledgerMapper;
    @Resource private ProjectCostRevisionMapper revisionMapper;
    @Resource private ProjectCostLedgerPostingService postingService;
    @Resource private ProjectCostRevisionService revisionService;
    @Resource private ProjectOperationLogService operationLogService;
    @Resource private AdminUserApi adminUserApi;
    @Resource private ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @Resource private ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long createLabor(Long id, Long operatorUserId, ProjectReworkLaborCreateReqVO request) {
        LocalDate today=LocalDate.now();
        return atNode(CREATE, () -> {
            validateIdentity(id,operatorUserId,CREATE);
            if(request==null) throw invalidParamException(CREATE+"失败：上报参数不能为空");
            validateGrossAmount(request.getCostAmount(),CREATE);
            ProjectReworkLaborPrice price=ProjectReworkLaborPrice.create(request.getCostAmount(),request.getTaxRate(),CREATE);
            validateRequest(request.getRequestId(),CREATE);
            if(request.getFeeDate()==null || request.getRemark()!=null && request.getRemark().length()>500)
                throw invalidParamException(CREATE+"失败：费用日期不能为空，备注不能超过500个字符");
            ProjectReworkRecordDO reference=referenceRework(id,CREATE);
            LockedScope scope=monthlyExpenseLockService.lockForMonths(
                    Collections.singleton(YearMonth.from(request.getFeeDate())),Collections.singleton(reference.getProjectId()));
            ProjectReworkRecordDO rework=lockRework(reference,CREATE);
            ProjectReworkLaborDO existing=laborMapper.selectByRequestForUpdate(id,operatorUserId,request.getRequestId());
            if(existing!=null) {
                if(!Objects.equals(rework.getProjectId(),existing.getProjectId())
                        || existing.getAmount().compareTo(price.getOriginalAmount())!=0
                        || ProjectTaxMoney.rate(existing.getTaxRate(),CREATE).compareTo(price.getTaxRate())!=0
                        || !Objects.equals(existing.getFeeDate(),request.getFeeDate())
                        || !Objects.equals(existing.getRemark(),request.getRemark()))
                    throw invalidParamException(CREATE+"失败：同一提交标识对应的金额、税率、日期或备注不一致");
                effective(existing,true,CREATE);
                log.info("返工工费上报重试成功：返工编号={}，明细编号={}，未重复入账",id,existing.getId());
                return existing.getId();
            }
            if(!ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus().equals(rework.getStatus())
                    && !ProjectReworkStatusEnum.RECTIFYING.getStatus().equals(rework.getStatus()))
                throw invalidParamException(CREATE+"失败：返工已完成，只能更正已有工费，不能新增");
            validateNewDate(request.getFeeDate(),today,CREATE);
            ProjectReworkLaborDO fact=ProjectReworkLaborDO.builder().projectId(rework.getProjectId()).reworkId(id)
                    .amount(price.getOriginalAmount()).taxRate(price.getTaxRate()).netAmount(price.getNetAmount())
                    .feeDate(request.getFeeDate()).operatorUserId(operatorUserId)
                    .requestId(request.getRequestId()).remark(request.getRemark()).build();
            fact.setTenantId(TenantContextHolder.getRequiredTenantId());
            if(laborMapper.insert(fact)!=1 || fact.getId()==null) throw invalidParamException(CREATE+"失败：上报事实未保存");
            Long ledgerId=postingService.post(ProjectCostLedgerPostReqDTO.builder().idempotencyKey(SOURCE+":"+fact.getId())
                    .projectId(fact.getProjectId()).sourceType(SOURCE).sourceId(fact.getId()).sourceDocumentId(id)
                    .costType("labor").amount(price.effectiveAmount()).occurDate(fact.getFeeDate()).remark(fact.getRemark()).build());
            if(ledgerId==null) throw invalidParamException(CREATE+"失败：实际成本入账未完成");
            refreshTotal(rework,CREATE);
            audit(fact,operatorUserId,"rework_labor_create","逐月上报返工工费",null,Collections.emptyMap(),
                    snapshot(fact,price,fact.getFeeDate(),ledgerId),CREATE);
            monthlyExpenseAllocationService.recalculateMonths(scope,operatorUserId,null,"新增返工逐月工费后重算月度费用");
            log.info("返工工费上报成功：项目编号={}，返工编号={}，明细编号={}，金额={}，费用日期={}，操作人={}",
                    fact.getProjectId(),id,fact.getId(),price.effectiveAmount(),fact.getFeeDate(),operatorUserId);
            return fact.getId();
        });
    }

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void reviseLabor(Long id, Long operatorUserId, ProjectReworkCostRevisionReqVO request) {
        LocalDate today=LocalDate.now();
        atNode(REVISE,()->{
            validateIdentity(id,operatorUserId,REVISE);
            if(request==null) throw invalidParamException(REVISE+"失败：更正参数不能为空");
            validateGrossAmount(request.getCostAmount(),REVISE);
            validateEffectiveAmount(request.getExpectedAmount(),REVISE);
            validateRequest(request.getRequestId(),REVISE);
            if(request.getFeeDate()==null || request.getExpectedFeeDate()==null
                    || request.getReason()==null || request.getReason().trim().isEmpty() || request.getReason().length()>500)
                throw invalidParamException(REVISE+"失败：原日期、新日期及更正原因必须完整，原因不能超过500个字符");
            ProjectReworkLaborDO reference=laborMapper.selectById(id);
            requireFact(reference,REVISE);
            ProjectReworkRecordDO reworkReference=referenceRework(reference.getReworkId(),REVISE);
            if(!Objects.equals(reference.getProjectId(),reworkReference.getProjectId()))
                throw invalidParamException(REVISE+"失败：工费与返工归属不一致，请核对");
            ProjectCostLedgerDO ledgerReference=effective(reference,false,REVISE);
            LockedScope scope=monthlyExpenseLockService.lockForMonths(
                    Arrays.asList(YearMonth.from(ledgerReference.getOccurDate()),YearMonth.from(request.getFeeDate())),
                    Collections.singleton(reference.getProjectId()));
            ProjectReworkRecordDO rework=lockRework(reworkReference,REVISE);
            ProjectReworkLaborDO fact=laborMapper.selectOneForUpdate(ProjectReworkLaborDO::getId,id);
            requireFact(fact,REVISE);
            if(!Objects.equals(fact.getProjectId(),reference.getProjectId()) || !Objects.equals(fact.getReworkId(),reference.getReworkId())
                    || !Objects.equals(fact.getProjectId(),rework.getProjectId()) || !Objects.equals(fact.getReworkId(),rework.getId()))
                throw invalidParamException(REVISE+"失败：工费归属已变化，请刷新后重试");
            ProjectCostLedgerDO ledger=effective(fact,true,REVISE);
            String key="rwl:"+id+":"+request.getRequestId();
            ProjectCostRevisionDO saved=revisionMapper.selectByRevisionKey(key);
            if(saved!=null) {
                ProjectCostRevisionReqDTO revision=ProjectReworkLaborPrice.retry(ledger,key,request,saved,REVISE);
                if(revisionService.revise(revision)==null) throw invalidParamException(REVISE+"失败：成本修订未保存");
                log.info("返工工费更正重试成功：明细编号={}，未恢复旧有效值",id);
                return null;
            }
            if(!Objects.equals(ledgerReference.getId(),ledger.getId())
                    || ledgerReference.getAmount().compareTo(ledger.getAmount())!=0
                    || !Objects.equals(ledgerReference.getOccurDate(),ledger.getOccurDate()))
                throw invalidParamException(REVISE+"失败：等待锁定期间金额或日期已变化，请刷新后重试");
            validateNewDate(request.getFeeDate(),today,REVISE);
            if(ledger.getAmount().compareTo(request.getExpectedAmount())!=0
                    || !Objects.equals(ledger.getOccurDate(),request.getExpectedFeeDate()))
                throw invalidParamException(REVISE+"失败：金额或日期已被更正，请刷新后重试");
            ProjectReworkLaborPrice before=currentPrice(fact,ledger,REVISE);
            ProjectReworkLaborPrice after=ProjectReworkLaborPrice.revise(
                    request.getCostAmount(),before.getTaxRate(),request.getTaxRate(),REVISE);
            if(revisionService.revise(before.revision(ledger,key,request,after))==null)
                throw invalidParamException(REVISE+"失败：成本修订未保存");
            refreshTotal(rework,REVISE);
            audit(fact,operatorUserId,"rework_labor_revision","更正返工逐月工费",request.getReason(),
                    snapshot(fact,before,ledger.getOccurDate(),ledger.getId()),
                    snapshot(fact,after,request.getFeeDate(),ledger.getId()),REVISE);
            monthlyExpenseAllocationService.recalculateMonths(scope,operatorUserId,null,"更正返工逐月工费后重算原新月份费用");
            log.info("返工工费更正成功：明细编号={}，原金额={}，新金额={}，原日期={}，新日期={}，操作人={}",
                    id,ledger.getAmount(),after.effectiveAmount(),ledger.getOccurDate(),request.getFeeDate(),operatorUserId);
            return null;
        });
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<ProjectReworkLaborRespVO> getPage(ProjectReworkLaborPageReqVO request) {
        return atNode(QUERY,()->{
            if(request==null || request.getId()==null || request.getId()<=0) throw invalidParamException(QUERY+"失败：返工编号必须大于零");
            requireRework(reworkMapper.selectById(request.getId()),QUERY);
            PageResult<ProjectReworkLaborDO> page=laborMapper.selectPage(request);
            Map<Long,AdminUserRespDTO> users=page.getList().isEmpty()?Collections.emptyMap():adminUserApi.getUserMap(
                    page.getList().stream().map(ProjectReworkLaborDO::getOperatorUserId).collect(Collectors.toSet()));
            List<ProjectReworkLaborRespVO> rows=new ArrayList<>();
            for(ProjectReworkLaborDO fact:page.getList()) {
                ProjectCostLedgerDO ledger=effective(fact,false,QUERY);
                ProjectReworkLaborPrice price=currentPrice(fact,ledger,QUERY);
                ProjectReworkLaborRespVO row=new ProjectReworkLaborRespVO();
                row.setId(fact.getId());row.setReworkId(fact.getReworkId());row.setProjectId(fact.getProjectId());
                row.setCostAmount(ledger.getAmount());row.setFeeDate(ledger.getOccurDate());
                row.setOriginalCostAmount(price.getOriginalAmount());
                row.setTaxRate(price.getTaxRate());
                row.setNetCostAmount(price.getNetAmount());
                row.setLaborMonth(YearMonth.from(ledger.getOccurDate()).toString());row.setRemark(fact.getRemark());
                row.setCreateTime(fact.getCreateTime());
                AdminUserRespDTO user=users.get(fact.getOperatorUserId());if(user!=null) row.setCreatorName(user.getNickname());
                rows.add(row);
            }
            return new PageResult<>(rows,page.getTotal());
        });
    }

    private ProjectReworkRecordDO referenceRework(Long id,String node) {
        ProjectReworkRecordDO reference=reworkMapper.selectById(id);requireRework(reference,node);
        if(projectMapper.selectById(reference.getProjectId())==null) throw invalidParamException(node+"失败：项目不存在或无权访问");
        return reference;
    }
    private ProjectReworkRecordDO lockRework(ProjectReworkRecordDO reference,String node) {
        // 月份及完整项目范围已锁定；继续与完成返工共用项目→返工→事实/台账锁序。
        if(projectMapper.selectByIdForUpdate(reference.getProjectId())==null) throw invalidParamException(node+"失败：项目不存在或无权访问");
        ProjectReworkRecordDO current=reworkMapper.selectByIdForUpdate(reference.getId());requireRework(current,node);
        if(!Objects.equals(reference.getProjectId(),current.getProjectId())) throw invalidParamException(node+"失败：返工归属已变化，请刷新后重试");
        // 作废后保持只读，旧成功请求重试也须在幂等识别前拒绝。
        if(ProjectReworkStatusEnum.VOIDED.getStatus().equals(current.getStatus()))
            throw invalidParamException(node+"失败：返工已作废，仅允许查询，不能上报或更正工费");
        return current;
    }
    private void refreshTotal(ProjectReworkRecordDO rework,String node) {
        List<ProjectReworkLaborDO> facts=laborMapper.selectByReworkForUpdate(rework.getId());
        facts.sort(Comparator.comparing(ProjectReworkLaborDO::getId));
        BigDecimal total=BigDecimal.ZERO;
        for(ProjectReworkLaborDO fact:facts) total=total.add(effective(fact,true,node).getAmount());
        validateEffectiveAmount(total,node);
        if(reworkMapper.updateById(ProjectReworkRecordDO.builder().id(rework.getId()).costAmount(total).build())!=1)
            throw invalidParamException(node+"失败：返工有效工费累计未保存");
    }
    private ProjectCostLedgerDO effective(ProjectReworkLaborDO fact,boolean current,String node) {
        requireFact(fact,node);
        ProjectCostLedgerDO ledger=current?ledgerMapper.selectBySourceForUpdate(SOURCE,fact.getId()):ledgerMapper.selectBySource(SOURCE,fact.getId());
        if(ledger==null || !Objects.equals(TenantContextHolder.getRequiredTenantId(),ledger.getTenantId())
                || !Objects.equals(fact.getProjectId(),ledger.getProjectId()) || !Objects.equals(fact.getReworkId(),ledger.getSourceDocumentId())
                || Boolean.TRUE.equals(ledger.getReverseFlag()) || !"labor".equals(ledger.getCostType())
                || ledger.getId()==null || ledger.getOccurDate()==null)
            throw invalidParamException(node+"失败：上报事实与有效人工费用不一致，请核对");
        validateEffectiveAmount(ledger.getAmount(),node);
        return ledger;
    }
    private ProjectReworkLaborPrice currentPrice(ProjectReworkLaborDO fact,ProjectCostLedgerDO ledger,String node) {
        ProjectCostRevisionDO latest=revisionMapper.selectLatestByLedgerId(ledger.getId());
        ProjectReworkLaborPrice price=latest==null
                ? new ProjectReworkLaborPrice(fact.getAmount(),fact.getTaxRate(),fact.getNetAmount())
                : ProjectReworkLaborPrice.afterRevision(latest);
        LocalDate date=latest==null ? fact.getFeeDate() : latest.getAfterOccurDate();
        if(price.effectiveAmount()==null || price.effectiveAmount().compareTo(ledger.getAmount())!=0
                || !Objects.equals(date,ledger.getOccurDate())
                || latest!=null && (latest.getAfterAmount()==null || latest.getAfterAmount().compareTo(ledger.getAmount())!=0)) {
            throw invalidParamException(node+"失败：返工工费计价与有效人工费用不一致，请核对");
        }
        return price;
    }
    private void requireFact(ProjectReworkLaborDO fact,String node) {
        if(fact==null || !Objects.equals(TenantContextHolder.getRequiredTenantId(),fact.getTenantId()))
            throw invalidParamException(node+"失败：工费明细不存在或无权访问");
    }
    private void requireRework(ProjectReworkRecordDO record,String node) {
        if(record==null || !Objects.equals(TenantContextHolder.getRequiredTenantId(),record.getTenantId()))
            throw invalidParamException(node+"失败：返工记录不存在或无权访问");
    }
    private void validateIdentity(Long id,Long operator,String node) {
        if(id==null || id<=0 || operator==null || operator<=0) throw invalidParamException(node+"失败：记录编号及当前操作人必须完整有效");
    }
    private void validateRequest(String id,String node) {
        if(id==null || id.trim().isEmpty() || id.length()>64) throw invalidParamException(node+"失败：提交标识不能为空且不能超过64个字符");
    }
    private void validateNewDate(LocalDate date,LocalDate today,String node) {
        if(date.isBefore(today)) throw invalidParamException(node+"失败：费用日期只能为今天及以后");
    }
    private Map<String,Object> snapshot(ProjectReworkLaborDO fact,ProjectReworkLaborPrice price,LocalDate date,Long ledgerId) {
        Map<String,Object> values=new LinkedHashMap<>();values.put("laborId",fact.getId());price.fillSnapshot(values);
        values.put("feeDate",date.toString());values.put("laborMonth",YearMonth.from(date).toString());
        values.put("costLedgerId",ledgerId);values.put("requestId",fact.getRequestId());return values;
    }
    private void audit(ProjectReworkLaborDO fact,Long operator,String action,String name,String reason,
                       Map<String,Object> before,Map<String,Object> after,String node) {
        Long auditId=operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project_rework_record").bizId(fact.getReworkId()).projectId(fact.getProjectId())
                .actionType(action).actionName(name).operatorUserId(operator).reason(reason)
                .beforeSnapshot(before).afterSnapshot(after).remark(fact.getRemark()).build());
        if(auditId==null || auditId<=0) throw invalidParamException(node+"失败：操作审计记录未保存");
    }
    private <T> T atNode(String node,Supplier<T> action) {
        try{return action.get();}
        catch(ServiceException failure){log.warn("{}失败：{}",node,failure.getMessage());
            if(failure.getMessage()!=null && failure.getMessage().startsWith(node)) throw failure;
            throw invalidParamException(node+"失败：业务校验或成本处理未完成，请核对后重试");}
        catch(RuntimeException failure){log.error("{}失败：数据读取、保存或关联成本处理异常",node,failure);
            throw invalidParamException(node+"失败：数据处理未完成，请稍后重试");}
    }
}
