package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCustomerTrendRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

final class ProjectDashboardCustomerTrendAssembler {

    private static final String UNKNOWN_CUSTOMER = "unknown";

    ProjectDashboardCustomerTrendRespVO buildCustomerTrend(List<ProjectBaseDO> projects,
                                                            List<ProjectReceiptRecordDO> receipts) {
        Map<Long, ProjectBaseDO> projectMap = buildProjectMap(projects);
        Map<TrendKey, ReceiptAggregate> aggregateMap = new HashMap<>();
        ProjectDashboardCommon.emptyIfNull(receipts).forEach(receipt -> aggregateReceipt(
                receipt, projectMap, aggregateMap));

        List<ProjectDashboardCustomerTrendRespVO.CustomerTrendItemRespVO> trendList =
                buildTrendList(aggregateMap);
        BigDecimal approvedReceiptAmount = aggregateMap.values().stream()
                .map(ReceiptAggregate::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long approvedReceiptCount = aggregateMap.values().stream()
                .mapToLong(aggregate -> aggregate.getCount())
                .sum();
        return new ProjectDashboardCustomerTrendRespVO()
                .setApprovedReceiptCount(approvedReceiptCount)
                .setApprovedReceiptAmount(approvedReceiptAmount)
                .setTrendList(trendList);
    }

    private Map<Long, ProjectBaseDO> buildProjectMap(List<ProjectBaseDO> projects) {
        Map<Long, ProjectBaseDO> projectMap = new HashMap<>();
        ProjectDashboardCommon.emptyIfNull(projects).forEach(project -> {
            if (project != null && project.getId() != null) {
                projectMap.put(project.getId(), project);
            }
        });
        return projectMap;
    }

    private void aggregateReceipt(ProjectReceiptRecordDO receipt,
                                  Map<Long, ProjectBaseDO> projectMap,
                                  Map<TrendKey, ReceiptAggregate> aggregateMap) {
        if (receipt == null
                || !ProjectApprovalStatusEnum.APPROVED.getStatus().equals(receipt.getApprovalStatus())
                || receipt.getReceiptDate() == null) {
            return;
        }
        ProjectBaseDO project = projectMap.get(receipt.getProjectId());
        if (project == null) {
            return;
        }
        String customerName = project.getCustomerId() == null ? UNKNOWN_CUSTOMER : project.getCustomerName();
        TrendKey key = new TrendKey(receipt.getReceiptDate(), project.getCustomerId(), customerName);
        aggregateMap.computeIfAbsent(key, ignored -> new ReceiptAggregate())
                .add(ProjectDashboardCommon.defaultDecimal(receipt.getReceiptAmount()));
    }

    private List<ProjectDashboardCustomerTrendRespVO.CustomerTrendItemRespVO> buildTrendList(
            Map<TrendKey, ReceiptAggregate> aggregateMap) {
        List<Map.Entry<TrendKey, ReceiptAggregate>> entries = new ArrayList<>(aggregateMap.entrySet());
        entries.sort((left, right) -> {
            int dateCompare = left.getKey().getReceiptDate().compareTo(right.getKey().getReceiptDate());
            if (dateCompare != 0) {
                return dateCompare;
            }
            return compareCustomerName(left.getKey().getCustomerName(), right.getKey().getCustomerName());
        });

        List<ProjectDashboardCustomerTrendRespVO.CustomerTrendItemRespVO> trendList = new ArrayList<>();
        entries.forEach(entry -> trendList.add(
                new ProjectDashboardCustomerTrendRespVO.CustomerTrendItemRespVO()
                        .setReceiptDate(entry.getKey().getReceiptDate())
                        .setCustomerId(entry.getKey().customerId)
                        .setCustomerName(entry.getKey().getCustomerName())
                        .setReceiptAmount(entry.getValue().getAmount())
                        .setReceiptCount(entry.getValue().getCount())));
        return trendList;
    }

    private int compareCustomerName(String left, String right) {
        if (UNKNOWN_CUSTOMER.equals(left)) {
            return UNKNOWN_CUSTOMER.equals(right) ? 0 : 1;
        }
        if (UNKNOWN_CUSTOMER.equals(right)) {
            return -1;
        }
        return left.compareTo(right);
    }

    private static final class TrendKey {

        private final LocalDate receiptDate;
        private final String customerName;
        private final Long customerId;

        private TrendKey(LocalDate receiptDate, Long customerId, String customerName) {
            this.receiptDate = receiptDate;
            this.customerId = customerId;
            this.customerName = customerName;
        }

        LocalDate getReceiptDate() {
            return receiptDate;
        }

        String getCustomerName() {
            return customerName;
        }

        @Override
        public boolean equals(Object object) {
            if (this == object) {
                return true;
            }
            if (!(object instanceof TrendKey)) {
                return false;
            }
            TrendKey that = (TrendKey) object;
            return receiptDate.equals(that.receiptDate) && Objects.equals(customerId, that.customerId);
        }

        @Override
        public int hashCode() {
            int result = receiptDate.hashCode();
            result = 31 * result + Objects.hashCode(customerId);
            return result;
        }

    }

    private static final class ReceiptAggregate {

        private BigDecimal amount = BigDecimal.ZERO;
        private long count;

        void add(BigDecimal receiptAmount) {
            amount = amount.add(receiptAmount);
            count++;
        }

        BigDecimal getAmount() {
            return amount;
        }

        Long getCount() {
            return count;
        }

    }

}
