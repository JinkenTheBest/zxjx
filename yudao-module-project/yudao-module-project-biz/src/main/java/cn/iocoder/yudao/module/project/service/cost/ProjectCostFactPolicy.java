package cn.iocoder.yudao.module.project.service.cost;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import lombok.extern.slf4j.Slf4j;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.COST_FACT_INVALID;

/** 项目实际费用来源契约；业务日期、分摊与库存规则由来源领域负责。 */
@Slf4j
final class ProjectCostFactPolicy {
    private static final Map<String, String> SOURCE_COST_TYPES;
    static {
        Map<String, String> types = new LinkedHashMap<>();
        types.put("process_initial_labor", "labor");
        types.put("process_dispatch_labor", "labor");
        types.put("repair_labor", "labor");
        types.put("rework_labor", "labor");
        types.put("monthly_manufacturing_allocation", "manufacturing");
        types.put("monthly_social_insurance_allocation", "social_insurance");
        types.put("freight_allocation", "freight");
        SOURCE_COST_TYPES = Collections.unmodifiableMap(types);
    }

    private ProjectCostFactPolicy() { }

    static boolean supports(String source) {
        return SOURCE_COST_TYPES.containsKey(source);
    }

    static boolean supportsRevision(String source) {
        return "rework_labor".equals(source) || "rework_record".equals(source)
                || "material_requisition".equals(source)
                || "monthly_manufacturing_allocation".equals(source)
                || "monthly_social_insurance_allocation".equals(source);
    }

    static void validate(ProjectCostLedgerPostReqDTO request) {
        if (request.getProjectId() == null || request.getProjectId() <= 0
                || request.getSourceId() == null || request.getSourceId() <= 0
                || request.getOccurDate() == null) {
            throw invalid("必须提供真实项目、来源事实及发生日期，公司费用不能进入项目流水");
        }
        if (!Objects.equals(SOURCE_COST_TYPES.get(request.getSourceType()), request.getCostType())) {
            throw invalid("来源与成本分类不一致");
        }
        if (!Objects.equals(request.getSourceType() + ":" + request.getSourceId(), request.getIdempotencyKey())) {
            throw invalid("幂等键必须由来源类型和持久化来源事实编号组成");
        }
        if (request.getWorkHours() != null || request.getReverseSourceId() != null) {
            throw invalid("实际费用不能携带报工工时或外协反向来源");
        }
        if (request.getSourceDocumentId() != null && request.getSourceDocumentId() <= 0
                || request.getPersonId() != null && request.getPersonId() <= 0) {
            throw invalid("来源单据或归属人员编号无效");
        }
        if (!fitsLedgerAmount(request.getAmount()) || request.getAmount().signum() < 0) {
            throw invalid("有效金额必须非负且能精确保存到现有成本流水，禁止自动舍入");
        }
        if (request.getRemark() != null && request.getRemark().length() > 500) {
            throw invalid("备注不能超过500字");
        }
    }

    static boolean fitsLedgerAmount(BigDecimal amount) {
        if (amount == null) return false;
        BigDecimal normalized = amount.stripTrailingZeros();
        return normalized.scale() <= ProjectTaxMoney.DETAIL_SCALE
                && normalized.precision() - normalized.scale() <= 16;
    }

    private static ServiceException invalid(String reason) {
        log.warn("成本入账校验失败：{}", reason);
        return exception(COST_FACT_INVALID, reason);
    }
}
