package cn.iocoder.yudao.module.project.service.stockcost;

import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostAdjustmentDO;
import cn.iocoder.yudao.module.project.dal.mysql.stockcost.ProjectStockCostAdjustmentProcessMapper;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.runtime.ProcessInstance;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentCommandDTO.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentProcessGate.*;

/** 草稿及发起应用边界；拒绝/已提交单不允许覆盖原申请。 */
@Service
public class ProjectStockCostAdjustmentApplicationService {
    @Resource private ProjectStockCostAdjustmentProcessMapper mapper;
    @Resource private ProjectStockCostAdjustmentSourceService sourceService;
    @Resource private ProjectStockCostAdjustmentProcessGate gate;
    @Resource private ProjectApplicationProcessConfigService processConfigService;
    @Resource private BpmProcessInstanceApi processInstanceApi;
    @Resource private RuntimeService runtimeService;
    @Resource private RepositoryService repositoryService;

    @Transactional(rollbackFor=Exception.class)
    public Long createDraft(SaveDraft command,Long actor) {
        try {
        gate.permit(actor,"create");validate(command);require(command.getId()==null,"创建草稿不能指定已有调整单");
        ProjectStockCostAdjustmentDO source=sourceService.readSource(command);
        ProjectStockCostAdjustmentDO existing=mapper.findRequest(tenant(),command.getRequestKey());
        if(existing!=null){require(same(existing,command) && Objects.equals(existing.getApplicantUserId(),actor),"同一请求键对应的来源、价格、原因或操作人不一致");return existing.getId();}
        source.setRequestKey(command.getRequestKey());source.setAdjustmentNo("SCA-"+UUID.randomUUID().toString());
        savePrice(source,command,ProjectTaxMoney.rate(command.getTaxRate(),"库存成本调整"));
        source.setReason(command.getReason().trim());source.setStatus("draft");source.setCheckRound(0);
        source.setApplicantUserId(actor);source.setTenantId(tenant());source.setCreator(actor.toString());source.setUpdater(actor.toString());
        require(mapper.insert(source)==1,"草稿保存失败");
        gate.audit(source,actor,"stock_cost_create","创建成本调整草稿",Collections.emptyMap(),snapshot(source),source.getReason());return source.getId();
        }catch(RuntimeException e){throw commandFailure("创建草稿",e);}
    }
    @Transactional(rollbackFor=Exception.class)
    public void updateDraft(SaveDraft command,Long actor) {
        try {
        gate.permit(actor,"update");validate(command);require(command.getId()!=null,"调整单不能为空");
        ProjectStockCostAdjustmentDO old=mapper.lock(tenant(),command.getId());require(old!=null && "draft".equals(old.getStatus()),"仅草稿可以修改，拒绝后请另建申请");
        require(Objects.equals(old.getRequestKey(),command.getRequestKey()),"草稿请求键不能变更");
        ProjectStockCostAdjustmentDO changed=sourceService.readSource(command);Map<String,Object> before=snapshot(old);
        changed.setId(old.getId());changed.setAdjustmentNo(old.getAdjustmentNo());changed.setRequestKey(old.getRequestKey());changed.setStatus("draft");changed.setCheckRound(0);
        changed.setApplicantUserId(old.getApplicantUserId());changed.setTenantId(tenant());
        savePrice(changed,command,ProjectTaxMoney.resolveRate(old.getTaxRate(),command.getTaxRate(),"库存成本调整"));
        changed.setReason(command.getReason().trim());changed.setUpdater(actor.toString());
        require(mapper.updateDraftSource(tenant(),changed)==1,"草稿修改失败");
        ProjectStockCostAdjustmentDO saved=mapper.lock(tenant(),old.getId());
        gate.audit(saved,actor,"stock_cost_update","修改成本调整草稿",before,snapshot(saved),saved.getReason());
        }catch(RuntimeException e){throw commandFailure("修改草稿",e);}
    }
    @Transactional(rollbackFor=Exception.class)
    public void deleteDraft(Long id,Long actor) {
        try {
            gate.permit(actor,"update");require(id!=null && id>0,"调整单不能为空");
            ProjectStockCostAdjustmentDO draft=mapper.lock(tenant(),id);
            require(draft!=null,"调整单不存在或不属于当前租户");
            require("draft".equals(draft.getStatus()) && draft.getProcessInstanceId()==null && draft.getSubmitTime()==null,"仅未提交的成本调整草稿可以删除");
            Map<String,Object> before=snapshot(draft);
            require(mapper.deleteDraft(tenant(),id,actor.toString())==1,"草稿删除失败，请刷新核对状态");
            draft.setDeleted(true);draft.setUpdater(actor.toString());
            gate.audit(draft,actor,"stock_cost_delete","删除成本调整草稿",before,snapshot(draft),null);
        }catch(RuntimeException e){throw commandFailure("删除草稿",e);}
    }
    @Transactional(rollbackFor=Exception.class)
    public String submit(Submit command,Long actor) {
        try {
        gate.permit(actor,"submit");require(command!=null && command.getAdjustmentId()!=null,"调整单不能为空");
        ProjectStockCostAdjustmentDO a=mapper.lock(tenant(),command.getAdjustmentId());require(a!=null,"调整单不存在或不属于当前租户");
        if(!"draft".equals(a.getStatus())){require(a.getProcessInstanceId()!=null,"申请状态或流程绑定异常");return a.getProcessInstanceId();}
        SaveDraft source=new SaveDraft();source.setSourceDocumentId(a.getSourceDocumentId());source.setSourceItemId(a.getSourceItemId());source.setWarehouseId(a.getWarehouseId());
        ProjectStockCostAdjustmentDO current=sourceService.readSource(source);require(Objects.equals(current.getBatchId(),a.getBatchId()) && current.getInboundQty().compareTo(a.getInboundQty())==0,"原采购入库批次或数量已变化");
        String key=processConfigService.getStockCostAdjustmentProcessKey();gate.definition(key);
        Map<String,Object> before=snapshot(a);a.setProcessDefinitionKey(key);a.setStatus("warehouse_pending");a.setSubmitTime(LocalDateTime.now());a.setUpdater(actor.toString());require(mapper.updateById(a)==1,"提交状态保存失败");
        BpmProcessInstanceCreateReqDTO request=new BpmProcessInstanceCreateReqDTO();request.setProcessDefinitionKey(key);request.setBusinessKey(PREFIX+a.getId());request.setStartUserSelectAssignees(command.getStartUserSelectAssignees());
        Map<String,Object> variables=new HashMap<>();variables.put("stockCostAdjustmentId",a.getId().toString());variables.put(RESULT,"PENDING");request.setVariables(variables);
        String id=processInstanceApi.createProcessInstance(actor,request);require(id!=null,"审批流程未返回实例");
        ProcessInstance pi=runtimeService.createProcessInstanceQuery().processInstanceId(id).singleResult();
        require(pi!=null && Objects.equals(pi.getTenantId(),String.valueOf(tenant())) && Objects.equals(pi.getBusinessKey(),PREFIX+a.getId()) && key.equals(pi.getProcessDefinitionKey()),"实际流程实例与调整单绑定不符");
        gate.validateModel(repositoryService.getBpmnModel(pi.getProcessDefinitionId()));a.setProcessInstanceId(id);require(mapper.updateById(a)==1,"流程实例保存失败");
        Map<String,Object> saved=snapshot(a);saved.put("processDefinitionId",pi.getProcessDefinitionId());saved.put("warehouseTaskKey",WAREHOUSE);saved.put("financeTaskKey",FINANCE);saved.put("resultGatewayKey",GATEWAY);
        gate.audit(a,actor,"stock_cost_submit","提交库存成本调整",before,saved,a.getReason());return id;
        }catch(RuntimeException e){throw commandFailure("提交",e);}
    }
    private void validate(SaveDraft c){require(c!=null,"草稿不能为空");require(c.getRequestKey()!=null && c.getRequestKey().matches("[A-Za-z0-9:_-]{1,64}"),"请求幂等键无效，最多64个字符");
        require(c.getTargetUnitPrice()!=null && c.getTargetUnitPrice().signum()>0 && ProjectStockCostAdjustmentCalculator.fits(c.getTargetUnitPrice(),24,8),"正式单价必须大于0且最多8位小数");
        require(c.getReason()!=null && !c.getReason().trim().isEmpty() && c.getReason().length()<=500,"调整原因必须为1至500个字符");}
    private boolean same(ProjectStockCostAdjustmentDO a,SaveDraft c){return Objects.equals(a.getSourceDocumentId(),c.getSourceDocumentId()) && Objects.equals(a.getSourceItemId(),c.getSourceItemId()) && Objects.equals(a.getWarehouseId(),c.getWarehouseId()) && a.getTargetUnitPrice().compareTo(c.getTargetUnitPrice())==0 && a.getReason().equals(c.getReason().trim())
            && ProjectTaxMoney.rate(a.getTaxRate(),"库存成本调整").compareTo(ProjectTaxMoney.rate(c.getTaxRate(),"库存成本调整"))==0;}
    private void savePrice(ProjectStockCostAdjustmentDO row,SaveDraft command,java.math.BigDecimal taxRate){
        row.setTargetUnitPrice(command.getTargetUnitPrice());
        row.setTaxRate(taxRate);
        row.setNetTargetUnitPrice(ProjectTaxMoney.net(command.getTargetUnitPrice(),taxRate));
    }
}
