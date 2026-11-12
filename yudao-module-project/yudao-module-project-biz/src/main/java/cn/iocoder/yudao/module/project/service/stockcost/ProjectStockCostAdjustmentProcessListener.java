package cn.iocoder.yudao.module.project.service.stockcost;

import cn.iocoder.yudao.module.bpm.api.event.*;
import cn.iocoder.yudao.module.bpm.framework.flowable.core.util.FlowableUtils;
import org.flowable.engine.HistoryService;
import org.flowable.engine.history.HistoricProcessInstance;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import javax.annotation.Resource;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentProcessGate.PREFIX;

/** 沿现有同步事件总线；新业务前缀独立分派，不按当前配置key认领旧实例。 */
@Component
public class ProjectStockCostAdjustmentProcessListener {
    @Resource private ProjectStockCostAdjustmentProcessService processService;
    @Resource private HistoryService historyService;
    @EventListener public void before(BpmTaskApproveBeforeEvent event){
        if(event.getInstance().getBusinessKey()==null || !event.getInstance().getBusinessKey().startsWith(PREFIX))return;
        FlowableUtils.execute(event.getTask().getTenantId(),()->processService.beforeApprove(event));
    }
    @EventListener public void completed(BpmTaskCompletedEvent event){
        HistoricProcessInstance pi=historyService.createHistoricProcessInstanceQuery().processInstanceId(event.getProcessInstanceId()).singleResult();
        if(pi==null || pi.getBusinessKey()==null || !pi.getBusinessKey().startsWith(PREFIX))return;
        FlowableUtils.execute(event.getTenantId(),()->processService.onTaskCompleted(event));
    }
    @EventListener public void result(BpmProcessInstanceStatusEvent event){
        if(event.getBusinessKey()==null || !event.getBusinessKey().startsWith(PREFIX))return;
        processService.onProcessResult(event);
    }
}
