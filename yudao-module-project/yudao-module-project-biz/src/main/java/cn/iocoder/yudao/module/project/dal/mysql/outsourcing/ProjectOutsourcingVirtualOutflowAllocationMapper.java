package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVirtualOutflowAllocationDO;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Project outsourcing virtual outflow allocation mapper.
 */
@Mapper
public interface ProjectOutsourcingVirtualOutflowAllocationMapper
        extends BaseMapperX<ProjectOutsourcingVirtualOutflowAllocationDO> {

    String ALLOCATION_COLUMNS = "id, outflow_type, outflow_id, outflow_item_id, source_issue_item_id, "
            + "source_stock_ledger_id, quantity, unit_cost, amount, creator, create_time, updater, update_time, "
            + "deleted, tenant_id";

    default List<ProjectOutsourcingVirtualOutflowAllocationDO> selectListByOutflow(
            String outflowType, Long outflowId) {
        List<ProjectOutsourcingVirtualOutflowAllocationDO> rows = new ArrayList<>(
                selectListByOutflowAndTenantId(outflowType, outflowId,
                        TenantContextHolder.getRequiredTenantId()));
        rows.sort(Comparator.comparing(ProjectOutsourcingVirtualOutflowAllocationDO::getId));
        return rows;
    }

    @Select("SELECT " + ALLOCATION_COLUMNS + " FROM project_outsourcing_virtual_outflow_allocation "
            + "WHERE outflow_type = #{outflowType} AND outflow_id = #{outflowId} "
            + "AND tenant_id = #{tenantId} AND deleted = 0 ORDER BY id ASC")
    List<ProjectOutsourcingVirtualOutflowAllocationDO> selectListByOutflowAndTenantId(
            @Param("outflowType") String outflowType, @Param("outflowId") Long outflowId,
            @Param("tenantId") Long tenantId);

    default List<ProjectOutsourcingVirtualOutflowAllocationDO> selectListByOutflowForUpdate(
            String outflowType, Long outflowId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectListByOutflowAndTenantIdForUpdate(outflowType, outflowId, tenantId));
    }

    @Select("SELECT " + ALLOCATION_COLUMNS + " FROM project_outsourcing_virtual_outflow_allocation "
            + "WHERE outflow_type = #{outflowType} AND outflow_id = #{outflowId} "
            + "AND tenant_id = #{tenantId} AND deleted = 0 ORDER BY id ASC FOR UPDATE")
    List<ProjectOutsourcingVirtualOutflowAllocationDO> selectListByOutflowAndTenantIdForUpdate(
            @Param("outflowType") String outflowType, @Param("outflowId") Long outflowId,
            @Param("tenantId") Long tenantId);

    default List<ProjectOutsourcingVirtualOutflowAllocationDO> selectListByReceiptIdForUpdate(Long receiptId) {
        return selectListByOutflowForUpdate("OUTSOURCING_RECEIPT", receiptId);
    }

    default List<ProjectOutsourcingVirtualOutflowAllocationDO> selectListByOutflowItemAndSource(
            String outflowType, Long outflowItemId, Long sourceIssueItemId) {
        List<ProjectOutsourcingVirtualOutflowAllocationDO> rows = new ArrayList<>(
                selectListByOutflowItemAndSourceAndTenantId(outflowType, outflowItemId,
                        sourceIssueItemId, TenantContextHolder.getRequiredTenantId()));
        rows.sort(Comparator.comparing(ProjectOutsourcingVirtualOutflowAllocationDO::getId));
        return rows;
    }

    @Select("SELECT " + ALLOCATION_COLUMNS + " FROM project_outsourcing_virtual_outflow_allocation "
            + "WHERE outflow_type = #{outflowType} AND outflow_item_id = #{outflowItemId} "
            + "AND source_issue_item_id = #{sourceIssueItemId} AND tenant_id = #{tenantId} "
            + "AND deleted = 0 ORDER BY id ASC")
    List<ProjectOutsourcingVirtualOutflowAllocationDO> selectListByOutflowItemAndSourceAndTenantId(
            @Param("outflowType") String outflowType, @Param("outflowItemId") Long outflowItemId,
            @Param("sourceIssueItemId") Long sourceIssueItemId, @Param("tenantId") Long tenantId);

    default Map<Long, BigDecimal> sumConfirmedReceiptAllocatedQuantityBySourceIssueItemIdsForUpdate(
            Collection<Long> sourceIssueItemIds) {
        Map<Long, BigDecimal> quantities = new LinkedHashMap<>();
        for (Map.Entry<Long, ConfirmedAllocationTotals> entry
                : sumConfirmedReceiptAllocatedTotalsBySourceIssueItemIdsForUpdate(sourceIssueItemIds).entrySet()) {
            quantities.put(entry.getKey(), entry.getValue().getQuantity());
        }
        return quantities;
    }

    default Map<Long, ConfirmedAllocationTotals> sumConfirmedReceiptAllocatedTotalsBySourceIssueItemIdsForUpdate(
            Collection<Long> sourceIssueItemIds) {
        if (sourceIssueItemIds == null || sourceIssueItemIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        List<ProjectOutsourcingVirtualOutflowAllocationDO> rows = InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectConfirmedReceiptAllocationsBySourceIssueItemIdsAndTenantIdForUpdate(
                        sourceIssueItemIds, tenantId));
        Map<Long, ConfirmedAllocationTotals> totals = new LinkedHashMap<>();
        for (ProjectOutsourcingVirtualOutflowAllocationDO row : rows) {
            ConfirmedAllocationTotals current = totals.get(row.getSourceIssueItemId());
            totals.put(row.getSourceIssueItemId(), current == null
                    ? new ConfirmedAllocationTotals(row.getQuantity(), row.getAmount())
                    : current.add(row.getQuantity(), row.getAmount()));
        }
        return totals;
    }

    @Select({"<script>",
            "SELECT a.id, a.source_issue_item_id, a.quantity, a.amount ",
            "FROM project_outsourcing_virtual_outflow_allocation a ",
            "INNER JOIN project_outsourcing_receipt r ON r.id = a.outflow_id ",
            "AND r.tenant_id = a.tenant_id AND r.deleted = 0 ",
            "WHERE a.outflow_type = 'OUTSOURCING_RECEIPT' ",
            "AND a.tenant_id = #{tenantId} AND a.deleted = 0 ",
            "AND r.tenant_id = #{tenantId} AND r.status = 'CONFIRMED' ",
            "AND a.source_issue_item_id IN ",
            "<foreach collection='sourceIssueItemIds' item='sourceIssueItemId' open='(' separator=',' close=')'>",
            "#{sourceIssueItemId}",
            "</foreach>",
            "ORDER BY a.id ASC FOR UPDATE",
            "</script>"})
    List<ProjectOutsourcingVirtualOutflowAllocationDO>
            selectConfirmedReceiptAllocationsBySourceIssueItemIdsAndTenantIdForUpdate(
                    @Param("sourceIssueItemIds") Collection<Long> sourceIssueItemIds,
                    @Param("tenantId") Long tenantId);

    final class ConfirmedAllocationTotals {

        private final BigDecimal quantity;
        private final BigDecimal amount;

        public ConfirmedAllocationTotals(BigDecimal quantity, BigDecimal amount) {
            this.quantity = quantity;
            this.amount = amount;
        }

        public BigDecimal getQuantity() {
            return quantity;
        }

        public BigDecimal getAmount() {
            return amount;
        }

        private ConfirmedAllocationTotals add(BigDecimal addedQuantity, BigDecimal addedAmount) {
            return new ConfirmedAllocationTotals(
                    quantity.add(addedQuantity), amount.add(addedAmount));
        }

    }

}
