package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.TreeSet;
import lombok.extern.slf4j.Slf4j;
import cn.iocoder.yudao.framework.common.exception.ServiceException;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_REFRESH_FAILED;

@Service
@Validated
@Slf4j
public class ProjectStatsServiceImpl implements ProjectStatsService {


    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectCostLedgerMapper projectCostLedgerMapper;
    @Resource
    private ProjectReceiptRecordMapper projectReceiptRecordMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recalculateProjectCost(Long projectId) {
        recalculateProjectCosts(Collections.singletonList(projectId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recalculateProjectCosts(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.stream().anyMatch(id -> id == null || id <= 0)) {
            log.warn("项目成本刷新失败：受影响项目编号必须完整有效");
            throw exception(COST_REFRESH_FAILED, "受影响项目编号必须完整有效");
        }
        TreeSet<Long> sortedIds = new TreeSet<>(projectIds);
        Long currentId = null;
        int attempted = 0;
        try {
            // 来源修改方也须先锁项目，再锁来源，避免跨项目批次产生相反锁序。
            for (Long id : sortedIds) {
                currentId = id;
                attempted++;
                refreshCost(id);
            }
            log.info("项目成本刷新完成：处理数量={}，成功数量={}，失败数量=0，项目编号={}",
                    attempted, sortedIds.size(), sortedIds);
        } catch (RuntimeException failure) {
            String reason = failure instanceof ServiceException
                    && PROJECT_NOT_EXISTS.getCode().equals(((ServiceException) failure).getCode())
                    ? "项目不存在或不可访问，项目编号=" + currentId
                    : "汇总写入失败，项目编号=" + currentId;
            log.error("项目成本刷新失败：原因={}，已处理数量={}，事务回滚后成功数量=0，失败数量={}",
                    reason, attempted, sortedIds.size(), failure);
            throw exception(COST_REFRESH_FAILED, reason);
        }
    }

    private void refreshCost(Long projectId) {
        ProjectBaseDO project = validateProjectExists(projectId);
        BigDecimal cost = defaultDecimal(projectCostLedgerMapper.sumAmountByProjectId(projectId));
        BigDecimal profit = calculateProfitAmount(project.getReceivedAmount(), cost);
        int updatedRows = projectBaseMapper.updateById(ProjectBaseDO.builder()
                .id(projectId)
                .totalCostAmount(cost)
                .profitAmount(profit)
                .profitRate(calculateProfitRate(project.getReceivedAmount(), profit))
                .build());
        if (updatedRows != 1) throw new IllegalStateException("项目成本及利润汇总更新失败");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recalculateProjectReceipt(Long projectId) {
        ProjectBaseDO project = validateProjectExists(projectId);
        BigDecimal receivedAmount = defaultDecimal(projectReceiptRecordMapper.sumApprovedAmountByProjectId(projectId));
        BigDecimal profitAmount = calculateProfitAmount(receivedAmount, project.getTotalCostAmount());
        int updatedRows = projectBaseMapper.updateById(ProjectBaseDO.builder()
                .id(projectId)
                .receivedAmount(receivedAmount)
                .profitAmount(profitAmount)
                .profitRate(calculateProfitRate(receivedAmount, profitAmount))
                .build());
        if (updatedRows != 1) {
            throw new IllegalStateException("项目回款及利润汇总更新失败");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recalculateProjectProfit(Long projectId) {
        ProjectBaseDO project = validateProjectExists(projectId);
        BigDecimal totalCostAmount = defaultDecimal(project.getTotalCostAmount());
        updateProfit(projectId, defaultDecimal(project.getReceivedAmount()), totalCostAmount);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recalculateAll(Long projectId) {
        validateProjectExists(projectId);
        BigDecimal totalCostAmount = defaultDecimal(projectCostLedgerMapper.sumAmountByProjectId(projectId));
        BigDecimal receivedAmount = defaultDecimal(projectReceiptRecordMapper.sumApprovedAmountByProjectId(projectId));
        BigDecimal profitAmount = calculateProfitAmount(receivedAmount, totalCostAmount);
        BigDecimal profitRate = calculateProfitRate(receivedAmount, profitAmount);
        projectBaseMapper.updateById(ProjectBaseDO.builder()
                .id(projectId)
                .totalCostAmount(totalCostAmount)
                .receivedAmount(receivedAmount)
                .profitAmount(profitAmount)
                .profitRate(profitRate)
                .build());
    }

    private ProjectBaseDO validateProjectExists(Long projectId) {
        ProjectBaseDO project = projectBaseMapper.selectByIdForUpdate(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    private void updateProfit(Long projectId, BigDecimal receivedAmount, BigDecimal totalCostAmount) {
        BigDecimal profitAmount = calculateProfitAmount(receivedAmount, totalCostAmount);
        projectBaseMapper.updateById(ProjectBaseDO.builder()
                .id(projectId)
                .profitAmount(profitAmount)
                .profitRate(calculateProfitRate(receivedAmount, profitAmount))
                .build());
    }

    private BigDecimal calculateProfitAmount(BigDecimal receivedAmount, BigDecimal totalCostAmount) {
        return ProjectProfitCalculator.amount(receivedAmount, totalCostAmount);
    }

    private BigDecimal calculateProfitRate(BigDecimal receivedAmount, BigDecimal profitAmount) {
        return ProjectProfitCalculator.rate(receivedAmount, profitAmount);
    }

    private BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

}
