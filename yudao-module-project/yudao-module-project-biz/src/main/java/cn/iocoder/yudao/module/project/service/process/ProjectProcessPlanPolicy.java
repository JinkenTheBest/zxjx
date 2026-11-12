package cn.iocoder.yudao.module.project.service.process;

import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.extern.slf4j.Slf4j;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 模板与生成快照共用的确定性计划校验，不产生实际人工成本。 */
@Slf4j
public final class ProjectProcessPlanPolicy {
    private ProjectProcessPlanPolicy() { }

    public static void validate(BigDecimal amount, BigDecimal qty, LocalDate start, LocalDate finish, String node) {
        if (amount == null || amount.signum() < 0 || !fits(amount, 16, 2)) {
            fail(node, "初始工费必填且须为非负金额，最多16位整数和2位小数");
        }
        if (qty == null || qty.signum() <= 0 || !fits(qty, 14, 4)) {
            fail(node, "目标产出数量须大于0，最多14位整数和4位小数");
        }
        if (start == null || finish == null) fail(node, "计划开始及结束日期不能为空");
        if (start.isAfter(finish)) fail(node, "计划结束日期不能早于开始日期");
    }

    private static boolean fits(BigDecimal value, int integers, int decimals) {
        BigDecimal normalized = value.stripTrailingZeros();
        return normalized.scale() <= decimals && normalized.precision() - normalized.scale() <= integers;
    }

    public static void validateGeneration(cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO project,
            java.util.List<cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO> items) {
        for (cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO item : items) {
            validate(item.getInitialLaborAmount(), item.getTargetQty(), item.getPlanStartDate(), item.getPlanFinishDate(),
                    "生成工序“" + item.getProcessName() + "”");
        }
        cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO last = items.stream()
                .max(java.util.Comparator.comparing(cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO::getSortNo)
                        .thenComparing(cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO::getId))
                .orElseThrow(() -> invalidParamException("生成工序失败：模板没有工序"));
        if (project.getProductQty() == null || last.getTargetQty().compareTo(project.getProductQty()) != 0) {
            fail("生成工序", "末道工序目标数量必须等于项目数量");
        }
    }

    private static void fail(String node, String reason) {
        log.warn("{}失败：{}", node, reason);
        throw invalidParamException(node + "失败：" + reason);
    }
}
