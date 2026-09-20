package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationCancelSnapshotDO;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;

@Mapper
public interface ProjectOutsourcingReconciliationCancelSnapshotMapper
        extends BaseMapperX<ProjectOutsourcingReconciliationCancelSnapshotDO> {

    String COLUMNS = "id, reconciliation_id, order_item_id, cancelled_quantity_before, "
            + "cancelled_quantity_delta, creator, create_time, updater, update_time, deleted, tenant_id";

    default List<ProjectOutsourcingReconciliationCancelSnapshotDO> selectListByReconciliationId(Long id) {
        return selectListByReconciliationIdAndTenantId(id, TenantContextHolder.getRequiredTenantId());
    }

    @Select("SELECT " + COLUMNS + " FROM project_outsourcing_reconciliation_cancel_snapshot "
            + "WHERE reconciliation_id = #{id} AND tenant_id = #{tenantId} AND deleted = 0 ORDER BY id ASC")
    List<ProjectOutsourcingReconciliationCancelSnapshotDO> selectListByReconciliationIdAndTenantId(
            @Param("id") Long id, @Param("tenantId") Long tenantId);

    default List<ProjectOutsourcingReconciliationCancelSnapshotDO>
            selectListByReconciliationIdForUpdate(Long id) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectListByReconciliationIdAndTenantIdForUpdate(id, tenantId));
    }

    @Select("SELECT " + COLUMNS + " FROM project_outsourcing_reconciliation_cancel_snapshot "
            + "WHERE reconciliation_id = #{id} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "ORDER BY id ASC FOR UPDATE")
    List<ProjectOutsourcingReconciliationCancelSnapshotDO> selectListByReconciliationIdAndTenantIdForUpdate(
            @Param("id") Long id, @Param("tenantId") Long tenantId);

    default int deleteByReconciliationId(Long id) {
        return delete(new LambdaQueryWrapperX<ProjectOutsourcingReconciliationCancelSnapshotDO>()
                .eq(ProjectOutsourcingReconciliationCancelSnapshotDO::getReconciliationId, id)
                .eq(ProjectOutsourcingReconciliationCancelSnapshotDO::getTenantId,
                        TenantContextHolder.getRequiredTenantId()));
    }

}
