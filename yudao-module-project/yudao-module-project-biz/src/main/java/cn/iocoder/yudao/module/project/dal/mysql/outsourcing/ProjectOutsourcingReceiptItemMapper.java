package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Project outsourcing receipt item mapper.
 */
@Mapper
public interface ProjectOutsourcingReceiptItemMapper extends BaseMapperX<ProjectOutsourcingReceiptItemDO> {

    String RECEIPT_ITEM_COLUMNS = "id, receipt_id, order_item_id, item_type, material_id, "
            + "material_code_snapshot, material_name_snapshot, spec_model_snapshot, unit_snapshot, quantity, "
            + "source_warehouse_code, source_warehouse_name, target_warehouse_code, target_warehouse_name, "
            + "source_stock_ledger_id, target_stock_ledger_id, creator, create_time, updater, update_time, "
            + "deleted, tenant_id";

    default List<ProjectOutsourcingReceiptItemDO> selectListByReceiptId(Long receiptId) {
        List<ProjectOutsourcingReceiptItemDO> rows = new ArrayList<>(
                selectListByReceiptIdAndTenantId(receiptId, TenantContextHolder.getRequiredTenantId()));
        rows.sort(Comparator.comparing(ProjectOutsourcingReceiptItemDO::getId));
        return rows;
    }

    @Select("SELECT " + RECEIPT_ITEM_COLUMNS + " FROM project_outsourcing_receipt_item "
            + "WHERE receipt_id = #{receiptId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "ORDER BY id ASC")
    List<ProjectOutsourcingReceiptItemDO> selectListByReceiptIdAndTenantId(
            @Param("receiptId") Long receiptId, @Param("tenantId") Long tenantId);

    default List<ProjectOutsourcingReceiptItemDO> selectListByReceiptIdForUpdate(Long receiptId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectListByReceiptIdAndTenantIdForUpdate(receiptId, tenantId));
    }

    @Select("SELECT " + RECEIPT_ITEM_COLUMNS + " FROM project_outsourcing_receipt_item "
            + "WHERE receipt_id = #{receiptId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "ORDER BY id ASC FOR UPDATE")
    List<ProjectOutsourcingReceiptItemDO> selectListByReceiptIdAndTenantIdForUpdate(
            @Param("receiptId") Long receiptId, @Param("tenantId") Long tenantId);

    default List<ProjectOutsourcingReceiptItemDO> selectReconciliationTraceItems(
            Collection<Long> receiptIds, boolean lock) {
        if (receiptIds.isEmpty()) {
            return Collections.emptyList();
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        if (!lock) {
            return selectReconciliationTraceItemsByTenant(receiptIds, tenantId, false);
        }
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectReconciliationTraceItemsByTenant(receiptIds, tenantId, true));
    }

    @Select({"<script>",
            "SELECT id, receipt_id, order_item_id, item_type, quantity, unit_snapshot",
            "FROM project_outsourcing_receipt_item WHERE tenant_id = #{tenantId} AND deleted = 0 AND receipt_id IN",
            "<foreach collection='receiptIds' item='receiptId' open='(' separator=',' close=')'>",
            "#{receiptId}",
            "</foreach>",
            "ORDER BY receipt_id ASC, id ASC",
            "<if test='lock'>FOR UPDATE</if>",
            "</script>"})
    List<ProjectOutsourcingReceiptItemDO> selectReconciliationTraceItemsByTenant(
            @Param("receiptIds") Collection<Long> receiptIds, @Param("tenantId") Long tenantId,
            @Param("lock") boolean lock);

    default List<ProjectOutsourcingReceiptItemDO> selectListByOrderItemId(Long orderItemId) {
        List<ProjectOutsourcingReceiptItemDO> rows = new ArrayList<>(
                selectListByOrderItemIdAndTenantId(orderItemId, TenantContextHolder.getRequiredTenantId()));
        rows.sort(Comparator.comparing(ProjectOutsourcingReceiptItemDO::getId));
        return rows;
    }

    @Select("SELECT " + RECEIPT_ITEM_COLUMNS + " FROM project_outsourcing_receipt_item "
            + "WHERE order_item_id = #{orderItemId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "ORDER BY id ASC")
    List<ProjectOutsourcingReceiptItemDO> selectListByOrderItemIdAndTenantId(
            @Param("orderItemId") Long orderItemId, @Param("tenantId") Long tenantId);

    default Map<Long, BigDecimal> sumConfirmedNetQuantityByOrderItemIdsForUpdate(
            Collection<Long> orderItemIds) {
        if (orderItemIds == null || orderItemIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        List<ProjectOutsourcingReceiptItemDO> rows = InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectConfirmedItemsByOrderItemIdsForUpdate(orderItemIds, tenantId));
        Map<Long, BigDecimal> totals = new LinkedHashMap<>();
        for (ProjectOutsourcingReceiptItemDO row : rows) {
            totals.merge(row.getOrderItemId(), row.getQuantity(), BigDecimal::add);
        }
        return totals;
    }

    default List<ProjectOutsourcingReceiptItemDO> selectConfirmedItemsByOrderItemIds(
            Collection<Long> orderItemIds) {
        if (orderItemIds == null || orderItemIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectConfirmedItemsByOrderItemIdsAndTenantId(
                orderItemIds, TenantContextHolder.getRequiredTenantId());
    }

    @Select({"<script>",
            "SELECT i.id, i.order_item_id, i.item_type, i.quantity FROM project_outsourcing_receipt_item i ",
            "INNER JOIN project_outsourcing_receipt h ON h.id = i.receipt_id ",
            "AND h.tenant_id = i.tenant_id AND h.deleted = 0 ",
            "WHERE i.tenant_id = #{tenantId} AND i.deleted = 0 AND h.status = 'CONFIRMED' ",
            "AND i.order_item_id IN ",
            "<foreach collection='orderItemIds' item='orderItemId' open='(' separator=',' close=')'>",
            "#{orderItemId}",
            "</foreach>",
            "ORDER BY i.id ASC",
            "</script>"})
    List<ProjectOutsourcingReceiptItemDO> selectConfirmedItemsByOrderItemIdsAndTenantId(
            @Param("orderItemIds") Collection<Long> orderItemIds,
            @Param("tenantId") Long tenantId);

    @Select({"<script>",
            "SELECT i.id, i.order_item_id, i.quantity FROM project_outsourcing_receipt_item i ",
            "INNER JOIN project_outsourcing_receipt h ON h.id = i.receipt_id ",
            "AND h.tenant_id = i.tenant_id AND h.deleted = 0 ",
            "WHERE i.tenant_id = #{tenantId} AND i.deleted = 0 AND h.status = 'CONFIRMED' ",
            "AND i.order_item_id IN ",
            "<foreach collection='orderItemIds' item='orderItemId' open='(' separator=',' close=')'>",
            "#{orderItemId}",
            "</foreach>",
            "ORDER BY i.id ASC FOR UPDATE",
            "</script>"})
    List<ProjectOutsourcingReceiptItemDO> selectConfirmedItemsByOrderItemIdsForUpdate(
            @Param("orderItemIds") Collection<Long> orderItemIds,
            @Param("tenantId") Long tenantId);

    default int updateLedgerLinks(Long itemId, Long sourceStockLedgerId, Long targetStockLedgerId) {
        return updateLedgerLinksForTenant(itemId, sourceStockLedgerId, targetStockLedgerId,
                TenantContextHolder.getRequiredTenantId());
    }

    @Update("UPDATE project_outsourcing_receipt_item SET "
            + "source_warehouse_code = NULL, source_warehouse_name = NULL, "
            + "target_warehouse_code = CASE WHEN item_type = 'INPUT_CONSUMPTION' THEN NULL ELSE 'default' END, "
            + "target_warehouse_name = CASE WHEN item_type = 'INPUT_CONSUMPTION' THEN NULL ELSE '默认仓库' END, "
            + "source_stock_ledger_id = #{sourceStockLedgerId}, "
            + "target_stock_ledger_id = #{targetStockLedgerId} "
            + "WHERE id = #{itemId} AND tenant_id = #{tenantId} AND deleted = 0")
    int updateLedgerLinksForTenant(@Param("itemId") Long itemId,
                                   @Param("sourceStockLedgerId") Long sourceStockLedgerId,
                                   @Param("targetStockLedgerId") Long targetStockLedgerId,
                                   @Param("tenantId") Long tenantId);

    default int deleteByReceiptId(Long receiptId) {
        return delete(new LambdaQueryWrapperX<ProjectOutsourcingReceiptItemDO>()
                .eq(ProjectOutsourcingReceiptItemDO::getReceiptId, receiptId)
                .eq(ProjectOutsourcingReceiptItemDO::getTenantId,
                        TenantContextHolder.getRequiredTenantId()));
    }

}
