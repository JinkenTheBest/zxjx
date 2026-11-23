package cn.iocoder.yudao.module.project.service.cost;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.springframework.transaction.annotation.Propagation;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_LEDGER_SOURCE_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;

@Service
@Validated
public class ProjectCostLedgerServiceImpl implements ProjectCostLedgerService {

    private static final String MATERIAL_COST_TYPE = "material";
    private static final String REWORK_COST_TYPE = "labor";

    @Resource
    private ProjectCostLedgerMapper projectCostLedgerMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createFromCostApply(ProjectCostApplyDO costApply) {
        lockProject(costApply.getProjectId());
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
                .amount(defaultDecimal(costApply.getEffectiveAmount()))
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

    /** 调用方持源领料锁；项目锁与汇总锁序一致，不再接收申请报价。 */
    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public Long createForNewlyApprovedMaterialRequisition(ProjectMaterialRequisitionDO requisition,
            BigDecimal bookingAmount, LocalDate occurDate, Long operatorUserId) {
        validateMaterialSource(requisition, occurDate);
        if (operatorUserId == null || operatorUserId <= 0 || bookingAmount == null || bookingAmount.signum() < 0
                || !cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentCalculator.fits(bookingAmount, 24, 8))
            throw materialFailure("实际操作人或最终入账金额无效");
        lockProject(requisition.getProjectId());
        // 仅由Posting首次分支调用；confirmed状态本身不能证明首次，源单锁及同事务保证一次提交。
        if (!projectCostLedgerMapper.readMaterialRequisition(TenantContextHolder.getRequiredTenantId(), requisition.getId()).isEmpty()) {
            throw materialFailure("首次批准已有项目材料成本，禁止重复入账或修复状态");
        }
        ProjectCostLedgerDO ledger = ProjectCostLedgerDO.builder().projectId(requisition.getProjectId())
                .sourceType(ProjectBizTypeConstants.MATERIAL_REQUISITION).sourceId(requisition.getId())
                .sourceDocumentId(requisition.getId()).costType(MATERIAL_COST_TYPE).amount(bookingAmount)
                .occurDate(occurDate).remark(requisition.getReason()).reverseFlag(false).build();
        ledger.setTenantId(TenantContextHolder.getRequiredTenantId());ledger.setCreator(operatorUserId.toString());
        if (projectCostLedgerMapper.insert(ledger) != 1) throw materialFailure("项目材料成本写入未完成");
        ProjectCostLedgerDO stored = projectCostLedgerMapper.lockMaterialRequisitionById(TenantContextHolder.getRequiredTenantId(), ledger.getId());
        if (stored == null || stored.getAmount() == null || bookingAmount.compareTo(stored.getAmount()) != 0
                || !operatorUserId.toString().equals(stored.getCreator())) throw materialFailure("项目材料成本落库金额或操作人不一致");
        return verifyMaterialCost(requisition, occurDate, java.util.Collections.singletonList(stored));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public Long requireMaterialRequisitionCost(ProjectMaterialRequisitionDO requisition, LocalDate occurDate) {
        validateMaterialSource(requisition, occurDate);
        lockProject(requisition.getProjectId());
        return verifyMaterialCost(requisition, occurDate, projectCostLedgerMapper.selectMaterialRequisitionCurrent(
                TenantContextHolder.getRequiredTenantId(), requisition.getId()));
    }

    private void validateMaterialSource(ProjectMaterialRequisitionDO requisition, LocalDate occurDate) {
        if (requisition == null || requisition.getId() == null || requisition.getId() <= 0
                || requisition.getProjectId() == null || requisition.getProjectId() <= 0 || occurDate == null
                || !ProjectApprovalStatusEnum.CONFIRMED.getStatus().equals(requisition.getApprovalStatus())) {
            throw materialFailure("来源单据、项目归属、状态或实际出库日期无效");
        }
    }

    private Long verifyMaterialCost(ProjectMaterialRequisitionDO requisition, LocalDate occurDate,
            List<ProjectCostLedgerDO> records) {
        if (records.size() != 1) throw materialFailure("原项目材料成本缺失或重复，请核对原单");
        ProjectCostLedgerDO row = records.get(0);
        if (!Objects.equals(row.getTenantId(), TenantContextHolder.getRequiredTenantId()) || Boolean.TRUE.equals(row.getDeleted())
                || !Objects.equals(row.getProjectId(), requisition.getProjectId())
                || !ProjectBizTypeConstants.MATERIAL_REQUISITION.equals(row.getSourceType())
                || !Objects.equals(row.getSourceId(), requisition.getId()) || !Objects.equals(row.getSourceDocumentId(), requisition.getId())
                || !MATERIAL_COST_TYPE.equals(row.getCostType()) || !occurDate.equals(row.getOccurDate())
                || Boolean.TRUE.equals(row.getReverseFlag()) || row.getReverseSourceId() != null) {
            throw materialFailure("原项目材料成本来源、归属、类型或日期不一致");
        }
        // 仅核来源合同；后续调价后的有效金额不能被最初FIFO金额覆盖。
        return row.getId();
    }

    private ServiceException materialFailure(String reason) {
        return new ServiceException(400, "领料审批失败：" + reason);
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
                .amount(defaultDecimal(rework.getEffectiveCostAmount()))
                .occurDate(rework.getFeeDate())
                .remark(rework.getReason())
                .build();
        requireSingleRowWrite("createFromRework.insert", projectCostLedgerMapper.insert(ledger));
        return ledger.getId();
    }

    @Override
    // 台账使用项目数据权限。子查询只判断来源状态，申请人部门权限与台账可见性无关。
    @DataPermission(excludeRules = DeptDataPermissionRule.class)
    public PageResult<ProjectCostLedgerDO> getCostLedgerPage(ProjectCostLedgerPageReqVO pageReqVO) {
        String costType = pageReqVO.getCostType();
        LambdaQueryWrapperX<ProjectCostLedgerDO> query = new LambdaQueryWrapperX<ProjectCostLedgerDO>()
                .eqIfPresent(ProjectCostLedgerDO::getProjectId, pageReqVO.getProjectId())
                .eqIfPresent(ProjectCostLedgerDO::getSourceType, pageReqVO.getSourceType())
                .eqIfPresent(ProjectCostLedgerDO::getSourceId, pageReqVO.getSourceId())
                .betweenIfPresent(ProjectCostLedgerDO::getOccurDate, pageReqVO.getOccurDate());
        // 与项目汇总的实际成本口径一致，分页前排除旧采购、报工及外协虚拟损耗。
        query.notIn(ProjectCostLedgerDO::getSourceType, "project_purchase_inbound", "project_purchase_inbound_reverse", "work_report");
        query.and(part -> part.ne(ProjectCostLedgerDO::getCostType, "outsourcing_loss")
                .or().notIn(ProjectCostLedgerDO::getSourceType, "outsourcing_reconciliation", "outsourcing_reconciliation_reverse"));
        boolean feeHistoryLookup = ProjectBizTypeConstants.COST_APPLY.equals(pageReqVO.getSourceType())
                && pageReqVO.getSourceId() != null;
        if (!feeHistoryLookup) {
            projectCostLedgerMapper.restrictToConfirmedFeeSources(query);
        }
        if ("labor".equals(costType)) {
            // 历史返工流水原分类为 rework，与新返工工费一起按人工筛选。
            query.and(part -> part.eq(ProjectCostLedgerDO::getCostType, "labor")
                    .or(nested -> nested.eq(ProjectCostLedgerDO::getSourceType, "rework_record")
                            .eq(ProjectCostLedgerDO::getCostType, "rework")));
        } else if ("rework".equals(costType)) {
            query.eq(ProjectCostLedgerDO::getCostType, "rework")
                    .and(part -> part.isNull(ProjectCostLedgerDO::getSourceType)
                            .or().ne(ProjectCostLedgerDO::getSourceType, "rework_record"));
        } else {
            query.eqIfPresent(ProjectCostLedgerDO::getCostType, costType);
        }
        return projectCostLedgerMapper.selectPage(pageReqVO, query.orderByDesc(ProjectCostLedgerDO::getOccurDate)
                .orderByDesc(ProjectCostLedgerDO::getId));
    }

    private void lockProject(Long projectId) {
        // 与当前读汇总统一项目→台账锁序；权限及租户过滤与原项目汇总相同。
        if (projectBaseMapper.selectByIdForUpdate(projectId) == null) throw exception(PROJECT_NOT_EXISTS);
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
