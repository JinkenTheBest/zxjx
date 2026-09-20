package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;

/** 库存流水基类不是 BaseDO，必须显式记录实际登录操作者，不能依赖默认填充。 */
public final class ProjectStockLedgerAudit {
    private ProjectStockLedgerAudit() { }

    public static void fillOperator(ProjectStockLedgerDO ledger) {
        fillOperator(ledger, SecurityFrameworkUtils.getLoginUserId());
    }

    public static void fillOperator(ProjectStockLedgerDO ledger, Long operatorId) {
        if (operatorId == null) {
            throw new IllegalStateException("库存变更缺少操作人，已取消操作");
        }
        ledger.setCreator(operatorId.toString());
    }
}
