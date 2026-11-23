package cn.iocoder.yudao.module.project.service.labor;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectProcessLaborDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.labor.ProjectProcessLaborMapper;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.cost.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
/** 调用方持有项目→工序行锁，并与派工历史共享事务。实际开始与追加均在同一事务消费费用事实。 */
@Service @Slf4j
public class ProjectProcessLaborService {
 private static final String NODE="工序追加工费";
 private static final ZoneId ZONE=ZoneId.of("Asia/Shanghai");
 @Resource private ProjectProcessLaborMapper laborMapper;
 @Resource private ProjectCostLedgerPostingService postingService;
 public boolean isRetry(ProjectProcessTaskDO task,Long dept,Long user,Long operator,String action,String reason,
                        BigDecimal amount,LocalDate feeDate,String requestId) {
  return isRetry(task,dept,user,operator,action,reason,amount,null,feeDate,requestId,LocalDate.now(ZONE));
 }
 public boolean isRetry(ProjectProcessTaskDO task,Long dept,Long user,Long operator,String action,String reason,
                        BigDecimal amount,BigDecimal taxRate,LocalDate feeDate,String requestId,LocalDate operationDate) {
  if(operationDate==null) throw failure("操作日期不能为空");
  BigDecimal rate=ProjectTaxMoney.rate(taxRate,NODE+"失败");
  if(amount==null&&feeDate==null&&requestId==null&&rate.signum()==0) return false;
  validate(amount,feeDate,requestId);
  ProjectProcessLaborDO old=laborMapper.selectByRequest(task.getId(),operator,requestId);
  if(old!=null){
   if(old.getAmount().compareTo(amount)!=0||ProjectTaxMoney.rate(old.getTaxRate(),NODE+"失败").compareTo(rate)!=0
    ||!Objects.equals(old.getFeeDate(),feeDate)
    ||!Objects.equals(old.getOwnerDeptId(),dept)||!Objects.equals(old.getOwnerUserId(),user)
    ||!Objects.equals(old.getActionType(),action)||!Objects.equals(old.getReason(),reason))
    throw failure("同一提交标识对应的金额、税率、日期、人员、部门、动作或原因不一致");
   log.info("工序追加工费重试成功：工序编号={}，费用编号={}，未重复派工或计费",task.getId(),old.getId());
   return true;
  }
  if(feeDate.isBefore(operationDate)) throw failure("费用日期只能为今天及以后");
  return false;
 }
 public void preserveInitial(ProjectProcessTaskDO task){
  // 尚未分派的任务没有原负责人；首次有效分派后再固定归属。旧空快照不虚构金额。
  if(task.getInitialLaborAmount()==null||task.getOwnerUserId()==null) return;
  if(laborMapper.selectByTaskId(task.getId()).stream().anyMatch(r->"initial".equals(r.getKind()))) return;
  insert(ProjectProcessLaborDO.builder().projectId(task.getProjectId()).processTaskId(task.getId()).kind("initial")
   .amount(task.getInitialLaborAmount()).taxRate(task.getTaxRate()).netAmount(task.getNetInitialLaborAmount())
   .ownerDeptId(task.getOwnerDeptId()).ownerUserId(task.getOwnerUserId())
   .operatorUserId(0L).requestId("initial").actionType("initial")
   .totalLaborAmount(ProjectTaxMoney.effective(task.getInitialLaborAmount(),task.getNetInitialLaborAmount())).build());
 }
 public void recordAdditional(ProjectProcessTaskDO task,Long dept,Long user,Long operator,String action,String reason,
                              BigDecimal amount,LocalDate feeDate,String requestId,Long historyId){
  recordAdditional(task,dept,user,operator,action,reason,amount,null,feeDate,requestId,historyId,LocalDate.now(ZONE));
 }
 public ProjectProcessLaborDO recordAdditional(ProjectProcessTaskDO task,Long dept,Long user,Long operator,String action,String reason,
                              BigDecimal amount,BigDecimal taxRate,LocalDate feeDate,String requestId,Long historyId,LocalDate operationDate){
  if(amount==null) return null;
  if(operationDate==null) throw failure("操作日期不能为空");
  try {
   validate(amount,feeDate,requestId);
   if(historyId==null) throw failure("派工历史保存未完成");
   BigDecimal rate=ProjectTaxMoney.rate(taxRate,NODE+"失败");
   BigDecimal net=ProjectTaxMoney.net(amount,rate);
   BigDecimal initial=ProjectTaxMoney.effective(task.getInitialLaborAmount(),task.getNetInitialLaborAmount());
   BigDecimal additional=laborMapper.selectByTaskId(task.getId()).stream().filter(r->"additional".equals(r.getKind()))
    .map(row->ProjectTaxMoney.effective(row.getAmount(),row.getNetAmount())).reduce(BigDecimal.ZERO,BigDecimal::add);
   ProjectProcessLaborDO record=ProjectProcessLaborDO.builder().projectId(task.getProjectId()).processTaskId(task.getId())
    .kind("additional").actionType(action).amount(amount).taxRate(rate).netAmount(net)
    .ownerDeptId(dept).ownerUserId(user).operatorUserId(operator)
    .reason(reason).requestId(requestId).feeDate(feeDate).dispatchHistoryId(historyId)
    .totalLaborAmount(initial==null?null:initial.add(additional).add(ProjectTaxMoney.effective(amount,net))).build();
   insert(record);
   if(task.getStartTime()!=null) post(record,operationDate);
   log.info("工序追加工费保存成功：工序编号={}，费用编号={}，金额={}，新负责人={}，实际发生日期={}",task.getId(),record.getId(),amount,user,record.getOccurDate());
   return record;
  }catch(ServiceException failure){log.warn("工序追加工费失败：工序编号={}，原因={}",task.getId(),failure.getMessage());throw failure;}
  catch(RuntimeException failure){log.error("工序追加工费失败：事实保存或成本入账异常，工序编号={}",task.getId(),failure);throw failure("数据保存或成本入账未完成，请重试");}
 }
 // 已由开始入口校验任务负责人、租户并持有项目→任务锁；内部记账不再要求操作者是项目负责人。
 @cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission(enable = false)
 public void postAtStart(ProjectProcessTaskDO task,LocalDateTime startTime){
  try {
   if(task.getInitialLaborAmount()==null) throw invalidParamException("工序开始工费入账失败：初始工费快照缺失，请核对工序");
   preserveInitial(task);
   List<ProjectProcessLaborDO> records=laborMapper.selectByTaskId(task.getId());
   records.sort(Comparator.comparing(ProjectProcessLaborDO::getId));
   for(ProjectProcessLaborDO record:records){
    if(record.getLedgerId()==null) post(record,startTime.toLocalDate());
   }
   log.info("工序开始工费入账完成：工序编号={}，实际开始日期={}",task.getId(),startTime.toLocalDate());
  }catch(ServiceException failure){log.warn("工序开始工费入账失败：工序编号={}，原因={}",task.getId(),failure.getMessage());throw failure;}
  catch(RuntimeException failure){log.error("工序开始工费入账失败：事实保存或成本入账异常，工序编号={}",task.getId(),failure);throw invalidParamException("工序开始工费入账失败：数据保存或成本入账未完成，请重试");}
 }
 public void post(ProjectProcessLaborDO record,LocalDate occurDate){
  String source = "initial".equals(record.getKind()) ? "process_initial_labor" : "process_dispatch_labor";
  Long ledgerId=postingService.post(ProjectCostLedgerPostReqDTO.builder().idempotencyKey(source+":"+record.getId())
   .projectId(record.getProjectId()).sourceType(source).sourceId(record.getId())
   .sourceDocumentId(record.getProcessTaskId()).personId(record.getOwnerUserId()).costType("labor")
   .amount(ProjectTaxMoney.effective(record.getAmount(),record.getNetAmount())).occurDate(occurDate).remark("工序"+("initial".equals(record.getKind())?"初始":"追加")+"工费").build());
  if(ledgerId==null) throw failure("实际成本入账未完成");
  record.setLedgerId(ledgerId);record.setOccurDate(occurDate);
  if(laborMapper.updateById(record)!=1) throw failure("费用入账状态保存未完成");
 }
 private void insert(ProjectProcessLaborDO row){if(laborMapper.insert(row)!=1||row.getId()==null) throw failure("工费事实保存未完成");}
 private void validate(BigDecimal amount,LocalDate date,String requestId){
  if(amount==null||amount.signum()<0||amount.scale()>2||amount.compareTo(new BigDecimal("9999999999999999.99"))>0)
   throw failure("金额必须非负且最多16位整数和2位小数");
  if(date==null) throw failure("费用日期不能为空");
  if(requestId==null||requestId.trim().isEmpty()||requestId.length()>64) throw failure("提交标识不能为空且不能超过64个字符");
 }
 private ServiceException failure(String reason){return invalidParamException(NODE+"失败："+reason);}
}
