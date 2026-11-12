package cn.iocoder.yudao.module.project.service.cost;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;

import java.math.BigDecimal;
import java.time.LocalDate;

public interface ProjectCostLedgerService {

    Long createFromCostApply(ProjectCostApplyDO costApply);

    Long createForNewlyApprovedMaterialRequisition(ProjectMaterialRequisitionDO requisition,
            BigDecimal bookingAmount, LocalDate occurDate, Long operatorUserId);

    Long requireMaterialRequisitionCost(ProjectMaterialRequisitionDO requisition, LocalDate occurDate);

    Long createFromRework(ProjectReworkRecordDO rework);

    PageResult<ProjectCostLedgerDO> getCostLedgerPage(ProjectCostLedgerPageReqVO pageReqVO);

}
