package cn.iocoder.yudao.module.project.service.stockcost;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.*;
import javax.annotation.Resource;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentPostingDTO.*;
import static cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentStatePolicy.*;

/** 非BPM调用的整笔事务执行器；仅影响集合变化最多尝试两次。 */
@Service
public class ProjectStockCostAdjustmentPostingExecutor {
    @Resource private PlatformTransactionManager transactionManager;
    @Resource private ProjectStockCostAdjustmentPostingService postingService;
    public Result execute(Command command){
        require(!TransactionSynchronizationManager.isActualTransactionActive(),"已有审批事务必须直接调用同事务入账核心");
        TransactionTemplate transaction=new TransactionTemplate(transactionManager);
        for(int attempt=0;attempt<2;attempt++){
            try{return transaction.execute(status->postingService.postInTransaction(command));}
            catch(AffectedScopeChangedException e){if(attempt==1)throw e;}
        }
        throw new IllegalStateException("库存成本调整事务未执行");
    }
}
