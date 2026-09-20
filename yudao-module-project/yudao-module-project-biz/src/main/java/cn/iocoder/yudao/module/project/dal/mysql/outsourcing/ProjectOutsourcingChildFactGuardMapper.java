package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * Current locking reads for confirmed outsourcing order child facts.
 */
@Mapper
public interface ProjectOutsourcingChildFactGuardMapper {

    default boolean hasConfirmedChildFactForUpdate(Long orderId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return !selectConfirmedIssueIdsForUpdate(orderId, tenantId).isEmpty()
                || !selectConfirmedReceiptIdsForUpdate(orderId, tenantId).isEmpty()
                || !selectConfirmedReconciliationIdsForUpdate(orderId, tenantId).isEmpty();
    }

    default boolean hasConfirmedReceiptOrReconciliationForUpdate(Long orderId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return !selectConfirmedReceiptIdsForUpdate(orderId, tenantId).isEmpty()
                || !selectConfirmedReconciliationIdsForUpdate(orderId, tenantId).isEmpty();
    }

    default boolean hasConfirmedReconciliationForUpdate(Long orderId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return !selectConfirmedReconciliationIdsForUpdate(orderId, tenantId).isEmpty();
    }

    @Select("SELECT id FROM project_outsourcing_issue "
            + "WHERE tenant_id = #{tenantId} AND deleted = 0 AND status = 'CONFIRMED' "
            + "AND order_id = #{orderId} FOR UPDATE")
    List<Long> selectConfirmedIssueIdsForUpdate(@Param("orderId") Long orderId,
                                                @Param("tenantId") Long tenantId);

    @Select("SELECT id FROM project_outsourcing_receipt "
            + "WHERE tenant_id = #{tenantId} AND deleted = 0 AND status = 'CONFIRMED' "
            + "AND order_id = #{orderId} FOR UPDATE")
    List<Long> selectConfirmedReceiptIdsForUpdate(@Param("orderId") Long orderId,
                                                  @Param("tenantId") Long tenantId);

    @Select("SELECT id FROM project_outsourcing_reconciliation "
            + "WHERE tenant_id = #{tenantId} AND deleted = 0 AND status = 'CONFIRMED' "
            + "AND order_id = #{orderId} FOR UPDATE")
    List<Long> selectConfirmedReconciliationIdsForUpdate(@Param("orderId") Long orderId,
                                                         @Param("tenantId") Long tenantId);

}
