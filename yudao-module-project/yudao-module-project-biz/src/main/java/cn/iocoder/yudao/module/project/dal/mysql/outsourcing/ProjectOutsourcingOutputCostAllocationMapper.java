package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOutputCostAllocationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptServiceFactDO;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Project outsourcing output cost allocation mapper.
 */
@Mapper
public interface ProjectOutsourcingOutputCostAllocationMapper
        extends BaseMapperX<ProjectOutsourcingOutputCostAllocationDO> {

    String ALLOCATION_COLUMNS = "id, output_receipt_item_id, consumption_allocation_id, "
            + "allocated_input_quantity, allocated_input_cost, output_quantity, service_gross_amount, "
            + "service_net_amount, service_tax_amount, output_unit_cost, rounding_remainder, creator, "
            + "create_time, updater, update_time, deleted, tenant_id";

    default List<ProjectOutsourcingOutputCostAllocationDO> selectListByOutputReceiptItemId(
            Long outputReceiptItemId) {
        List<ProjectOutsourcingOutputCostAllocationDO> rows = new ArrayList<>(
                selectListByOutputReceiptItemIdAndTenantId(outputReceiptItemId,
                        TenantContextHolder.getRequiredTenantId()));
        rows.sort(Comparator.comparing(ProjectOutsourcingOutputCostAllocationDO::getConsumptionAllocationId)
                .thenComparing(ProjectOutsourcingOutputCostAllocationDO::getId));
        return rows;
    }

    @Select("SELECT " + ALLOCATION_COLUMNS + " FROM project_outsourcing_output_cost_allocation "
            + "WHERE output_receipt_item_id = #{outputReceiptItemId} AND tenant_id = #{tenantId} "
            + "AND deleted = 0 ORDER BY output_receipt_item_id ASC, consumption_allocation_id ASC, id ASC")
    List<ProjectOutsourcingOutputCostAllocationDO> selectListByOutputReceiptItemIdAndTenantId(
            @Param("outputReceiptItemId") Long outputReceiptItemId, @Param("tenantId") Long tenantId);

    default List<ProjectOutsourcingOutputCostAllocationDO> selectListByConsumptionAllocationId(
            Long consumptionAllocationId) {
        List<ProjectOutsourcingOutputCostAllocationDO> rows = new ArrayList<>(
                selectListByConsumptionAllocationIdAndTenantId(
                        consumptionAllocationId, TenantContextHolder.getRequiredTenantId()));
        rows.sort(Comparator.comparing(ProjectOutsourcingOutputCostAllocationDO::getOutputReceiptItemId)
                .thenComparing(ProjectOutsourcingOutputCostAllocationDO::getId));
        return rows;
    }

    @Select("SELECT " + ALLOCATION_COLUMNS + " FROM project_outsourcing_output_cost_allocation "
            + "WHERE consumption_allocation_id = #{consumptionAllocationId} "
            + "AND tenant_id = #{tenantId} AND deleted = 0 "
            + "ORDER BY output_receipt_item_id ASC, id ASC")
    List<ProjectOutsourcingOutputCostAllocationDO> selectListByConsumptionAllocationIdAndTenantId(
            @Param("consumptionAllocationId") Long consumptionAllocationId,
            @Param("tenantId") Long tenantId);

    default List<ProjectOutsourcingOutputCostAllocationDO> selectListByReceiptId(Long receiptId) {
        return selectListByReceiptIdAndTenantId(
                receiptId, TenantContextHolder.getRequiredTenantId());
    }

    @Select("SELECT a.id, a.output_receipt_item_id, a.consumption_allocation_id, "
            + "a.allocated_input_quantity, a.allocated_input_cost, a.output_quantity, "
            + "a.service_gross_amount, a.service_net_amount, a.service_tax_amount, a.output_unit_cost, "
            + "a.rounding_remainder, a.creator, a.create_time, a.updater, a.update_time, a.deleted, "
            + "a.tenant_id FROM project_outsourcing_output_cost_allocation a "
            + "INNER JOIN project_outsourcing_receipt_item i ON i.id = a.output_receipt_item_id "
            + "INNER JOIN project_outsourcing_receipt h ON h.id = i.receipt_id "
            + "WHERE h.id = #{receiptId} AND a.tenant_id = #{tenantId} "
            + "AND i.tenant_id = #{tenantId} AND h.tenant_id = #{tenantId} "
            + "AND a.deleted = 0 AND i.deleted = 0 AND h.deleted = 0 "
            + "AND h.status IN ('CONFIRMED', 'REVERSED') "
            + "ORDER BY a.output_receipt_item_id ASC, a.consumption_allocation_id ASC, a.id ASC")
    List<ProjectOutsourcingOutputCostAllocationDO> selectListByReceiptIdAndTenantId(
            @Param("receiptId") Long receiptId, @Param("tenantId") Long tenantId);

    default List<ProjectOutsourcingOutputCostAllocationDO> selectListByReceiptIdForUpdate(Long receiptId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectListByReceiptIdAndTenantIdForUpdate(receiptId, tenantId));
    }

    @Select("SELECT a.id, a.output_receipt_item_id, a.consumption_allocation_id, "
            + "a.allocated_input_quantity, a.allocated_input_cost, a.output_quantity, "
            + "a.service_gross_amount, a.service_net_amount, a.service_tax_amount, a.output_unit_cost, "
            + "a.rounding_remainder, a.creator, a.create_time, a.updater, a.update_time, a.deleted, "
            + "a.tenant_id FROM project_outsourcing_output_cost_allocation a "
            + "INNER JOIN project_outsourcing_receipt_item i ON i.id = a.output_receipt_item_id "
            + "WHERE i.receipt_id = #{receiptId} AND a.tenant_id = #{tenantId} "
            + "AND i.tenant_id = #{tenantId} AND a.deleted = 0 AND i.deleted = 0 "
            + "ORDER BY a.output_receipt_item_id ASC, a.consumption_allocation_id ASC, a.id ASC FOR UPDATE")
    List<ProjectOutsourcingOutputCostAllocationDO> selectListByReceiptIdAndTenantIdForUpdate(
            @Param("receiptId") Long receiptId, @Param("tenantId") Long tenantId);

    default List<ProjectOutsourcingReceiptServiceFactDO> selectConfirmedReceiptServiceFactsByOrderItemIdsForUpdate(
            Collection<Long> orderItemIds) {
        if (orderItemIds == null || orderItemIds.isEmpty()) {
            return Collections.emptyList();
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectConfirmedReceiptServiceFactsByOrderItemIdsAndTenantIdForUpdate(
                        orderItemIds, tenantId));
    }

    @Select({"<script>",
            "SELECT f.order_item_id, SUM(f.receipt_quantity) AS receipt_quantity, ",
            "SUM(f.gross_amount) AS gross_amount, SUM(f.net_amount) AS net_amount, ",
            "SUM(f.tax_amount) AS tax_amount FROM ( ",
            "SELECT i.id AS output_receipt_item_id, i.order_item_id, ",
            "MAX(a.output_quantity) AS receipt_quantity, ",
            "SUM(a.service_gross_amount) AS gross_amount, ",
            "SUM(a.service_net_amount) AS net_amount, ",
            "SUM(a.service_tax_amount) AS tax_amount ",
            "FROM project_outsourcing_output_cost_allocation a ",
            "INNER JOIN project_outsourcing_receipt_item i ",
            "ON i.id = a.output_receipt_item_id AND i.tenant_id = a.tenant_id ",
            "INNER JOIN project_outsourcing_receipt r ",
            "ON r.id = i.receipt_id AND r.tenant_id = i.tenant_id ",
            "WHERE a.tenant_id = #{tenantId} AND a.deleted = 0 ",
            "AND i.deleted = 0 AND r.deleted = 0 AND r.status = 'CONFIRMED' ",
            "AND i.order_item_id IN ",
            "<foreach collection='orderItemIds' item='orderItemId' open='(' separator=',' close=')'>",
            "#{orderItemId}",
            "</foreach>",
            "GROUP BY i.id, i.order_item_id ) f ",
            "GROUP BY f.order_item_id ORDER BY f.order_item_id ASC FOR UPDATE",
            "</script>"})
    List<ProjectOutsourcingReceiptServiceFactDO>
            selectConfirmedReceiptServiceFactsByOrderItemIdsAndTenantIdForUpdate(
                    @Param("orderItemIds") Collection<Long> orderItemIds,
                    @Param("tenantId") Long tenantId);

}
