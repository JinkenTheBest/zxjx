package cn.iocoder.yudao.module.project.service.companycost;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.companycost.ProjectCompanyCostDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.mysql.companycost.ProjectCompanyCostMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** 公司领料派生成本。调用方已持源领料排他锁；source仅普通索引，不作为唯一键假设。 */
@Service
public class ProjectMaterialRequisitionCompanyCostService {
    @Resource private ProjectCompanyCostMapper companyCostMapper;

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public Long postForNewlyApproved(ProjectMaterialRequisitionDO requisition, BigDecimal amount, LocalDate date, Long operator) {
        validate(requisition, date);
        if (amount == null || amount.signum() < 0
                || !cn.iocoder.yudao.module.project.service.stockcost.ProjectStockCostAdjustmentCalculator.fits(amount, 24, 8)
                || operator == null || operator <= 0) {
            throw failure("公司材料最终金额或实际操作人无效");
        }
        // 仅由Posting首次分支调用；不能把已更新的confirmed状态当作首次依据。
        if (!companyCostMapper.readMaterialRequisition(TenantContextHolder.getRequiredTenantId(), requisition.getId()).isEmpty()) {
            throw failure("首次批准已有公司材料成本，禁止重复入账或修复状态");
        }
        ProjectCompanyCostDO row = new ProjectCompanyCostDO();
        row.setOccurDate(date);row.setCostType("material");row.setAmount(amount);row.setPurpose(requisition.getReason());
        row.setSourceType("MATERIAL_REQUISITION");row.setSourceId(requisition.getId());row.setSourceDocumentId(requisition.getId());
        row.setOperatorUserId(operator);row.setCreator(operator.toString());row.setTenantId(TenantContextHolder.getRequiredTenantId());
        if (companyCostMapper.insert(row) != 1) throw failure("公司材料成本写入未完成");
        ProjectCompanyCostDO stored = companyCostMapper.lockMaterialRequisitionById(TenantContextHolder.getRequiredTenantId(), row.getId());
        if (stored == null || stored.getAmount() == null || amount.compareTo(stored.getAmount()) != 0
                || !Objects.equals(operator, stored.getOperatorUserId()) || !operator.toString().equals(stored.getCreator())) {
            throw failure("公司材料成本落库金额或操作人不一致");
        }
        return verify(requisition, date, java.util.Collections.singletonList(stored));
    }

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public Long requireExisting(ProjectMaterialRequisitionDO requisition, LocalDate date) {
        validate(requisition, date);
        return verify(requisition, date, records(requisition));
    }

    private List<ProjectCompanyCostDO> records(ProjectMaterialRequisitionDO requisition) {
        return companyCostMapper.selectMaterialRequisitionCurrent(TenantContextHolder.getRequiredTenantId(), requisition.getId());
    }
    private void validate(ProjectMaterialRequisitionDO requisition, LocalDate date) {
        if (requisition == null || requisition.getId() == null || requisition.getId() <= 0 || requisition.getProjectId() != null
                || date == null || !ProjectApprovalStatusEnum.CONFIRMED.getStatus().equals(requisition.getApprovalStatus())) {
            throw failure("公司材料成本来源、归属、状态或实际出库日期无效");
        }
    }
    private Long verify(ProjectMaterialRequisitionDO requisition, LocalDate date, List<ProjectCompanyCostDO> records) {
        if (records.size() != 1) throw failure("原公司材料成本缺失或重复，请核对原单");
        ProjectCompanyCostDO row = records.get(0);
        if (!Objects.equals(row.getTenantId(), TenantContextHolder.getRequiredTenantId()) || Boolean.TRUE.equals(row.getDeleted())
                || !"MATERIAL_REQUISITION".equals(row.getSourceType()) || !Objects.equals(row.getSourceId(), requisition.getId())
                || !Objects.equals(row.getSourceDocumentId(), requisition.getId()) || !"material".equals(row.getCostType())
                || !date.equals(row.getOccurDate())) throw failure("原公司材料成本来源、归属、类型或日期不一致");
        return row.getId(); // 有效金额及原操作人保留，重放不重新记账或覆盖后续调价。
    }
    private ServiceException failure(String reason) { return new ServiceException(400, "领料审批失败：" + reason); }
}
