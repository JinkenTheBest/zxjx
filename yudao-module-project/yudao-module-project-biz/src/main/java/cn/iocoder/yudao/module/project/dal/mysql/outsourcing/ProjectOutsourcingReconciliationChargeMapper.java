package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationChargeDO;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ProjectOutsourcingReconciliationChargeMapper
        extends BaseMapperX<ProjectOutsourcingReconciliationChargeDO> {

    String COLUMNS = "id, reconciliation_id, charge_type, order_item_id, loss_id, settlement_basis, "
            + "quantity, tax_included_unit_price, tax_rate, gross_amount, net_amount, tax_amount, remark, "
            + "creator, create_time, updater, update_time, deleted, tenant_id";

    default List<ProjectOutsourcingReconciliationChargeDO> selectListByReconciliationId(Long id) {
        return selectListByReconciliationIdAndTenantId(id, TenantContextHolder.getRequiredTenantId());
    }

    @Select("SELECT " + COLUMNS + " FROM project_outsourcing_reconciliation_charge "
            + "WHERE reconciliation_id = #{id} AND tenant_id = #{tenantId} AND deleted = 0 ORDER BY id ASC")
    List<ProjectOutsourcingReconciliationChargeDO> selectListByReconciliationIdAndTenantId(
            @Param("id") Long id, @Param("tenantId") Long tenantId);

    default List<ProjectOutsourcingReconciliationChargeDO> selectListByReconciliationIdForUpdate(Long id) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectListByReconciliationIdAndTenantIdForUpdate(id, tenantId));
    }

    @Select("SELECT " + COLUMNS + " FROM project_outsourcing_reconciliation_charge "
            + "WHERE reconciliation_id = #{id} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "ORDER BY id ASC FOR UPDATE")
    List<ProjectOutsourcingReconciliationChargeDO> selectListByReconciliationIdAndTenantIdForUpdate(
            @Param("id") Long id, @Param("tenantId") Long tenantId);

    default int deleteByReconciliationId(Long id) {
        return delete(new LambdaQueryWrapperX<ProjectOutsourcingReconciliationChargeDO>()
                .eq(ProjectOutsourcingReconciliationChargeDO::getReconciliationId, id)
                .eq(ProjectOutsourcingReconciliationChargeDO::getTenantId,
                        TenantContextHolder.getRequiredTenantId()));
    }

}
