package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionOutboundRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionOutboundRespVO.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionOutboundQueryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

/** 领料统计按实际耗用分布归集整单已入账金额。 */
@Service @Slf4j
public class ProjectDashboardMaterialCostService {
    @Resource private ProjectMaterialRequisitionOutboundQueryService outboundQuery;

    public void fillAmounts(List<Long> ids,List<ProjectMaterialRequisitionItemDO> items) {
        if (ids.isEmpty()) return;
        List<ProjectMaterialRequisitionOutboundRespVO> results=outboundQuery.getOutbounds(ids);
        Map<Long,ProjectMaterialRequisitionOutboundRespVO> byId=new HashMap<>();
        for(ProjectMaterialRequisitionOutboundRespVO result:results) {
            require(byId.put(Long.valueOf(result.getRequisitionId()),result)==null,"出库结果重复");
        }
        require(byId.keySet().equals(new HashSet<>(ids)),"出库结果不完整");
        require(items.stream().allMatch(item->byId.containsKey(item.getRequisitionId())),"领料明细不属于当前统计单据");
        for(Long id:ids) {
            ProjectMaterialRequisitionOutboundRespVO result=byId.get(id);
            List<ProjectMaterialRequisitionItemDO> rows = items.stream()
                    .filter(item -> id.equals(item.getRequisitionId()))
                    .sorted(Comparator.comparing(ProjectMaterialRequisitionItemDO::getId))
                    .collect(Collectors.toList());
            require(!rows.isEmpty(),"领料明细缺失");
            if("LEGACY_NO_FIFO".equals(result.getSummary().getResultStatus())) {
                // 历史无批次单只能使用其已保存金额，缺失不能当成零。
                require(rows.stream().allMatch(item->item.getAmount()!=null && item.getAmount().signum()>=0),"历史领料缺少金额记录，请核对原单");
                continue;
            }
            require("POSTED".equals(result.getSummary().getResultStatus()),"领料尚未完成实际出库");
            Map<Long,Item> facts=new HashMap<>();
            for(Warehouse warehouse:result.getWarehouses()) for(Item item:warehouse.getItems()) {
                require(facts.put(Long.valueOf(item.getRequisitionItemId()),item)==null,"出库明细重复");
            }
            require(facts.size()==rows.size() && facts.keySet().equals(rows.stream().map(ProjectMaterialRequisitionItemDO::getId).collect(Collectors.toSet())),"领料明细与出库结果不一致");
            List<BigDecimal> lineAmounts = new ArrayList<>(rows.size());
            for(ProjectMaterialRequisitionItemDO row:rows) {
                Item item=facts.get(row.getId());
                require(Objects.equals(String.valueOf(row.getMaterialId()),item.getMaterialId()) && row.getQty()!=null && row.getQty().compareTo(new BigDecimal(item.getQty()))==0,"领料物料或数量与出库结果不一致");
                require(!item.getAllocations().isEmpty(),"实际耗用批次缺失");
                lineAmounts.add(item.getAllocations().stream()
                        .map(allocation -> new BigDecimal(allocation.getEffectiveAmount()))
                        .reduce(BigDecimal.ZERO, BigDecimal::add));
            }
            require(result.getSummary().getEffectiveAmount() != null, "实际入账金额缺失");
            distributeBookedAmount(rows, lineAmounts, new BigDecimal(result.getSummary().getEffectiveAmount()));
        }
    }

    private void distributeBookedAmount(List<ProjectMaterialRequisitionItemDO> rows, List<BigDecimal> lineAmounts,
                                        BigDecimal bookedAmount) {
        BigDecimal sourceTotal = lineAmounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        require(sourceTotal.signum() > 0 || bookedAmount.signum() == 0, "实际入账金额与批次耗用金额不一致");
        BigDecimal cumulative = BigDecimal.ZERO;
        BigDecimal assigned = BigDecimal.ZERO;
        for (int index = 0; index < rows.size(); index++) {
            cumulative = cumulative.add(lineAmounts.get(index));
            // 对累计归集额舍入，逐行相减确保整单尾差不会在跨物料汇总时丢失。
            BigDecimal cumulativeBooked = sourceTotal.signum() == 0 ? BigDecimal.ZERO
                    : bookedAmount.multiply(cumulative).divide(sourceTotal, ProjectTaxMoney.DETAIL_SCALE, RoundingMode.HALF_UP);
            rows.get(index).setAmount(cumulativeBooked.subtract(assigned));
            assigned = cumulativeBooked;
        }
    }
    private static void require(boolean valid,String reason) {
        if(!valid){log.warn("领料分析金额查询失败：{}",reason);throw new ServiceException(400,"领料分析金额查询失败："+reason);}
    }
}
