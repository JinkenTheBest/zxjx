package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueLotFactDO;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Project outsourcing material issue item mapper.
 */
@Mapper
public interface ProjectOutsourcingIssueItemMapper extends BaseMapperX<ProjectOutsourcingIssueItemDO> {

    default List<ProjectOutsourcingIssueItemDO> selectListByIssueId(Long issueId) {
        return selectList(new LambdaQueryWrapperX<ProjectOutsourcingIssueItemDO>()
                .eq(ProjectOutsourcingIssueItemDO::getIssueId, issueId)
                .eq(ProjectOutsourcingIssueItemDO::getTenantId, TenantContextHolder.getRequiredTenantId())
                .orderByAsc(ProjectOutsourcingIssueItemDO::getId));
    }

    default List<ProjectOutsourcingIssueItemDO> selectListByIssueIdForUpdate(Long issueId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectListByIssueIdAndTenantIdForUpdate(issueId, tenantId));
    }

    @Select("SELECT id, issue_id, order_item_id, material_id, material_code_snapshot, "
            + "material_name_snapshot, spec_model_snapshot, unit_snapshot, quantity, inventory_unit_cost, "
            + "source_warehouse_code, source_warehouse_name, target_warehouse_code, target_warehouse_name, "
            + "source_stock_ledger_id, target_stock_ledger_id, tenant_id, create_time, update_time, creator, "
            + "updater, deleted FROM project_outsourcing_issue_item "
            + "WHERE issue_id = #{issueId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "ORDER BY id ASC FOR UPDATE")
    List<ProjectOutsourcingIssueItemDO> selectListByIssueIdAndTenantIdForUpdate(
            @Param("issueId") Long issueId, @Param("tenantId") Long tenantId);

    default int deleteByIssueId(Long issueId) {
        return delete(new LambdaQueryWrapperX<ProjectOutsourcingIssueItemDO>()
                .eq(ProjectOutsourcingIssueItemDO::getIssueId, issueId)
                .eq(ProjectOutsourcingIssueItemDO::getTenantId, TenantContextHolder.getRequiredTenantId()));
    }

    default int updateConfirmationFacts(Long itemId, BigDecimal inventoryUnitCost, String sourceWarehouseName,
            Long sourceStockLedgerId, Long targetStockLedgerId) {
        return updateConfirmationFactsForTenant(itemId, inventoryUnitCost, sourceWarehouseName,
                sourceStockLedgerId, targetStockLedgerId, TenantContextHolder.getRequiredTenantId());
    }

    @Update("UPDATE project_outsourcing_issue_item SET inventory_unit_cost = #{inventoryUnitCost}, "
            + "source_warehouse_code = 'default', source_warehouse_name = #{sourceWarehouseName}, source_stock_ledger_id = #{sourceStockLedgerId}, "
            + "target_warehouse_code = NULL, target_warehouse_name = NULL, target_stock_ledger_id = #{targetStockLedgerId} WHERE id = #{itemId} "
            + "AND tenant_id = #{tenantId} AND deleted = 0")
    int updateConfirmationFactsForTenant(@Param("itemId") Long itemId,
                                         @Param("inventoryUnitCost") BigDecimal inventoryUnitCost,
                                         @Param("sourceWarehouseName") String sourceWarehouseName,
                                         @Param("sourceStockLedgerId") Long sourceStockLedgerId,
                                         @Param("targetStockLedgerId") Long targetStockLedgerId,
                                         @Param("tenantId") Long tenantId);

    default Map<Long, BigDecimal> sumConfirmedNetQuantityByOrderItemIdsForUpdate(
            Collection<Long> orderItemIds) {
        if (orderItemIds == null || orderItemIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        List<ProjectOutsourcingIssueItemDO> rows = InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectConfirmedItemsByOrderItemIdsForUpdate(orderItemIds, tenantId));
        Map<Long, BigDecimal> quantities = new LinkedHashMap<>();
        for (ProjectOutsourcingIssueItemDO row : rows) {
            quantities.merge(row.getOrderItemId(), row.getQuantity(), BigDecimal::add);
        }
        return quantities;
    }

    default List<ProjectOutsourcingIssueItemDO> selectConfirmedItemsByOrderItemIds(
            Collection<Long> orderItemIds) {
        if (orderItemIds == null || orderItemIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectConfirmedItemsByOrderItemIdsAndTenantId(
                orderItemIds, TenantContextHolder.getRequiredTenantId());
    }

    default Map<Long, BigDecimal> sumConfirmedNetQuantityByOrderItemIds(
            Collection<Long> orderItemIds) {
        Map<Long, BigDecimal> quantities = new LinkedHashMap<>();
        for (ProjectOutsourcingIssueItemDO row : selectConfirmedItemsByOrderItemIds(orderItemIds)) {
            quantities.merge(row.getOrderItemId(), row.getQuantity(), BigDecimal::add);
        }
        return quantities;
    }

    @Select({"<script>",
            "SELECT i.id, i.order_item_id, i.quantity FROM project_outsourcing_issue_item i ",
            "INNER JOIN project_outsourcing_issue h ON h.id = i.issue_id ",
            "AND h.tenant_id = i.tenant_id AND h.deleted = 0 ",
            "WHERE i.tenant_id = #{tenantId} AND i.deleted = 0 AND h.status = 'CONFIRMED' ",
            "AND i.order_item_id IN ",
            "<foreach collection='orderItemIds' item='orderItemId' open='(' separator=',' close=')'>",
            "#{orderItemId}",
            "</foreach>",
            "ORDER BY i.id ASC",
            "</script>"})
    List<ProjectOutsourcingIssueItemDO> selectConfirmedItemsByOrderItemIdsAndTenantId(
            @Param("orderItemIds") Collection<Long> orderItemIds,
            @Param("tenantId") Long tenantId);

    @Select({"<script>",
            "SELECT i.id, i.order_item_id, i.quantity FROM project_outsourcing_issue_item i ",
            "INNER JOIN project_outsourcing_issue h ON h.id = i.issue_id ",
            "AND h.tenant_id = i.tenant_id AND h.deleted = 0 ",
            "WHERE i.tenant_id = #{tenantId} AND i.deleted = 0 AND h.status = 'CONFIRMED' ",
            "AND i.order_item_id IN ",
            "<foreach collection='orderItemIds' item='orderItemId' open='(' separator=',' close=')'>",
            "#{orderItemId}",
            "</foreach>",
            "ORDER BY i.id ASC FOR UPDATE",
            "</script>"})
    List<ProjectOutsourcingIssueItemDO> selectConfirmedItemsByOrderItemIdsForUpdate(
            @Param("orderItemIds") Collection<Long> orderItemIds,
            @Param("tenantId") Long tenantId);

    default List<ProjectOutsourcingIssueLotFactDO> selectConfirmedIssueLotFactsByOrderItemIdsForUpdate(
            Collection<Long> orderItemIds) {
        if (orderItemIds == null || orderItemIds.isEmpty()) {
            return Collections.emptyList();
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectConfirmedIssueLotFactsByOrderItemIdsAndTenantIdForUpdate(orderItemIds, tenantId));
    }

    @Select({"<script>",
            "SELECT i.id AS issue_item_id, i.order_item_id, i.material_id, ",
            "i.quantity AS issued_quantity, i.inventory_unit_cost, COALESCE(i.target_stock_ledger_id, i.source_stock_ledger_id) AS target_stock_ledger_id, h.confirmed_at ",
            "FROM project_outsourcing_issue_item i ",
            "INNER JOIN project_outsourcing_issue h ON h.id = i.issue_id ",
            "AND h.tenant_id = i.tenant_id AND h.deleted = 0 ",
            "WHERE i.tenant_id = #{tenantId} AND i.deleted = 0 AND h.status = 'CONFIRMED' ",
            "AND i.order_item_id IN ",
            "<foreach collection='orderItemIds' item='orderItemId' open='(' separator=',' close=')'>",
            "#{orderItemId}",
            "</foreach>",
            "ORDER BY h.confirmed_at ASC, COALESCE(i.target_stock_ledger_id, i.source_stock_ledger_id) ASC, i.id ASC FOR UPDATE",
            "</script>"})
    List<ProjectOutsourcingIssueLotFactDO> selectConfirmedIssueLotFactsByOrderItemIdsAndTenantIdForUpdate(
            @Param("orderItemIds") Collection<Long> orderItemIds,
            @Param("tenantId") Long tenantId);

}
