package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.*;
import cn.iocoder.yudao.module.project.dal.mysql.finance.*;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Supplier;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpensePolicy.*;

/** 记录、有效分摊、完整请求载荷和操作审计必须同事务保存。 */
@Service
@Slf4j
public class ProjectMonthlyExpenseService {
    @Resource private ProjectMonthlyExpenseMapper expenseMapper;
    @Resource private ProjectMonthlyExpenseGroupMapper groupMapper;
    @Resource private ProjectMonthlyExpenseCommandMapper commandMapper;
    @Resource private ProjectMonthlyExpenseLockService lockService;
    @Resource private ProjectOperationLogService operationLogService;
    @Resource private ProjectMonthlyExpenseAllocationService allocationService;
    @Resource private ProjectMonthlyExpenseResultService resultService;

    @Transactional(rollbackFor=Exception.class,isolation=Isolation.READ_COMMITTED)
    public Long create(ProjectMonthlyExpenseCreateReqVO request,Long operator,Long deptId) {
        return atNode("月度费用录入",()->{
            String node="月度费用录入";
            if(request==null)throw invalidParamException(node+"失败：录入参数不能为空");
            identity(operator,node);requestId(request.getRequestId(),node);
            YearMonth month=month(request.getExpenseMonth(),node);type(request.getExpenseType(),node);
            BigDecimal amount=amount(request.getTotalAmount(),node);
            BigDecimal rate=ProjectTaxMoney.rate(request.getTaxRate(),node+"失败");
            Map<String,Object> payload=new LinkedHashMap<>();
            payload.put("expenseMonth",month.toString());payload.put("expenseType",request.getExpenseType());
            payload.put("totalAmount",amount.toPlainString());
            // 税率为零的录入与旧请求等价，可重放既有防重记录。
            if(rate.signum()>0)putRate(payload,"taxRate",rate);
            lockService.lockMonths(Collections.singletonList(month));
            ProjectMonthlyExpenseCommandDO retry=commandMapper.selectRequest(operator,CREATE,request.getRequestId());
            if(retry!=null)return replay(retry,payload,node);
            ProjectMonthlyExpenseGroupDO group=groupMapper.selectGroup(month.toString(),request.getExpenseType());
            if(group==null) {
                group=new ProjectMonthlyExpenseGroupDO();group.setExpenseMonth(month.toString());
                group.setExpenseType(request.getExpenseType());group.setConfirmedTotalAmount(BigDecimal.ZERO);
                group.setVersion(0L);group.setTotalBasis(BigDecimal.ZERO);
                group.setProjectAmount(BigDecimal.ZERO);group.setCompanyAmount(BigDecimal.ZERO);
                group.setTenantId(TenantContextHolder.getRequiredTenantId());
                if(groupMapper.insert(group)!=1 || group.getId()==null)throw invalidParamException(node+"失败：月份类型分组未保存");
            }
            ProjectMonthlyExpenseDO record=new ProjectMonthlyExpenseDO();record.setGroupId(group.getId());
            record.setExpenseMonth(month.toString());record.setExpenseType(request.getExpenseType());
            record.setTotalAmount(amount);record.setStatus("pending");record.setOperatorUserId(operator);
            record.setTaxRate(rate);record.setNetTotalAmount(ProjectTaxMoney.net(amount,rate));
            record.setTenantId(TenantContextHolder.getRequiredTenantId());
            requireGroup(record,group,node);
            if(expenseMapper.insert(record)!=1 || record.getId()==null)throw invalidParamException(node+"失败：待确认记录未保存");
            Long auditId=audit(record,operator,deptId,CREATE,"新增月度费用",Collections.emptyMap(),snapshot(record,group),node);
            saveCommand(record,operator,CREATE,request.getRequestId(),payload,auditId,node);
            log.info("月度费用录入完成：记录编号={}，月份={}，类型={}，含税金额={}，待确认有效金额={}，未入账",
                    record.getId(),month,record.getExpenseType(),amount,effectiveTotal(record,node));
            return record.getId();
        });
    }

    @Transactional(rollbackFor=Exception.class,isolation=Isolation.READ_COMMITTED)
    public void update(ProjectMonthlyExpenseUpdateReqVO request,Long operator,Long deptId) {
        atNode("月度费用修改",()->{
            String node="月度费用修改";
            if(request==null)throw invalidParamException(node+"失败：修改参数不能为空");
            identity(operator,node);identity(request.getId(),node);requestId(request.getRequestId(),node);
            BigDecimal amount=amount(request.getTotalAmount(),node),expected=amount(request.getExpectedTotalAmount(),node);
            ProjectMonthlyExpenseDO reference=expenseMapper.selectById(request.getId());requireRecord(reference,node);
            ProjectMonthlyExpenseLockService.LockedScope scope=lockService.lockForMonths(
                    Collections.singletonList(month(reference.getExpenseMonth(),node)),Collections.emptyList());
            Map<String,Object> payload=new LinkedHashMap<>();payload.put("id",request.getId().toString());
            payload.put("totalAmount",amount.toPlainString());payload.put("expectedTotalAmount",expected.toPlainString());
            BigDecimal requestedRate=optionalRate(request.getTaxRate(),node);
            BigDecimal expectedRate=optionalRate(request.getExpectedTaxRate(),node);
            putRate(payload,"taxRate",requestedRate);
            putExpected(payload,expectedRate,request.getExpectedAllocationVersion());
            ProjectMonthlyExpenseCommandDO retry=commandMapper.selectRequest(operator,UPDATE,request.getRequestId());
            if(retry!=null){replay(retry,payload,node);return null;}
            ProjectMonthlyExpenseDO record=expenseMapper.selectCurrent(request.getId());requireRecord(record,node);
            if(!Objects.equals(reference.getGroupId(),record.getGroupId())
                    || !Objects.equals(reference.getExpenseMonth(),record.getExpenseMonth())
                    || !Objects.equals(reference.getExpenseType(),record.getExpenseType()))
                throw invalidParamException(node+"失败：费用归属已变化，请刷新后重试");
            if(!"pending".equals(record.getStatus()) && !"confirmed".equals(record.getStatus()))
                throw invalidParamException(node+"失败：费用状态无效，请核对");
            if(record.getTotalAmount()==null || record.getTotalAmount().compareTo(expected)!=0)
                throw invalidParamException(node+"失败：金额已被修改，请主动刷新后重新填写");
            ProjectMonthlyExpenseGroupDO group=groupMapper.selectById(record.getGroupId());requireGroup(record,group,node);
            requireExpectedTaxAndVersion(record,group,expectedRate,request.getExpectedAllocationVersion(),node);
            BigDecimal rate=ProjectTaxMoney.resolveRate(record.getTaxRate(),requestedRate,node+"失败");
            Map<String,Object> before=snapshot(record,group);
            record.setTotalAmount(amount);record.setTaxRate(rate);
            record.setNetTotalAmount(ProjectTaxMoney.net(amount,rate));
            if(expenseMapper.updateById(record)!=1)throw invalidParamException(node+"失败：费用金额未保存");
            if("confirmed".equals(record.getStatus()))allocationService.apply(group,scope,operator,false);
            Long auditId=audit(record,operator,deptId,UPDATE,"修改月度费用",before,snapshot(record,group),node);
            saveCommand(record,operator,UPDATE,request.getRequestId(),payload,auditId,node);
            log.info("月度费用修改完成：记录编号={}，原含税金额={}，新含税金额={}，新有效金额={}，状态={}",
                    record.getId(),expected,amount,effectiveTotal(record,node),record.getStatus());
            return null;
        });
    }

    @Transactional(rollbackFor=Exception.class,isolation=Isolation.READ_COMMITTED)
    public void confirm(ProjectMonthlyExpenseConfirmReqVO request,Long operator,Long deptId) {
        atNode("月度费用确认",()->{
            String node="月度费用确认";
            if(request==null)throw invalidParamException(node+"失败：确认参数不能为空");
            identity(operator,node);identity(request.getId(),node);requestId(request.getRequestId(),node);
            BigDecimal expected=amount(request.getExpectedTotalAmount(),node);
            ProjectMonthlyExpenseDO reference=expenseMapper.selectById(request.getId());requireRecord(reference,node);
            ProjectMonthlyExpenseLockService.LockedScope scope=lockService.lockForMonths(
                    Collections.singletonList(month(reference.getExpenseMonth(),node)),Collections.emptyList());
            Map<String,Object> payload=new LinkedHashMap<>();payload.put("id",request.getId().toString());
            payload.put("expectedTotalAmount",expected.toPlainString());
            BigDecimal expectedRate=optionalRate(request.getExpectedTaxRate(),node);
            putExpected(payload,expectedRate,request.getExpectedAllocationVersion());
            ProjectMonthlyExpenseCommandDO retry=commandMapper.selectRequest(operator,CONFIRM,request.getRequestId());
            if(retry!=null){replay(retry,payload,node);return null;}
            ProjectMonthlyExpenseDO record=expenseMapper.selectCurrent(request.getId());requireRecord(record,node);
            if(!Objects.equals(reference.getGroupId(),record.getGroupId())
                    || !Objects.equals(reference.getExpenseMonth(),record.getExpenseMonth())
                    || !Objects.equals(reference.getExpenseType(),record.getExpenseType()))
                throw invalidParamException(node+"失败：费用归属已变化，请刷新后重试");
            if(!"pending".equals(record.getStatus()))throw invalidParamException(node+"失败：费用已确认或状态无效，请刷新后核对");
            if(record.getTotalAmount()==null || record.getTotalAmount().compareTo(expected)!=0)
                throw invalidParamException(node+"失败：金额已被修改，请主动刷新后重新填写");
            ProjectMonthlyExpenseGroupDO group=groupMapper.selectById(record.getGroupId());requireGroup(record,group,node);
            requireExpectedTaxAndVersion(record,group,expectedRate,request.getExpectedAllocationVersion(),node);
            Map<String,Object> before=snapshot(record,group);
            record.setStatus("confirmed");record.setConfirmUserId(operator);record.setConfirmTime(LocalDateTime.now());
            if(expenseMapper.updateById(record)!=1)throw invalidParamException(node+"失败：确认状态未保存");
            allocationService.apply(group,scope,operator,false);
            Long auditId=audit(record,operator,deptId,CONFIRM,"确认月度费用",before,snapshot(record,group),node);
            saveCommand(record,operator,CONFIRM,request.getRequestId(),payload,auditId,node);
            log.info("月度费用确认完成：记录编号={}，含税金额={}，确认有效金额={}，分摊版本={}",
                    record.getId(),expected,effectiveTotal(record,node),group.getVersion());
            return null;
        });
    }
    private static BigDecimal optionalRate(BigDecimal value,String node) {
        return value==null?null:ProjectTaxMoney.rate(value,node+"失败");
    }
    private static void putRate(Map<String,Object> payload,String key,BigDecimal rate) {
        if(rate!=null)payload.put(key,rate.stripTrailingZeros().toPlainString());
    }
    private static void putExpected(Map<String,Object> payload,BigDecimal rate,String version) {
        putRate(payload,"expectedTaxRate",rate);
        if(version!=null)payload.put("expectedAllocationVersion",version);
    }
    private static void requireExpectedTaxAndVersion(ProjectMonthlyExpenseDO record,ProjectMonthlyExpenseGroupDO group,
            BigDecimal rate,String version,String node) {
        if(rate!=null && rate.compareTo(ProjectTaxMoney.rate(record.getTaxRate(),node+"失败"))!=0)
            throw invalidParamException(node+"失败：税率已变化，请刷新后重新核对");
        if(version!=null && !version.equals(group.getVersion().toString()))
            throw invalidParamException(node+"失败：月度分摊版本已变化，请刷新后重新核对");
    }
    private Long replay(ProjectMonthlyExpenseCommandDO command,Map<String,Object> payload,String node) {
        if(!Objects.equals(command.getTenantId(),TenantContextHolder.getRequiredTenantId())
                || !JsonUtils.toJsonString(payload).equals(command.getRequestPayload()))
            throw invalidParamException(node+"失败：同一提交标识对应的原始请求内容不一致");
        if(command.getResultId()==null || command.getAuditId()==null)
            throw invalidParamException(node+"失败：原请求结果或审计记录不完整，请核对");
        log.info("{}重试完成：记录编号={}，复用原结果，未回写旧金额",node,command.getResultId());
        return command.getResultId();
    }
    private void saveCommand(ProjectMonthlyExpenseDO record,Long operator,String action,String key,
                             Map<String,Object> payload,Long auditId,String node) {
        ProjectMonthlyExpenseCommandDO command=new ProjectMonthlyExpenseCommandDO();
        command.setGroupId(record.getGroupId());command.setRecordId(record.getId());command.setActionType(action);
        command.setRequestId(key);command.setOperatorUserId(operator);command.setRequestPayload(JsonUtils.toJsonString(payload));
        command.setResultId(record.getId());command.setAuditId(auditId);
        command.setTenantId(TenantContextHolder.getRequiredTenantId());
        if(commandMapper.insert(command)!=1 || command.getId()==null)throw invalidParamException(node+"失败：请求幂等记录未保存");
    }
    private Long audit(ProjectMonthlyExpenseDO record,Long operator,Long deptId,String action,String name,
                       Map<String,Object> before,Map<String,Object> after,String node) {
        Long id=operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT).bizId(record.getGroupId()).actionType(action).actionName(name)
                .operatorUserId(operator).operatorDeptId(deptId).beforeSnapshot(before).afterSnapshot(after).build());
        if(id==null || id<=0)throw invalidParamException(node+"失败：操作记录未保存");
        return id;
    }
    private Map<String,Object> snapshot(ProjectMonthlyExpenseDO record,ProjectMonthlyExpenseGroupDO group) {
        return resultService.snapshot(record,group);
    }
    static void requireRecord(ProjectMonthlyExpenseDO record,String node) {
        if(record==null || !Objects.equals(record.getTenantId(),TenantContextHolder.getRequiredTenantId()))
            throw invalidParamException(node+"失败：费用记录不存在或无权访问");
    }
    static void requireGroup(ProjectMonthlyExpenseDO record,ProjectMonthlyExpenseGroupDO group,String node) {
        if(group==null || group.getId()==null
                || !Objects.equals(group.getTenantId(),TenantContextHolder.getRequiredTenantId())
                || group.getVersion()==null || group.getVersion()<0 || group.getConfirmedTotalAmount()==null
                || group.getTotalBasis()==null || group.getProjectAmount()==null || group.getCompanyAmount()==null
                || group.getConfirmedTotalAmount().signum()<0 || group.getTotalBasis().signum()<0
                || group.getProjectAmount().signum()<0 || group.getCompanyAmount().signum()<0)
            throw invalidParamException(node+"失败：月份类型分组信息不一致，请核对");
        month(group.getExpenseMonth(),node);type(group.getExpenseType(),node);
        if(record!=null && (!Objects.equals(record.getGroupId(),group.getId())
                || !Objects.equals(record.getExpenseMonth(),group.getExpenseMonth())
                || !Objects.equals(record.getExpenseType(),group.getExpenseType())))
            throw invalidParamException(node+"失败：费用记录与月份类型分组不一致");
        if(group.getVersion()==0L && (group.getConfirmedTotalAmount().signum()!=0
                || group.getTotalBasis().signum()!=0 || group.getProjectAmount().signum()!=0
                || group.getCompanyAmount().signum()!=0 || group.getTailProjectId()!=null
                || (record!=null && "confirmed".equals(record.getStatus()))))
            throw invalidParamException(node+"失败：已确认费用缺少有效分摊版本，请核对");
    }
    private <T> T atNode(String node,Supplier<T> action) {
        try{return action.get();}
        catch(ServiceException failure){log.warn("{}失败：{}",node,failure.getMessage());
            if(failure.getMessage()!=null && failure.getMessage().startsWith("月度费用"))throw failure;
            throw invalidParamException(node+"失败：关联记录处理未完成，请核对后重试");}
        catch(RuntimeException failure){log.error("{}失败：数据或审计处理异常，事务整体回滚",node,failure);
            throw invalidParamException(node+"失败：数据处理未完成，请稍后重试");}
    }
}
