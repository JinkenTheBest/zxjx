package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WORK_REPORT_QUANTITY_INVALID;

/** 数量报工事实汇总。写入调用方必须先持有项目、工序锁。 */
@Service
@Slf4j
public class ProjectWorkReportQuantityService {
    @Resource
    private ProjectWorkReportMapper reportMapper;

    public BigDecimal calculateAfterWrite(ProjectProcessTaskDO task, Long excludedReportId, BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0 || quantity.stripTrailingZeros().scale() > 4
                || quantity.compareTo(new BigDecimal("99999999999999.9999")) > 0) {
            throw invalid("本次数量必须大于0，最多14位整数和4位小数");
        }
        List<ProjectWorkReportDO> reports = reportMapper.selectEffectiveForQuantity(
                Collections.singletonList(task.getId()), true);
        // 原记录即使被替换也必须先核实历史数量，不能用新输入掩盖缺失事实。
        Summary before = summarize(task, reports);
        BigDecimal total = before.getReportedQty();
        if (excludedReportId != null) {
            ProjectWorkReportDO existing = reports.stream().filter(row -> Objects.equals(row.getId(), excludedReportId))
                    .findFirst().orElseThrow(() -> invalid("原报工记录已变化，请刷新后重试"));
            total = total.subtract(existing.getCompletedQty());
        }
        total = total.add(quantity);
        if (total.compareTo(task.getTargetQty()) > 0) throw invalid("本次数量超过工序剩余可报数量");
        // 未报满永不因四舍五入成为100%，完成动作仍由工序流程负责。
        return total.multiply(new BigDecimal("100")).divide(task.getTargetQty(), 4, RoundingMode.DOWN);
    }

    public Map<Long, Summary> summarizeAuthorizedTasks(List<ProjectProcessTaskDO> tasks) {
        if (tasks.isEmpty()) return Collections.emptyMap();
        List<Long> ids = tasks.stream().map(ProjectProcessTaskDO::getId).collect(Collectors.toList());
        Map<Long, List<ProjectWorkReportDO>> reports = reportMapper.selectEffectiveForQuantity(ids, false).stream()
                .collect(Collectors.groupingBy(ProjectWorkReportDO::getProcessTaskId));
        Map<Long, Summary> result = new HashMap<>();
        for (ProjectProcessTaskDO task : tasks) {
            try {
                result.put(task.getId(), summarize(task, reports.getOrDefault(task.getId(), Collections.emptyList())));
            } catch (ServiceException ex) {
                result.put(task.getId(), new Summary(null, null, ex.getMessage()));
            }
        }
        return result;
    }

    private Summary summarize(ProjectProcessTaskDO task, List<ProjectWorkReportDO> reports) {
        if (task.getTargetQty() == null || task.getTargetQty().signum() <= 0) {
            throw invalid("工序目标数量缺失或无效，请先核实历史数据");
        }
        BigDecimal total = BigDecimal.ZERO;
        for (ProjectWorkReportDO report : reports) {
            if (report.getCompletedQty() == null || report.getCompletedQty().signum() < 0) {
                throw invalid("有效历史报工数量缺失或无效，请先核实历史数据");
            }
            total = total.add(report.getCompletedQty());
        }
        if (total.compareTo(task.getTargetQty()) > 0) throw invalid("累计有效报工数量已超过目标，请先核实历史数据");
        return new Summary(total, task.getTargetQty().subtract(total), null);
    }

    private ServiceException invalid(String reason) {
        log.warn("数量报工校验失败：{}", reason);
        return exception(WORK_REPORT_QUANTITY_INVALID, reason);
    }

    @Getter
    @AllArgsConstructor
    public static class Summary {
        private final BigDecimal reportedQty;
        private final BigDecimal remainingQty;
        private final String error;
    }
}
