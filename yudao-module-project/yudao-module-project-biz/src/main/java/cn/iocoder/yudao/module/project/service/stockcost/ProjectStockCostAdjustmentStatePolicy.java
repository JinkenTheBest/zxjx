package cn.iocoder.yudao.module.project.service.stockcost;

import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostAdjustmentDO;
import java.util.Objects;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 仅成本调整入账状态，不承担角色或BPM路由。 */
public final class ProjectStockCostAdjustmentStatePolicy {
    private ProjectStockCostAdjustmentStatePolicy() {}
    public static void require(boolean condition,String reason) {
        if(!condition)throw invalidParamException("库存成本调整入账失败："+reason);
    }
    public static void validate(ProjectStockCostAdjustmentDO a,ProjectStockCostAdjustmentPostingDTO.Command c) {
        require(a!=null && !Boolean.TRUE.equals(a.getDeleted()),"调整单不存在");
        require(c!=null && c.getOperatorUserId()!=null && c.getOperatorUserId()>0,"实际操作人不能为空");
        require(Objects.equals(a.getCheckRound(),c.getCheckRound()) && a.getCheckRound()!=null && a.getCheckRound()>0
                && Objects.equals(a.getCheckedPriceVersion(),c.getCheckedPriceVersion())
                && a.getProcessInstanceId()!=null && Objects.equals(a.getProcessInstanceId(),c.getProcessInstanceId()),"流程或核对轮次已变化，请重新读取");
        require("finance_pending".equals(a.getStatus()) || "posted".equals(a.getStatus()),"当前状态不允许财务入账");
        require(a.getReason()!=null && !a.getReason().trim().isEmpty() && a.getReason().length()<=500,"调整原因必须为1至500个字符");
        require(ProjectStockCostAdjustmentCalculator.fits(a.getTargetUnitPrice(),24,8) && a.getTargetUnitPrice().signum()>0,"正式单价必须大于0且最多8位小数");
        require(a.getCheckerUserId()!=null && a.getCheckTime()!=null && a.getCheckedPriceVersion()!=null && a.getCheckedUnitPrice()!=null,"仓库核对事实不完整");
    }
    /** 唯一可重试信号；不得在原事务内捕获后继续。 */
    public static final class AffectedScopeChangedException extends RuntimeException {
        public AffectedScopeChangedException(){super("库存成本调整影响集合已变化，须回滚后重新核对整笔事务");}
    }
}
