package cn.iocoder.yudao.module.project.service.cost;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_LEDGER_SOURCE_STATUS_INVALID;

@Service
@Validated
public class ProjectCostLedgerServiceImpl implements ProjectCostLedgerService {

    private static final String MATERIAL_COST_TYPE = "material";
    private static final String REWORK_COST_TYPE = "rework";

    @Resource
    private ProjectCostLedgerMapper projectCostLedgerMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createFromCostApply(ProjectCostApplyDO costApply) {
        ProjectCostLedgerDO existingLedger = projectCostLedgerMapper.selectBySource(
                ProjectBizTypeConstants.COST_APPLY, costApply.getId());
        if (existingLedger != null) {
            return existingLedger.getId();
        }
        validateConfirmed(costApply.getApprovalStatus());
        ProjectCostLedgerDO ledger = ProjectCostLedgerDO.builder()
                .projectId(costApply.getProjectId())
                .sourceType(ProjectBizTypeConstants.COST_APPLY)
                .sourceId(costApply.getId())
                .costType(costApply.getCostType())
                .amount(defaultDecimal(costApply.getAmount()))
                .occurDate(costApply.getOccurDate())
                .remark(costApply.getDescription())
                .build();
        try {
            requireSingleRowWrite("createFromCostApply.insert", projectCostLedgerMapper.insert(ledger));
            return ledger.getId();
        } catch (DuplicateKeyException exception) {
            ProjectCostLedgerDO concurrentLedger = projectCostLedgerMapper.selectBySource(
                    ProjectBizTypeConstants.COST_APPLY, costApply.getId());
            if (concurrentLedger != null && concurrentLedger.getId() != null) {
                return concurrentLedger.getId();
            }
            throw exception;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createFromMaterialRequisition(ProjectMaterialRequisitionDO requisition,
            List<ProjectMaterialRequisitionItemDO> items) {
        ProjectCostLedgerDO existingLedger = projectCostLedgerMapper.selectBySource(
                ProjectBizTypeConstants.MATERIAL_REQUISITION, requisition.getId());
        if (existingLedger != null) {
            return existingLedger.getId();
        }
        validateConfirmed(requisition.getApprovalStatus());
        ProjectCostLedgerDO ledger = ProjectCostLedgerDO.builder()
                .projectId(requisition.getProjectId())
                .sourceType(ProjectBizTypeConstants.MATERIAL_REQUISITION)
                .sourceId(requisition.getId())
                .costType(MATERIAL_COST_TYPE)
                .amount(sumMaterialAmount(items))
                .occurDate(toLocalDate(requisition.getCreateTime()))
                .remark(requisition.getReason())
                .build();
        requireSingleRowWrite("createFromMaterialRequisition.insert", projectCostLedgerMapper.insert(ledger));
        return ledger.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createFromRework(ProjectReworkRecordDO rework) {
        ProjectCostLedgerDO existingLedger = projectCostLedgerMapper.selectBySource(
                ProjectBizTypeConstants.REWORK_RECORD, rework.getId());
        if (existingLedger != null) {
            return existingLedger.getId();
        }
        validateReworkCostSource(rework.getStatus());
        ProjectCostLedgerDO ledger = ProjectCostLedgerDO.builder()
                .projectId(rework.getProjectId())
                .sourceType(ProjectBizTypeConstants.REWORK_RECORD)
                .sourceId(rework.getId())
                .costType(REWORK_COST_TYPE)
                .amount(defaultDecimal(rework.getCostAmount()))
                .occurDate(toLocalDate(rework.getFinishTime()))
                .remark(rework.getReason())
                .build();
        requireSingleRowWrite("createFromRework.insert", projectCostLedgerMapper.insert(ledger));
        return ledger.getId();
    }

    @Override
    public PageResult<ProjectCostLedgerDO> getCostLedgerPage(ProjectCostLedgerPageReqVO pageReqVO) {
        return projectCostLedgerMapper.selectPage(pageReqVO);
    }

    private void validateConfirmed(String approvalStatus) {
        if (ObjectUtil.notEqual(ProjectApprovalStatusEnum.CONFIRMED.getStatus(), approvalStatus)) {
            throw exception(COST_LEDGER_SOURCE_STATUS_INVALID);
        }
    }

    private void validateReworkCostSource(String status) {
        if (ObjectUtil.notEqual(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus(), status)
                && ObjectUtil.notEqual(ProjectReworkStatusEnum.RECHECK_QUALIFIED.getStatus(), status)
                && ObjectUtil.notEqual(ProjectReworkStatusEnum.RECHECK_UNQUALIFIED.getStatus(), status)) {
            throw exception(COST_LEDGER_SOURCE_STATUS_INVALID);
        }
    }

    private BigDecimal sumMaterialAmount(List<ProjectMaterialRequisitionItemDO> items) {
        if (items == null) {
            return BigDecimal.ZERO;
        }
        return items.stream()
                .map(this::calculateMaterialAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal calculateMaterialAmount(ProjectMaterialRequisitionItemDO item) {
        if (item == null) {
            return BigDecimal.ZERO;
        }
        if (item.getAmount() != null) {
            return item.getAmount();
        }
        return defaultDecimal(item.getQty()).multiply(defaultDecimal(item.getUnitPrice()))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private LocalDate toLocalDate(LocalDateTime time) {
        return time == null ? null : time.toLocalDate();
    }

    private BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private void requireSingleRowWrite(String operation, int actualRows) {
        if (actualRows != 1) {
            throw new IllegalStateException("Persistence write failed: operation=" + operation
                    + ", actualRows=" + actualRows + ", expectedRows=1");
        }
    }

}
