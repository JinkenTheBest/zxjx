package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssuePageDTO;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Project outsourcing material issue mapper.
 */
@Mapper
public interface ProjectOutsourcingIssueMapper extends BaseMapperX<ProjectOutsourcingIssueDO> {

    String ISSUE_COLUMNS = "id, issue_no, order_id, project_id, status, request_id, confirmed_by, "
            + "confirmed_at, reverse_request_id, reversed_by, reversed_at, reverse_reason, remark, "
            + "creator, create_time, updater, update_time, deleted, tenant_id";

    default PageResult<ProjectOutsourcingIssueDO> selectPage(ProjectOutsourcingIssuePageDTO request) {
        return selectPage(request, new LambdaQueryWrapperX<ProjectOutsourcingIssueDO>()
                .eq(ProjectOutsourcingIssueDO::getTenantId, TenantContextHolder.getRequiredTenantId())
                .likeIfPresent(ProjectOutsourcingIssueDO::getIssueNo, request.getIssueNo())
                .eqIfPresent(ProjectOutsourcingIssueDO::getOrderId, request.getOrderId())
                .eqIfPresent(ProjectOutsourcingIssueDO::getProjectId, request.getProjectId())
                .eqIfPresent(ProjectOutsourcingIssueDO::getStatus, request.getStatus())
                .orderByDesc(ProjectOutsourcingIssueDO::getId));
    }

    default ProjectOutsourcingIssueDO selectByIssueNo(String issueNo) {
        return selectOne(new LambdaQueryWrapperX<ProjectOutsourcingIssueDO>()
                .eq(ProjectOutsourcingIssueDO::getIssueNo, issueNo)
                .eq(ProjectOutsourcingIssueDO::getTenantId, TenantContextHolder.getRequiredTenantId()));
    }

    default ProjectOutsourcingIssueDO selectVisibleById(Long id) {
        return selectOne(new LambdaQueryWrapperX<ProjectOutsourcingIssueDO>()
                .eq(ProjectOutsourcingIssueDO::getId, id)
                .eq(ProjectOutsourcingIssueDO::getTenantId, TenantContextHolder.getRequiredTenantId()));
    }

    default ProjectOutsourcingIssueDO selectVisibleByIdIncludingDeleted(Long id) {
        return selectByIdAndTenantIdIncludingDeleted(id, TenantContextHolder.getRequiredTenantId());
    }

    @Select("SELECT " + ISSUE_COLUMNS + " FROM project_outsourcing_issue "
            + "WHERE id = #{id} AND tenant_id = #{tenantId}")
    ProjectOutsourcingIssueDO selectByIdAndTenantIdIncludingDeleted(@Param("id") Long id,
                                                                    @Param("tenantId") Long tenantId);

    default ProjectOutsourcingIssueDO selectByIdForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<ProjectOutsourcingIssueDO>()
                .eq(ProjectOutsourcingIssueDO::getId, id)
                .eq(ProjectOutsourcingIssueDO::getTenantId, TenantContextHolder.getRequiredTenantId())
                .last("FOR UPDATE"));
    }

    default boolean isLatestConfirmedIssueForUpdate(Long orderId, Long issueId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        List<Long> issueIds = InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectConfirmedIssueIdsByPostingOrderForUpdate(orderId, tenantId));
        return !issueIds.isEmpty() && issueId.equals(issueIds.get(0));
    }

    @Select("SELECT i.id FROM project_outsourcing_issue i "
            + "WHERE i.order_id = #{orderId} AND i.tenant_id = #{tenantId} AND i.deleted = 0 "
            + "AND i.status = 'CONFIRMED' "
            + "ORDER BY (SELECT MAX(COALESCE(ii.target_stock_ledger_id, ii.source_stock_ledger_id)) FROM project_outsourcing_issue_item ii "
            + "WHERE ii.issue_id = i.id AND ii.tenant_id = #{tenantId} AND ii.deleted = 0) DESC, "
            + "i.id DESC FOR UPDATE")
    List<Long> selectConfirmedIssueIdsByPostingOrderForUpdate(@Param("orderId") Long orderId,
                                                               @Param("tenantId") Long tenantId);

    default Long countOtherConfirmedIssuesForUpdate(Long orderId, Long issueId) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return (long) InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectOtherConfirmedIssueIdsForUpdate(orderId, issueId, tenantId)).size();
    }

    @Select("SELECT id FROM project_outsourcing_issue "
            + "WHERE order_id = #{orderId} AND id <> #{issueId} "
            + "AND tenant_id = #{tenantId} AND deleted = 0 AND status = 'CONFIRMED' FOR UPDATE")
    List<Long> selectOtherConfirmedIssueIdsForUpdate(@Param("orderId") Long orderId,
                                                     @Param("issueId") Long issueId,
                                                     @Param("tenantId") Long tenantId);

    default int markConfirmed(Long issueId, String requestId, Long operatorUserId,
                              LocalDateTime confirmedAt) {
        return markConfirmedForTenant(issueId, requestId, operatorUserId, confirmedAt,
                TenantContextHolder.getRequiredTenantId());
    }

    @Update("UPDATE project_outsourcing_issue SET status = 'CONFIRMED', request_id = #{requestId}, "
            + "confirmed_by = #{operatorUserId}, confirmed_at = #{confirmedAt}, updater = #{operatorUserId} "
            + "WHERE id = #{issueId} AND tenant_id = #{tenantId} AND deleted = 0 AND status = 'DRAFT'")
    int markConfirmedForTenant(@Param("issueId") Long issueId,
                               @Param("requestId") String requestId,
                               @Param("operatorUserId") Long operatorUserId,
                               @Param("confirmedAt") LocalDateTime confirmedAt,
                               @Param("tenantId") Long tenantId);

    default int markReversed(Long issueId, String requestId, Long operatorUserId,
                             LocalDateTime reversedAt, String reason) {
        return markReversedForTenant(issueId, requestId, operatorUserId, reversedAt, reason,
                TenantContextHolder.getRequiredTenantId());
    }

    @Update("UPDATE project_outsourcing_issue SET status = 'REVERSED', reverse_request_id = #{requestId}, "
            + "reversed_by = #{operatorUserId}, reversed_at = #{reversedAt}, reverse_reason = #{reason}, "
            + "updater = #{operatorUserId} WHERE id = #{issueId} AND tenant_id = #{tenantId} "
            + "AND deleted = 0 AND status = 'CONFIRMED'")
    int markReversedForTenant(@Param("issueId") Long issueId,
                              @Param("requestId") String requestId,
                              @Param("operatorUserId") Long operatorUserId,
                              @Param("reversedAt") LocalDateTime reversedAt,
                              @Param("reason") String reason,
                              @Param("tenantId") Long tenantId);

}
