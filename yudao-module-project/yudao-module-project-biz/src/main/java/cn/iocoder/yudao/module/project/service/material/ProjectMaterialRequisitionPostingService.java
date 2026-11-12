package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.companycost.ProjectMaterialRequisitionCompanyCostService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerService;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

/** 源单锁由批准入口持有；只编排既有FIFO、成本及汇总，不复制库存计算。 */
@Service
@Slf4j
public class ProjectMaterialRequisitionPostingService {
    @Resource private ProjectMaterialRequisitionMapper requisitionMapper;
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectStockFifoService fifoService;
    @Resource private ProjectCostLedgerService costLedgerService;
    @Resource private ProjectMaterialRequisitionCompanyCostService companyCostService;
    @Resource private ProjectStatsService statsService;

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void post(ProjectMaterialRequisitionDO requisition, List<ProjectMaterialRequisitionItemDO> items, Long operator) {
        try {
            boolean confirmed = ProjectApprovalStatusEnum.CONFIRMED.getStatus().equals(requisition.getApprovalStatus());
            if (!confirmed && !ProjectApprovalStatusEnum.PROCESSING.getStatus().equals(requisition.getApprovalStatus())
                    && !ProjectApprovalStatusEnum.APPROVED.getStatus().equals(requisition.getApprovalStatus())) throw failure("当前单据状态不能批准");
            if (!confirmed && (operator == null || operator <= 0)) throw failure("实际操作人缺失或无效");
            boolean project = requisition.getProjectId() != null;
            // 项目→仓库→物料→余额→批次，与项目汇总及FIFO原锁序一致。
            if (project && (requisition.getProjectId() <= 0 || projectMapper.selectByIdForUpdate(requisition.getProjectId()) == null)) {
                throw failure("原项目不存在或不可访问");
            }
            ProjectStockFifoReqDTO request = ProjectStockFifoReqDTO.builder().bizType(ProjectBizTypeConstants.MATERIAL_REQUISITION)
                    .bizId(requisition.getId()).bizNo(requisition.getRequisitionNo()).projectId(project ? requisition.getProjectId() : 0L)
                    .operatorUserId(operator).lines(items.stream().map(item -> ProjectStockFifoReqDTO.Line.builder()
                            .bizItemId(item.getId()).warehouseId(item.getWarehouseId()).materialId(item.getMaterialId()).qty(item.getQty()).build()).collect(Collectors.toList())).build();
            if (confirmed) {
                if (fifoService.requireConsumed(request) == null) return; // 旧确认单不补造批次、耗用或成本。
                LocalDate date = fifoService.getConsumedDate(request.getBizType(), request.getBizId());
                if (project) costLedgerService.requireMaterialRequisitionCost(requisition, date);
                else companyCostService.requireExisting(requisition, date);
                return;
            }
            ProjectStockFifoResultDTO result = fifoService.consumeForNewlyApproved(request);
            LocalDate date = fifoService.getConsumedDate(result);
            if (requisitionMapper.updateById(ProjectMaterialRequisitionDO.builder().id(requisition.getId())
                    .approvalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus()).build()) != 1) throw failure("批准状态写入未完成");
            requisition.setApprovalStatus(ProjectApprovalStatusEnum.CONFIRMED.getStatus());
            if (project) {
                costLedgerService.createForNewlyApprovedMaterialRequisition(requisition, result.getBookingAmount(), date, operator);
                statsService.recalculateProjectCost(requisition.getProjectId());
            } else companyCostService.postForNewlyApproved(requisition, result.getBookingAmount(), date, operator);
            log.info("领料审批过账完成：单据={}，归属={}，实际日期={}，最终金额={}，操作人={}",
                    requisition.getId(), project ? "项目" : "公司", date, result.getBookingAmount(), operator);
        } catch (ServiceException error) {
            log.warn("领料审批过账失败：单据={}，原因={}", requisition.getId(), error.getMessage());
            if (error.getMessage().startsWith("领料审批失败：") || error.getMessage().startsWith("批次FIFO出库失败：")) throw error;
            throw failure("库存、成本或项目汇总未完成，请核对原单");
        } catch (RuntimeException error) {
            log.error("领料审批过账失败：库存、成本、状态或汇总写入异常，单据={}", requisition.getId(), error);
            throw failure("库存、成本、状态或汇总写入未完成，已取消本次操作");
        }
    }
    private ServiceException failure(String reason) { return new ServiceException(400, "领料审批失败：" + reason); }
}
