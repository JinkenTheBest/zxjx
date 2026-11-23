package cn.iocoder.yudao.module.project.service.labor;

import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkCostRevisionReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostRevisionDO;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostRevisionReqDTO;
import lombok.Value;

import java.math.BigDecimal;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 返工工费原额、税率及税后额用于更正和修订重放。 */
@Value
public class ProjectReworkLaborPrice {
    private static final BigDecimal MAX_GROSS_AMOUNT = new BigDecimal("9999999999999999.99");
    private static final BigDecimal MAX_EFFECTIVE_AMOUNT = new BigDecimal("9999999999999999.99999999");

    BigDecimal originalAmount;
    BigDecimal taxRate;
    BigDecimal netAmount;

    public BigDecimal effectiveAmount() {
        return ProjectTaxMoney.effective(originalAmount, netAmount);
    }

    public static void validateGrossAmount(BigDecimal amount, String node) {
        if (amount == null || amount.signum() < 0 || amount.scale() > 2 || amount.compareTo(MAX_GROSS_AMOUNT) > 0) {
            throw invalidParamException(node + "失败：含税金额必须非负且最多16位整数和2位小数");
        }
    }

    public static void validateEffectiveAmount(BigDecimal amount, String node) {
        if (amount == null || amount.signum() < 0 || amount.stripTrailingZeros().scale() > ProjectTaxMoney.DETAIL_SCALE
                || amount.compareTo(MAX_EFFECTIVE_AMOUNT) > 0) {
            throw invalidParamException(node + "失败：有效金额必须非负且最多16位整数和8位小数，累计不得超出保存范围");
        }
    }

    public static ProjectReworkLaborPrice create(BigDecimal gross, BigDecimal rate, String node) {
        return revise(gross, null, rate, node);
    }

    public static ProjectReworkLaborPrice revise(BigDecimal gross, BigDecimal storedRate, BigDecimal requestedRate,
                                                 String node) {
        BigDecimal rate = ProjectTaxMoney.resolveRate(storedRate, requestedRate, node);
        return new ProjectReworkLaborPrice(gross, rate, ProjectTaxMoney.net(gross, rate));
    }

    public static ProjectReworkLaborPrice afterRevision(ProjectCostRevisionDO revision) {
        if (revision.getAfterOriginalAmount() == null) {
            return new ProjectReworkLaborPrice(revision.getAfterAmount(), null, null);
        }
        return new ProjectReworkLaborPrice(revision.getAfterOriginalAmount(), revision.getAfterTaxRate(),
                revision.getAfterNetAmount());
    }

    public ProjectCostRevisionReqDTO revision(ProjectCostLedgerDO ledger, String key, ProjectReworkCostRevisionReqVO request,
                                              ProjectReworkLaborPrice after) {
        ProjectCostRevisionReqDTO revision = buildRequest(ledger, key, request, after.effectiveAmount());
        revision.setBeforeOriginalAmount(originalAmount);
        revision.setBeforeTaxRate(taxRate);
        revision.setBeforeNetAmount(netAmount);
        revision.setAfterOriginalAmount(after.originalAmount);
        revision.setAfterTaxRate(after.taxRate);
        revision.setAfterNetAmount(after.netAmount);
        return revision;
    }

    public static ProjectCostRevisionReqDTO retry(ProjectCostLedgerDO ledger, String key,
                                                   ProjectReworkCostRevisionReqVO request, ProjectCostRevisionDO saved,
                                                   String node) {
        if (saved.getBeforeOriginalAmount() == null && saved.getAfterOriginalAmount() == null) {
            if (ProjectTaxMoney.rate(request.getTaxRate(), node).signum() != 0) {
                throw invalidParamException(node + "失败：同一提交标识对应的税率不一致");
            }
            return buildRequest(ledger, key, request, request.getCostAmount());
        }
        ProjectReworkLaborPrice before = new ProjectReworkLaborPrice(saved.getBeforeOriginalAmount(),
                saved.getBeforeTaxRate(), saved.getBeforeNetAmount());
        ProjectReworkLaborPrice after = revise(request.getCostAmount(), before.taxRate, request.getTaxRate(), node);
        return before.revision(ledger, key, request, after);
    }

    public void fillSnapshot(Map<String, Object> snapshot) {
        snapshot.put("costAmount", effectiveAmount().toPlainString());
        snapshot.put("originalCostAmount", originalAmount.toPlainString());
        snapshot.put("taxRate", taxRate == null ? null : taxRate.toPlainString());
        snapshot.put("netCostAmount", netAmount == null ? null : netAmount.toPlainString());
    }

    private static ProjectCostRevisionReqDTO buildRequest(ProjectCostLedgerDO ledger, String key,
            ProjectReworkCostRevisionReqVO request, BigDecimal amount) {
        return ProjectCostRevisionReqDTO.builder().projectId(ledger.getProjectId()).ledgerId(ledger.getId()).revisionKey(key)
                .expectedAmount(request.getExpectedAmount()).amount(amount)
                .expectedOccurDate(request.getExpectedFeeDate()).occurDate(request.getFeeDate()).reason(request.getReason()).build();
    }
}
