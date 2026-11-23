package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationPageDTO;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface ProjectOutsourcingReconciliationMapper extends BaseMapperX<ProjectOutsourcingReconciliationDO> {

    String COLUMNS = "id, reconciliation_no, order_id, project_id, status, active_slot, "
            + "service_gross_amount, service_net_amount, service_tax_amount, company_loss_cost, "
            + "vendor_loss_deduction, adjustment_amount, payable_amount, final_payable_amount, final_tax_rate, final_net_payable_amount, "
            + "receipt_snapshot_json, request_id, confirmed_by, "
            + "confirmed_at, reverse_request_id, reversed_by, reversed_at, reverse_reason, remark, "
            + "creator, create_time, updater, update_time, deleted, tenant_id";

    default ProjectOutsourcingReconciliationDO selectVisibleById(Long id) {
        return selectByIdAndTenantId(id, TenantContextHolder.getRequiredTenantId());
    }

    @Select("SELECT " + COLUMNS + " FROM project_outsourcing_reconciliation "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted = 0")
    ProjectOutsourcingReconciliationDO selectByIdAndTenantId(@Param("id") Long id,
                                                              @Param("tenantId") Long tenantId);

    default ProjectOutsourcingReconciliationDO selectVisibleByIdIncludingDeleted(Long id) {
        return selectByIdAndTenantIdIncludingDeleted(id, TenantContextHolder.getRequiredTenantId());
    }

    @Select("SELECT " + COLUMNS + " FROM project_outsourcing_reconciliation "
            + "WHERE id = #{id} AND tenant_id = #{tenantId}")
    ProjectOutsourcingReconciliationDO selectByIdAndTenantIdIncludingDeleted(@Param("id") Long id,
                                                                             @Param("tenantId") Long tenantId);

    default ProjectOutsourcingReconciliationDO selectByIdForUpdate(Long id) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectByIdAndTenantIdForUpdate(id, tenantId));
    }

    @Select("SELECT " + COLUMNS + " FROM project_outsourcing_reconciliation "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted = 0 FOR UPDATE")
    ProjectOutsourcingReconciliationDO selectByIdAndTenantIdForUpdate(@Param("id") Long id,
                                                                       @Param("tenantId") Long tenantId);

    default ProjectOutsourcingReconciliationDO selectByReconciliationNo(String reconciliationNo) {
        return selectByReconciliationNoAndTenantId(reconciliationNo,
                TenantContextHolder.getRequiredTenantId());
    }

    @Select("SELECT " + COLUMNS + " FROM project_outsourcing_reconciliation "
            + "WHERE reconciliation_no = #{reconciliationNo} AND tenant_id = #{tenantId} AND deleted = 0")
    ProjectOutsourcingReconciliationDO selectByReconciliationNoAndTenantId(
            @Param("reconciliationNo") String reconciliationNo, @Param("tenantId") Long tenantId);

    default PageResult<ProjectOutsourcingReconciliationDO> selectPage(
            ProjectOutsourcingReconciliationPageDTO request) {
        return selectPage(request, new LambdaQueryWrapperX<ProjectOutsourcingReconciliationDO>()
                .eq(ProjectOutsourcingReconciliationDO::getTenantId,
                        TenantContextHolder.getRequiredTenantId())
                .likeIfPresent(ProjectOutsourcingReconciliationDO::getReconciliationNo,
                        request.getReconciliationNo())
                .eqIfPresent(ProjectOutsourcingReconciliationDO::getOrderId, request.getOrderId())
                .eqIfPresent(ProjectOutsourcingReconciliationDO::getProjectId, request.getProjectId())
                .eqIfPresent(ProjectOutsourcingReconciliationDO::getStatus, request.getStatus())
                .orderByDesc(ProjectOutsourcingReconciliationDO::getId));
    }

    default boolean isLatestConfirmedReconciliationForUpdate(Long orderId, Long reconciliationId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        List<Long> ids = InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectConfirmedIdsByOrderAndTenantIdForUpdate(orderId, tenantId));
        return !ids.isEmpty() && reconciliationId.equals(ids.get(0));
    }

    @Select("SELECT id FROM project_outsourcing_reconciliation WHERE order_id = #{orderId} "
            + "AND tenant_id = #{tenantId} AND deleted = 0 AND status = 'CONFIRMED' "
            + "ORDER BY confirmed_at DESC, id DESC FOR UPDATE")
    List<Long> selectConfirmedIdsByOrderAndTenantIdForUpdate(@Param("orderId") Long orderId,
                                                              @Param("tenantId") Long tenantId);

    default int markConfirmed(Long id, java.math.BigDecimal serviceGrossAmount,
                              java.math.BigDecimal serviceNetAmount, java.math.BigDecimal serviceTaxAmount,
                              java.math.BigDecimal companyLossCost, java.math.BigDecimal vendorLossDeduction,
                              java.math.BigDecimal payableAmount, String requestId, Long operatorUserId,
                              LocalDateTime confirmedAt) {
        return markConfirmedForTenant(id, serviceGrossAmount, serviceNetAmount, serviceTaxAmount,
                companyLossCost, vendorLossDeduction, payableAmount, requestId, operatorUserId,
                confirmedAt, null, TenantContextHolder.getRequiredTenantId());
    }

    default int markConfirmedWithReceiptSnapshot(Long id, java.math.BigDecimal serviceGrossAmount,
            java.math.BigDecimal serviceNetAmount, java.math.BigDecimal serviceTaxAmount,
            java.math.BigDecimal companyLossCost, java.math.BigDecimal vendorLossDeduction,
            java.math.BigDecimal payableAmount, String requestId, Long operatorUserId,
            LocalDateTime confirmedAt, String receiptSnapshotJson) {
        return markConfirmedForTenant(id, serviceGrossAmount, serviceNetAmount, serviceTaxAmount,
                companyLossCost, vendorLossDeduction, payableAmount, requestId, operatorUserId,
                confirmedAt, receiptSnapshotJson, TenantContextHolder.getRequiredTenantId());
    }

    @Update("UPDATE project_outsourcing_reconciliation SET status = 'CONFIRMED', "
            + "service_gross_amount = #{serviceGrossAmount}, service_net_amount = #{serviceNetAmount}, "
            + "service_tax_amount = #{serviceTaxAmount}, company_loss_cost = #{companyLossCost}, "
            + "vendor_loss_deduction = #{vendorLossDeduction}, payable_amount = #{payableAmount}, "
            + "receipt_snapshot_json = #{receiptSnapshotJson,jdbcType=VARCHAR}, "
            + "request_id = #{requestId}, confirmed_by = #{operatorUserId}, confirmed_at = #{confirmedAt}, "
            + "updater = #{operatorUserId} WHERE id = #{id} AND tenant_id = #{tenantId} "
            + "AND deleted = 0 AND status = 'DRAFT' AND active_slot = 1")
    int markConfirmedForTenant(@Param("id") Long id,
            @Param("serviceGrossAmount") java.math.BigDecimal serviceGrossAmount,
            @Param("serviceNetAmount") java.math.BigDecimal serviceNetAmount,
            @Param("serviceTaxAmount") java.math.BigDecimal serviceTaxAmount,
            @Param("companyLossCost") java.math.BigDecimal companyLossCost,
            @Param("vendorLossDeduction") java.math.BigDecimal vendorLossDeduction,
            @Param("payableAmount") java.math.BigDecimal payableAmount,
            @Param("requestId") String requestId, @Param("operatorUserId") Long operatorUserId,
            @Param("confirmedAt") LocalDateTime confirmedAt,
            @Param("receiptSnapshotJson") String receiptSnapshotJson, @Param("tenantId") Long tenantId);

    default int markReversed(Long id, String requestId, Long operatorUserId,
                             LocalDateTime reversedAt, String reason) {
        return markReversedForTenant(id, requestId, operatorUserId, reversedAt, reason,
                TenantContextHolder.getRequiredTenantId());
    }

    @Update("UPDATE project_outsourcing_reconciliation SET status = 'REVERSED', active_slot = NULL, "
            + "reverse_request_id = #{requestId}, reversed_by = #{operatorUserId}, reversed_at = #{reversedAt}, "
            + "reverse_reason = #{reason}, updater = #{operatorUserId} WHERE id = #{id} "
            + "AND tenant_id = #{tenantId} AND deleted = 0 AND status = 'CONFIRMED' AND active_slot = 1")
    int markReversedForTenant(@Param("id") Long id, @Param("requestId") String requestId,
            @Param("operatorUserId") Long operatorUserId, @Param("reversedAt") LocalDateTime reversedAt,
            @Param("reason") String reason, @Param("tenantId") Long tenantId);

    default int softDeleteDraftAndReleaseSlot(Long id, Long operatorUserId) {
        return softDeleteDraftAndReleaseSlotForTenant(id, operatorUserId,
                TenantContextHolder.getRequiredTenantId());
    }

    @Update("UPDATE project_outsourcing_reconciliation SET deleted = 1, active_slot = NULL, "
            + "updater = #{operatorUserId} WHERE id = #{id} AND tenant_id = #{tenantId} "
            + "AND deleted = 0 AND status = 'DRAFT' AND active_slot = 1")
    int softDeleteDraftAndReleaseSlotForTenant(@Param("id") Long id,
            @Param("operatorUserId") Long operatorUserId, @Param("tenantId") Long tenantId);

}
