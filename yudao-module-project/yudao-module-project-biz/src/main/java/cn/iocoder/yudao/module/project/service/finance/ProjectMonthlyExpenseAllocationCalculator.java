package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 月度制造费用、五险一金共用的确定性分摊计算器。 */
@Component
public class ProjectMonthlyExpenseAllocationCalculator {

    private static final int MONEY_SCALE = ProjectTaxMoney.DETAIL_SCALE;
    private static final MathContext DETAIL_CONTEXT = MathContext.DECIMAL128;

    public AllocationResult calculate(BigDecimal totalAmount, List<ProjectBasis> projectBases) {
        BigDecimal total = normalizeTotal(totalAmount);
        List<ProjectBasis> eligible = validateAndFilter(projectBases);
        if (eligible.isEmpty()) {
            return AllocationResult.toCompany(total);
        }

        BigDecimal totalBasis = eligible.stream().map(ProjectBasis::getBasis)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<AllocationDraft> drafts = new ArrayList<>(eligible.size());
        BigDecimal roundedTotal = BigDecimal.ZERO.setScale(MONEY_SCALE);
        for (ProjectBasis project : eligible) {
            BigDecimal ratio = project.getBasis().divide(totalBasis, DETAIL_CONTEXT);
            BigDecimal rawAmount = total.multiply(project.getBasis()).divide(totalBasis, DETAIL_CONTEXT);
            BigDecimal roundedAmount = total.multiply(project.getBasis())
                    .divide(totalBasis, MONEY_SCALE, RoundingMode.HALF_UP);
            drafts.add(new AllocationDraft(project, ratio, rawAmount, roundedAmount));
            roundedTotal = roundedTotal.add(roundedAmount);
        }

        BigDecimal tail = total.subtract(roundedTotal).setScale(MONEY_SCALE);
        ProjectBasis tailProject = null;
        if (tail.signum() != 0) {
            List<AllocationDraft> tailOrder = new ArrayList<>(drafts);
            tailOrder.sort(Comparator.comparing((AllocationDraft draft) -> draft.project.getBasis())
                    .reversed().thenComparing(draft -> draft.project.getProjectCode()));
            tailProject = tailOrder.get(0).project;
            BigDecimal remaining = tail;
            for (AllocationDraft draft : tailOrder) {
                // 负尾差最多扣到零；不足部分才继续由下一优先项目承担。
                draft.tailAdjustment = remaining.signum() < 0
                        ? remaining.max(draft.roundedAmount.negate()) : remaining;
                remaining = remaining.subtract(draft.tailAdjustment);
                if (remaining.signum() == 0) break;
            }
            if (remaining.signum() != 0) {
                throw new IllegalStateException("月度费用分摊失败：尾差未完整分配");
            }
        }

        List<ProjectAllocation> allocations = new ArrayList<>(drafts.size());
        BigDecimal projectAmount = BigDecimal.ZERO.setScale(MONEY_SCALE);
        for (AllocationDraft draft : drafts) {
            BigDecimal adjustment = draft.tailAdjustment;
            BigDecimal amount = draft.roundedAmount.add(adjustment).setScale(MONEY_SCALE);
            allocations.add(new ProjectAllocation(draft.project.getProjectId(), draft.project.getProjectCode(),
                    draft.project.getBasis(), draft.ratio, draft.rawAmount, draft.roundedAmount,
                    adjustment, amount));
            projectAmount = projectAmount.add(amount);
        }
        if (projectAmount.compareTo(total) != 0) {
            throw new IllegalStateException("月度费用分摊失败：项目分摊合计与费用总额不一致");
        }
        return AllocationResult.toProjects(totalBasis, allocations, projectAmount,
                tailProject == null ? null : tailProject.getProjectCode());
    }

    private BigDecimal normalizeTotal(BigDecimal totalAmount) {
        if (totalAmount == null || totalAmount.signum() < 0) {
            throw new IllegalArgumentException("月度费用分摊失败：费用总额必须为非负金额");
        }
        try {
            return totalAmount.setScale(MONEY_SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("月度费用分摊失败：费用总额最多保留8位小数", ex);
        }
    }

    private List<ProjectBasis> validateAndFilter(List<ProjectBasis> projectBases) {
        if (projectBases == null) {
            throw new IllegalArgumentException("月度费用分摊失败：项目基数列表不能为空");
        }
        List<ProjectBasis> eligible = new ArrayList<>();
        Set<Long> projectIds = new HashSet<>();
        Set<String> projectCodes = new HashSet<>();
        for (ProjectBasis project : projectBases) {
            if (project == null || project.getProjectId() == null || project.getProjectId() <= 0
                    || project.getProjectCode() == null || project.getProjectCode().trim().isEmpty()
                    || project.getBasis() == null || project.getBasis().signum() < 0) {
                throw new IllegalArgumentException("月度费用分摊失败：项目编号和非负人工基数必须完整有效");
            }
            if (!projectIds.add(project.getProjectId()) || !projectCodes.add(project.getProjectCode())) {
                throw new IllegalArgumentException("月度费用分摊失败：项目基数不能重复");
            }
            if (project.getBasis().signum() > 0) {
                eligible.add(project);
            }
        }
        return eligible;
    }

    public static final class ProjectBasis {

        private final Long projectId;
        private final String projectCode;
        private final BigDecimal basis;

        public ProjectBasis(Long projectId, String projectCode, BigDecimal basis) {
            this.projectId = projectId;
            this.projectCode = projectCode;
            this.basis = basis;
        }

        public Long getProjectId() {
            return projectId;
        }

        public String getProjectCode() {
            return projectCode;
        }

        public BigDecimal getBasis() {
            return basis;
        }
    }

    public static final class ProjectAllocation {

        private final Long projectId;
        private final String projectCode;
        private final BigDecimal basis;
        private final BigDecimal ratio;
        private final BigDecimal unroundedAmount;
        private final BigDecimal roundedAmount;
        private final BigDecimal tailAdjustment;
        private final BigDecimal amount;

        private ProjectAllocation(Long projectId, String projectCode, BigDecimal basis, BigDecimal ratio,
                BigDecimal unroundedAmount, BigDecimal roundedAmount, BigDecimal tailAdjustment,
                BigDecimal amount) {
            this.projectId = projectId;
            this.projectCode = projectCode;
            this.basis = basis;
            this.ratio = ratio;
            this.unroundedAmount = unroundedAmount;
            this.roundedAmount = roundedAmount;
            this.tailAdjustment = tailAdjustment;
            this.amount = amount;
        }

        public Long getProjectId() {
            return projectId;
        }

        public String getProjectCode() {
            return projectCode;
        }

        public BigDecimal getBasis() {
            return basis;
        }

        public BigDecimal getRatio() {
            return ratio;
        }

        public BigDecimal getUnroundedAmount() {
            return unroundedAmount;
        }

        public BigDecimal getRoundedAmount() {
            return roundedAmount;
        }

        public BigDecimal getTailAdjustment() {
            return tailAdjustment;
        }

        public BigDecimal getAmount() {
            return amount;
        }
    }

    public static final class AllocationResult {

        private final BigDecimal totalBasis;
        private final List<ProjectAllocation> allocations;
        private final BigDecimal projectAmount;
        private final BigDecimal companyAmount;
        private final String tailProjectCode;

        private AllocationResult(BigDecimal totalBasis, List<ProjectAllocation> allocations,
                BigDecimal projectAmount, BigDecimal companyAmount, String tailProjectCode) {
            this.totalBasis = totalBasis;
            this.allocations = Collections.unmodifiableList(new ArrayList<>(allocations));
            this.projectAmount = projectAmount;
            this.companyAmount = companyAmount;
            this.tailProjectCode = tailProjectCode;
        }

        private static AllocationResult toCompany(BigDecimal total) {
            return new AllocationResult(BigDecimal.ZERO, Collections.emptyList(),
                    BigDecimal.ZERO.setScale(MONEY_SCALE), total, null);
        }

        private static AllocationResult toProjects(BigDecimal totalBasis,
                List<ProjectAllocation> allocations, BigDecimal projectAmount, String tailProjectCode) {
            return new AllocationResult(totalBasis, allocations, projectAmount,
                    BigDecimal.ZERO.setScale(MONEY_SCALE), tailProjectCode);
        }

        public BigDecimal getTotalBasis() {
            return totalBasis;
        }

        public List<ProjectAllocation> getAllocations() {
            return allocations;
        }

        public BigDecimal getProjectAmount() {
            return projectAmount;
        }

        public BigDecimal getCompanyAmount() {
            return companyAmount;
        }

        public String getTailProjectCode() {
            return tailProjectCode;
        }

        public boolean isCompanyAllocation() {
            return allocations.isEmpty();
        }
    }

    private static final class AllocationDraft {

        private final ProjectBasis project;
        private final BigDecimal ratio;
        private final BigDecimal rawAmount;
        private final BigDecimal roundedAmount;
        private BigDecimal tailAdjustment = BigDecimal.ZERO.setScale(MONEY_SCALE);

        private AllocationDraft(ProjectBasis project, BigDecimal ratio, BigDecimal rawAmount,
                BigDecimal roundedAmount) {
            this.project = project;
            this.ratio = ratio;
            this.rawAmount = rawAmount;
            this.roundedAmount = roundedAmount;
        }
    }

}
