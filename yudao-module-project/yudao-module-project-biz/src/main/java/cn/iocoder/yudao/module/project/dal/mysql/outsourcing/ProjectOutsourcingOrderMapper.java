package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingOrderTypeEnum;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderPageDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;

import java.util.Collection;

/**
 * Project outsourcing order mapper.
 */
@Mapper
public interface ProjectOutsourcingOrderMapper extends BaseMapperX<ProjectOutsourcingOrderDO> {

    default PageResult<ProjectOutsourcingOrderDO> selectPage(ProjectOutsourcingOrderPageDTO request) {
        return selectPage(request, new LambdaQueryWrapperX<ProjectOutsourcingOrderDO>()
                .likeIfPresent(ProjectOutsourcingOrderDO::getOrderNo, request.getOrderNo())
                .eqIfPresent(ProjectOutsourcingOrderDO::getProjectId, request.getProjectId())
                .eqIfPresent(ProjectOutsourcingOrderDO::getPlanApprovalId, request.getPlanApprovalId())
                .eqIfPresent(ProjectOutsourcingOrderDO::getVendorId, request.getVendorId())
                .eqIfPresent(ProjectOutsourcingOrderDO::getOrderType, request.getOrderType())
                .eqIfPresent(ProjectOutsourcingOrderDO::getStatus, request.getStatus())
                .orderByDesc(ProjectOutsourcingOrderDO::getId));
    }

    default ProjectOutsourcingOrderDO selectByOrderNo(String orderNo) {
        return selectOne(ProjectOutsourcingOrderDO::getOrderNo, orderNo);
    }

    default PageResult<ProjectOutsourcingOrderDO> selectReconciliationOrderOptions(
            Long projectId, String orderNo, PageParam page, Collection<String> statuses) {
        return selectPage(page, new LambdaQueryWrapperX<ProjectOutsourcingOrderDO>()
                .eq(ProjectOutsourcingOrderDO::getProjectId, projectId)
                .eq(ProjectOutsourcingOrderDO::getTenantId, TenantContextHolder.getRequiredTenantId())
                .eq(ProjectOutsourcingOrderDO::getVirtualFlow, true)
                .eq(ProjectOutsourcingOrderDO::getOrderType, ProjectOutsourcingOrderTypeEnum.REPAIR.getType())
                .in(ProjectOutsourcingOrderDO::getStatus, statuses)
                .likeIfPresent(ProjectOutsourcingOrderDO::getOrderNo, orderNo)
                .orderByDesc(ProjectOutsourcingOrderDO::getId)
                .select(ProjectOutsourcingOrderDO::getId, ProjectOutsourcingOrderDO::getOrderNo,
                        ProjectOutsourcingOrderDO::getProjectId, ProjectOutsourcingOrderDO::getStatus));
    }

    default ProjectOutsourcingOrderDO selectVisibleReconciliationOrder(Long id) {
        return selectOne(new LambdaQueryWrapperX<ProjectOutsourcingOrderDO>()
                .eq(ProjectOutsourcingOrderDO::getId, id)
                .eq(ProjectOutsourcingOrderDO::getTenantId, TenantContextHolder.getRequiredTenantId()));
    }

    default ProjectOutsourcingOrderDO selectByIdForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<ProjectOutsourcingOrderDO>()
                .eq(ProjectOutsourcingOrderDO::getId, id)
                .eq(ProjectOutsourcingOrderDO::getTenantId, TenantContextHolder.getRequiredTenantId())
                .last("FOR UPDATE"));
    }

    @Select("SELECT COUNT(*) FROM project_outsourcing_order WHERE vendor_id = #{vendorId}")
    Long selectHistoricalCountByVendorId(@Param("vendorId") Long vendorId);

    default int updateStatus(Long orderId, String currentStatus, String targetStatus) {
        return updateStatusForTenant(orderId, currentStatus, targetStatus,
                TenantContextHolder.getRequiredTenantId());
    }

    @Update("UPDATE project_outsourcing_order SET status = #{targetStatus} "
            + "WHERE id = #{orderId} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "AND status = #{currentStatus}")
    int updateStatusForTenant(@Param("orderId") Long orderId,
                              @Param("currentStatus") String currentStatus,
                              @Param("targetStatus") String targetStatus,
                              @Param("tenantId") Long tenantId);

}
