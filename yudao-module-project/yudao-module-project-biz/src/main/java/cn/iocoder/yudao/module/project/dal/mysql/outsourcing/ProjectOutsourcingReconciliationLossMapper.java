package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationLossDO;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.util.List;

@Mapper
public interface ProjectOutsourcingReconciliationLossMapper
        extends BaseMapperX<ProjectOutsourcingReconciliationLossDO> {

    String COLUMNS = "id, reconciliation_id, order_item_id, quantity, responsibility, reason, "
            + "unit_cost, amount, creator, create_time, updater, update_time, deleted, tenant_id";

    default List<ProjectOutsourcingReconciliationLossDO> selectListByReconciliationId(Long id) {
        return selectListByReconciliationIdAndTenantId(id, TenantContextHolder.getRequiredTenantId());
    }

    @Select("SELECT " + COLUMNS + " FROM project_outsourcing_reconciliation_loss "
            + "WHERE reconciliation_id = #{id} AND tenant_id = #{tenantId} AND deleted = 0 ORDER BY id ASC")
    List<ProjectOutsourcingReconciliationLossDO> selectListByReconciliationIdAndTenantId(
            @Param("id") Long id, @Param("tenantId") Long tenantId);

    default List<ProjectOutsourcingReconciliationLossDO> selectListByReconciliationIdForUpdate(Long id) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                () -> selectListByReconciliationIdAndTenantIdForUpdate(id, tenantId));
    }

    @Select("SELECT " + COLUMNS + " FROM project_outsourcing_reconciliation_loss "
            + "WHERE reconciliation_id = #{id} AND tenant_id = #{tenantId} AND deleted = 0 "
            + "ORDER BY id ASC FOR UPDATE")
    List<ProjectOutsourcingReconciliationLossDO> selectListByReconciliationIdAndTenantIdForUpdate(
            @Param("id") Long id, @Param("tenantId") Long tenantId);

    default int updateValuation(Long lossId, BigDecimal unitCost, BigDecimal amount) {
        Long operatorUserId = SecurityFrameworkUtils.getLoginUserId();
        if (operatorUserId == null) {
            throw new IllegalStateException("Loss valuation updater is required");
        }
        return updateValuation(lossId, unitCost, amount, operatorUserId);
    }

    default int updateValuation(Long lossId, BigDecimal unitCost, BigDecimal amount,
                                Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
        return updateValuationForTenant(lossId, unitCost, amount, operatorUserId,
                TenantContextHolder.getRequiredTenantId());
    }

    @Update("UPDATE project_outsourcing_reconciliation_loss l "
            + "INNER JOIN project_outsourcing_reconciliation r ON r.id = l.reconciliation_id "
            + "AND r.tenant_id = l.tenant_id AND r.deleted = 0 "
            + "SET l.unit_cost = #{unitCost}, l.amount = #{amount}, l.updater = #{operatorUserId} "
            + "WHERE l.id = #{lossId} AND l.tenant_id = #{tenantId} AND l.deleted = 0 "
            + "AND l.unit_cost = 0 AND l.amount = 0 AND r.status = 'DRAFT' AND r.active_slot = 1")
    int updateValuationForTenant(@Param("lossId") Long lossId, @Param("unitCost") BigDecimal unitCost,
                                 @Param("amount") BigDecimal amount,
                                 @Param("operatorUserId") Long operatorUserId,
                                 @Param("tenantId") Long tenantId);

    default int deleteByReconciliationId(Long id) {
        return delete(new LambdaQueryWrapperX<ProjectOutsourcingReconciliationLossDO>()
                .eq(ProjectOutsourcingReconciliationLossDO::getReconciliationId, id)
                .eq(ProjectOutsourcingReconciliationLossDO::getTenantId,
                        TenantContextHolder.getRequiredTenantId()));
    }

}
