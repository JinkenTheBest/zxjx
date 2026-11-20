package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingDocumentStatusEnum;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptPageDTO;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Project outsourcing receipt mapper.
 */
@Mapper
public interface ProjectOutsourcingReceiptMapper extends BaseMapperX<ProjectOutsourcingReceiptDO> {

    String RECEIPT_COLUMNS = "id, receipt_no, order_id, project_id, status, request_id, confirmed_by, "
            + "confirmed_at, reverse_request_id, reversed_by, reversed_at, reverse_reason, remark, "
            + "creator, create_time, updater, update_time, deleted, tenant_id";

    default PageResult<ProjectOutsourcingReceiptDO> selectPage(ProjectOutsourcingReceiptPageDTO request) {
        return selectPage(request, new LambdaQueryWrapperX<ProjectOutsourcingReceiptDO>()
                .eq(ProjectOutsourcingReceiptDO::getTenantId, TenantContextHolder.getRequiredTenantId())
                .likeIfPresent(ProjectOutsourcingReceiptDO::getReceiptNo, request.getReceiptNo())
                .eqIfPresent(ProjectOutsourcingReceiptDO::getOrderId, request.getOrderId())
                .eqIfPresent(ProjectOutsourcingReceiptDO::getProjectId, request.getProjectId())
                .eqIfPresent(ProjectOutsourcingReceiptDO::getStatus, request.getStatus())
                .orderByDesc(ProjectOutsourcingReceiptDO::getId));
    }

    default ProjectOutsourcingReceiptDO selectVisibleById(Long id) {
        return selectByIdAndTenantId(id, TenantContextHolder.getRequiredTenantId());
    }

    @Select("SELECT " + RECEIPT_COLUMNS + " FROM project_outsourcing_receipt "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted = 0")
    ProjectOutsourcingReceiptDO selectByIdAndTenantId(@Param("id") Long id,
                                                       @Param("tenantId") Long tenantId);

    default ProjectOutsourcingReceiptDO selectVisibleByIdIncludingDeleted(Long id) {
        return selectByIdAndTenantIdIncludingDeleted(id, TenantContextHolder.getRequiredTenantId());
    }

    @Select("SELECT " + RECEIPT_COLUMNS + " FROM project_outsourcing_receipt "
            + "WHERE id = #{id} AND tenant_id = #{tenantId}")
    ProjectOutsourcingReceiptDO selectByIdAndTenantIdIncludingDeleted(@Param("id") Long id,
                                                                      @Param("tenantId") Long tenantId);

    default ProjectOutsourcingReceiptDO selectByIdForUpdate(Long id) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectByIdAndTenantIdForUpdate(id, tenantId));
    }

    @Select("SELECT " + RECEIPT_COLUMNS + " FROM project_outsourcing_receipt "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "ORDER BY id ASC FOR UPDATE")
    ProjectOutsourcingReceiptDO selectByIdAndTenantIdForUpdate(@Param("id") Long id,
                                                                @Param("tenantId") Long tenantId);

    default ProjectOutsourcingReceiptDO selectByReceiptNo(String receiptNo) {
        return selectByReceiptNoAndTenantId(receiptNo, TenantContextHolder.getRequiredTenantId());
    }

    @Select("SELECT " + RECEIPT_COLUMNS + " FROM project_outsourcing_receipt "
            + "WHERE receipt_no = #{receiptNo} AND tenant_id = #{tenantId} AND deleted = 0")
    ProjectOutsourcingReceiptDO selectByReceiptNoAndTenantId(@Param("receiptNo") String receiptNo,
                                                              @Param("tenantId") Long tenantId);

    default List<ProjectOutsourcingReceiptDO> selectListByOrderId(Long orderId) {
        List<ProjectOutsourcingReceiptDO> rows = new ArrayList<>(
                selectListByOrderIdAndTenantId(orderId, TenantContextHolder.getRequiredTenantId()));
        rows.sort(Comparator.comparing(ProjectOutsourcingReceiptDO::getId));
        return rows;
    }

    @Select("SELECT " + RECEIPT_COLUMNS + " FROM project_outsourcing_receipt "
            + "WHERE order_id = #{orderId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "ORDER BY id ASC")
    List<ProjectOutsourcingReceiptDO> selectListByOrderIdAndTenantId(@Param("orderId") Long orderId,
                                                                     @Param("tenantId") Long tenantId);

    default List<ProjectOutsourcingReceiptDO> selectListByOrderIdForUpdate(Long orderId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectListByOrderIdAndTenantIdForUpdate(orderId, tenantId));
    }

    default List<ProjectOutsourcingReceiptDO> selectVisibleConfirmedForReconciliation(Long projectId, Long orderId) {
        return selectList(new LambdaQueryWrapperX<ProjectOutsourcingReceiptDO>()
                .eq(ProjectOutsourcingReceiptDO::getOrderId, orderId)
                .eq(ProjectOutsourcingReceiptDO::getProjectId, projectId)
                .eq(ProjectOutsourcingReceiptDO::getTenantId, TenantContextHolder.getRequiredTenantId())
                .eq(ProjectOutsourcingReceiptDO::getStatus, ProjectOutsourcingDocumentStatusEnum.CONFIRMED.getStatus())
                .orderByAsc(ProjectOutsourcingReceiptDO::getId));
    }

    /** 对账命令已经授权并锁定订单，按订单、项目和租户读取结算事实。 */
    default List<ProjectOutsourcingReceiptDO> selectConfirmedForReconciliationForUpdate(Long projectId, Long orderId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectConfirmedForReconciliationByTenantForUpdate(projectId, orderId, tenantId));
    }

    @Select("SELECT " + RECEIPT_COLUMNS + " FROM project_outsourcing_receipt "
            + "WHERE order_id = #{orderId} AND project_id = #{projectId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "AND status = 'CONFIRMED' ORDER BY id ASC FOR UPDATE")
    List<ProjectOutsourcingReceiptDO> selectConfirmedForReconciliationByTenantForUpdate(
            @Param("projectId") Long projectId, @Param("orderId") Long orderId, @Param("tenantId") Long tenantId);

    @Select("SELECT " + RECEIPT_COLUMNS + " FROM project_outsourcing_receipt "
            + "WHERE order_id = #{orderId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "ORDER BY id ASC FOR UPDATE")
    List<ProjectOutsourcingReceiptDO> selectListByOrderIdAndTenantIdForUpdate(
            @Param("orderId") Long orderId, @Param("tenantId") Long tenantId);

    default boolean isLatestConfirmedReceiptForUpdate(Long orderId, Long receiptId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        List<Long> ids = InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectConfirmedReceiptIdsByPostingOrderForUpdate(orderId, tenantId));
        return !ids.isEmpty() && receiptId.equals(ids.get(0));
    }

    @Select("SELECT h.id FROM project_outsourcing_receipt h "
            + "WHERE h.order_id = #{orderId} AND h.tenant_id = #{tenantId} AND h.deleted = 0 "
            + "AND h.status = 'CONFIRMED' ORDER BY h.confirmed_at DESC, h.id DESC FOR UPDATE")
    List<Long> selectConfirmedReceiptIdsByPostingOrderForUpdate(@Param("orderId") Long orderId,
                                                                 @Param("tenantId") Long tenantId);

    default int markConfirmed(Long receiptId, String requestId, Long operatorUserId,
                              LocalDateTime confirmedAt) {
        return markConfirmedForTenant(receiptId, requestId, operatorUserId, confirmedAt,
                TenantContextHolder.getRequiredTenantId());
    }

    @Update("UPDATE project_outsourcing_receipt SET status = 'CONFIRMED', request_id = #{requestId}, "
            + "confirmed_by = #{operatorUserId}, confirmed_at = #{confirmedAt}, updater = #{operatorUserId} "
            + "WHERE id = #{receiptId} AND tenant_id = #{tenantId} AND deleted = 0 AND status = 'DRAFT'")
    int markConfirmedForTenant(@Param("receiptId") Long receiptId,
                               @Param("requestId") String requestId,
                               @Param("operatorUserId") Long operatorUserId,
                               @Param("confirmedAt") LocalDateTime confirmedAt,
                               @Param("tenantId") Long tenantId);

    default int markReversed(Long receiptId, String requestId, Long operatorUserId,
                             LocalDateTime reversedAt, String reason) {
        return markReversedForTenant(receiptId, requestId, operatorUserId, reversedAt, reason,
                TenantContextHolder.getRequiredTenantId());
    }

    @Update("UPDATE project_outsourcing_receipt SET status = 'REVERSED', reverse_request_id = #{requestId}, "
            + "reversed_by = #{operatorUserId}, reversed_at = #{reversedAt}, reverse_reason = #{reason}, "
            + "updater = #{operatorUserId} WHERE id = #{receiptId} AND tenant_id = #{tenantId} "
            + "AND deleted = 0 AND status = 'CONFIRMED'")
    int markReversedForTenant(@Param("receiptId") Long receiptId,
                              @Param("requestId") String requestId,
                              @Param("operatorUserId") Long operatorUserId,
                              @Param("reversedAt") LocalDateTime reversedAt,
                              @Param("reason") String reason,
                              @Param("tenantId") Long tenantId);

}
