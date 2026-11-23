package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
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
import java.util.List;

/**
 * Project outsourcing order item mapper.
 */
@Mapper
public interface ProjectOutsourcingOrderItemMapper extends BaseMapperX<ProjectOutsourcingOrderItemDO> {

    default List<ProjectOutsourcingOrderItemDO> selectListByOrderId(Long orderId) {
        return selectList(new LambdaQueryWrapperX<ProjectOutsourcingOrderItemDO>()
                .eq(ProjectOutsourcingOrderItemDO::getOrderId, orderId)
                .orderByAsc(ProjectOutsourcingOrderItemDO::getId));
    }

    default List<ProjectOutsourcingOrderItemDO> selectListByOrderIds(Collection<Long> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ProjectOutsourcingOrderItemDO>()
                .in(ProjectOutsourcingOrderItemDO::getOrderId, orderIds)
                .orderByAsc(ProjectOutsourcingOrderItemDO::getOrderId)
                .orderByAsc(ProjectOutsourcingOrderItemDO::getId));
    }

    default List<ProjectOutsourcingOrderItemDO> selectListByOrderIdForUpdate(Long orderId) {
        List<ProjectOutsourcingOrderItemDO> rows = new ArrayList<>(selectListByOrderIdAndTenantIdForUpdate(
                orderId, TenantContextHolder.getRequiredTenantId()));
        rows.sort(Comparator.comparing(ProjectOutsourcingOrderItemDO::getId));
        return rows;
    }

    default List<ProjectOutsourcingOrderItemDO> selectListByOrderIdAndTenantIdForUpdate(
            Long orderId, Long tenantId) {
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectListByOrderIdAndTenantIdForUpdateRaw(orderId, tenantId));
    }

    @Select("SELECT id, order_id, item_role, return_of_item_id, material_id, material_code_snapshot, " +
            "material_name_snapshot, spec_model_snapshot, unit_snapshot, planned_quantity, cancelled_quantity, " +
            "settlement_basis, settlement_quantity, tax_included_unit_price, tax_rate, net_unit_price, remark, tenant_id, " +
            "create_time, update_time, creator, updater, deleted " +
            "FROM project_outsourcing_order_item " +
            "WHERE order_id = #{orderId} AND tenant_id = #{tenantId} AND deleted = 0 " +
            "ORDER BY id ASC FOR UPDATE")
    List<ProjectOutsourcingOrderItemDO> selectListByOrderIdAndTenantIdForUpdateRaw(
            @Param("orderId") Long orderId, @Param("tenantId") Long tenantId);

    default int applyCancelledQuantity(Long orderItemId, BigDecimal before, BigDecimal delta) {
        return applyCancelledQuantityForTenant(orderItemId, before, delta,
                TenantContextHolder.getRequiredTenantId());
    }

    @Update("UPDATE project_outsourcing_order_item SET cancelled_quantity = #{before} + #{delta} "
            + "WHERE id = #{orderItemId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "AND cancelled_quantity = #{before}")
    int applyCancelledQuantityForTenant(@Param("orderItemId") Long orderItemId,
            @Param("before") BigDecimal before, @Param("delta") BigDecimal delta,
            @Param("tenantId") Long tenantId);

    default int restoreCancelledQuantity(Long orderItemId, BigDecimal currentExpected, BigDecimal before) {
        return restoreCancelledQuantityForTenant(orderItemId, currentExpected, before,
                TenantContextHolder.getRequiredTenantId());
    }

    @Update("UPDATE project_outsourcing_order_item SET cancelled_quantity = #{before} "
            + "WHERE id = #{orderItemId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "AND cancelled_quantity = #{currentExpected}")
    int restoreCancelledQuantityForTenant(@Param("orderItemId") Long orderItemId,
            @Param("currentExpected") BigDecimal currentExpected, @Param("before") BigDecimal before,
            @Param("tenantId") Long tenantId);

    default int deleteByOrderId(Long orderId) {
        return delete(ProjectOutsourcingOrderItemDO::getOrderId, orderId);
    }

}
