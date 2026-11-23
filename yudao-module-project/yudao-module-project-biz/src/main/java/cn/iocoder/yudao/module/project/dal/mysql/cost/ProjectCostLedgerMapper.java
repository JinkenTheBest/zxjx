package cn.iocoder.yudao.module.project.dal.mysql.cost;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.domain.cost.ProjectActualCostPolicy;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Project cost ledger mapper.
 */
@Mapper
public interface ProjectCostLedgerMapper extends BaseMapperX<ProjectCostLedgerDO> {
    String CONFIRMED_COST_APPLY_WHERE = "deleted = 0 AND approval_status = 'confirmed'";

    /** 仅首次批准的可见冲突检查，不用于重放或证明跨事务幂等。 */
    @com.baomidou.mybatisplus.annotation.InterceptorIgnore(dataPermission = "true")
    @org.apache.ibatis.annotations.Select("SELECT * FROM project_cost_ledger WHERE tenant_id=#{tenantId} AND source_type='material_requisition' AND source_id=#{sourceId}")
    List<ProjectCostLedgerDO> readMaterialRequisition(@org.apache.ibatis.annotations.Param("tenantId") Long tenantId,
            @org.apache.ibatis.annotations.Param("sourceId") Long sourceId);

    @com.baomidou.mybatisplus.annotation.InterceptorIgnore(dataPermission = "true")
    @org.apache.ibatis.annotations.Select("SELECT * FROM project_cost_ledger WHERE tenant_id=#{tenantId} AND id=#{id} FOR UPDATE")
    ProjectCostLedgerDO lockMaterialRequisitionById(@org.apache.ibatis.annotations.Param("tenantId") Long tenantId,
            @org.apache.ibatis.annotations.Param("id") Long id);

    /** 源领料单已校验权限并持排他锁；精确事实读包含逻辑删除，防止静默补账。 */
    @com.baomidou.mybatisplus.annotation.InterceptorIgnore(dataPermission = "true")
    @org.apache.ibatis.annotations.Select("SELECT * FROM project_cost_ledger WHERE tenant_id=#{tenantId} AND source_type='material_requisition' AND source_id=#{sourceId} FOR UPDATE")
    List<ProjectCostLedgerDO> selectMaterialRequisitionCurrent(@org.apache.ibatis.annotations.Param("tenantId") Long tenantId,
            @org.apache.ibatis.annotations.Param("sourceId") Long sourceId);

    /** 月度直接人工仅取当前有效流水；保留原租户和项目数据范围拦截。 */
    default List<ProjectCostLedgerDO> selectMonthlyDirectLabor(LocalDate firstDay, LocalDate nextMonth) {
        return selectList(new LambdaQueryWrapperX<ProjectCostLedgerDO>()
                .in(ProjectCostLedgerDO::getSourceType, "process_initial_labor", "process_dispatch_labor",
                        "repair_labor", "rework_labor", "rework_record")
                .eq(ProjectCostLedgerDO::getCostType, "labor")
                .eq(ProjectCostLedgerDO::getReverseFlag, false)
                .ge(ProjectCostLedgerDO::getOccurDate, firstDay)
                .lt(ProjectCostLedgerDO::getOccurDate, nextMonth)
                .orderByAsc(ProjectCostLedgerDO::getId));
    }

    default PageResult<ProjectCostLedgerDO> selectPage(ProjectCostLedgerPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectCostLedgerDO>()
                .eqIfPresent(ProjectCostLedgerDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectCostLedgerDO::getSourceType, reqVO.getSourceType())
                .eqIfPresent(ProjectCostLedgerDO::getSourceId, reqVO.getSourceId())
                .eqIfPresent(ProjectCostLedgerDO::getCostType, reqVO.getCostType())
                .betweenIfPresent(ProjectCostLedgerDO::getOccurDate, reqVO.getOccurDate())
                .orderByDesc(ProjectCostLedgerDO::getOccurDate)
                .orderByDesc(ProjectCostLedgerDO::getId));
    }

    default List<ProjectCostLedgerDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectCostLedgerDO>()
                .eq(ProjectCostLedgerDO::getProjectId, projectId)
                .orderByDesc(ProjectCostLedgerDO::getOccurDate)
                .orderByDesc(ProjectCostLedgerDO::getId));
    }

    default List<ProjectCostLedgerDO> selectListForDashboardCostStructure() {
        return retainConfirmedCostApplyRows(selectList(new LambdaQueryWrapperX<ProjectCostLedgerDO>()
                .orderByAsc(ProjectCostLedgerDO::getCostType)
                .orderByAsc(ProjectCostLedgerDO::getSourceType)
                .orderByAsc(ProjectCostLedgerDO::getId)), false);
    }

    default List<ProjectCostLedgerDO> selectListForDashboardCostPeriod(LocalDate start, LocalDate nextMonth) {
        return retainConfirmedCostApplyRows(selectList(new LambdaQueryWrapperX<ProjectCostLedgerDO>()
                .ge(ProjectCostLedgerDO::getOccurDate, start)
                .lt(ProjectCostLedgerDO::getOccurDate, nextMonth)
                .orderByAsc(ProjectCostLedgerDO::getId)), false);
    }

    default ProjectCostLedgerDO selectBySource(String sourceType, Long sourceId) {
        return selectOne(new LambdaQueryWrapperX<ProjectCostLedgerDO>()
                .eq(ProjectCostLedgerDO::getSourceType, sourceType)
                .eq(ProjectCostLedgerDO::getSourceId, sourceId));
    }

    default ProjectCostLedgerDO selectBySourceForUpdate(String sourceType, Long sourceId) {
        return selectOne(new LambdaQueryWrapperX<ProjectCostLedgerDO>()
                .eq(ProjectCostLedgerDO::getSourceType, sourceType)
                .eq(ProjectCostLedgerDO::getSourceId, sourceId).last("FOR UPDATE"));
    }

    default List<ProjectCostLedgerDO> selectListBySource(String sourceType, Long sourceId) {
        return selectList(new LambdaQueryWrapperX<ProjectCostLedgerDO>()
                .eq(ProjectCostLedgerDO::getSourceType, sourceType)
                .eq(ProjectCostLedgerDO::getSourceId, sourceId)
                .orderByAsc(ProjectCostLedgerDO::getId));
    }

    default ProjectCostLedgerDO selectByIdempotencyKey(String idempotencyKey) {
        return selectOne(ProjectCostLedgerDO::getIdempotencyKey, idempotencyKey);
    }

    default ProjectCostLedgerDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectCostLedgerDO::getId, id);
    }

    default ProjectCostLedgerDO selectByReverseSourceIdForUpdate(Long reverseSourceId) {
        return selectOne(new LambdaQueryWrapperX<ProjectCostLedgerDO>()
                .eq(ProjectCostLedgerDO::getReverseSourceId, reverseSourceId)
                .last("FOR UPDATE"));
    }

    default BigDecimal sumAmountByProjectId(Long projectId) {
        // 调用方先持有项目锁；当前读避免事务早期RR快照漏掉其它来源已提交的费用。
        List<ProjectCostLedgerDO> rows = selectList(new LambdaQueryWrapperX<ProjectCostLedgerDO>()
                .eq(ProjectCostLedgerDO::getProjectId, projectId)
                .last("FOR UPDATE"));
        return retainConfirmedCostApplyRows(rows, true).stream()
                .filter(row -> ProjectActualCostPolicy.includes(row.getSourceType(), row.getCostType()))
                .map(ProjectCostLedgerDO::getAmount)
                .map(amount -> amount == null ? BigDecimal.ZERO : amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** 台账分页仅以同租户、同项目的费用事实判定是否有效。 */
    default void restrictToConfirmedFeeSources(LambdaQueryWrapperX<ProjectCostLedgerDO> query) {
        query.and(row -> row.ne(ProjectCostLedgerDO::getSourceType, ProjectBizTypeConstants.COST_APPLY)
                .or().apply("EXISTS (SELECT 1 FROM project_cost_apply fee "
                        + "WHERE fee.id = project_cost_ledger.source_id "
                        + "AND fee.project_id = project_cost_ledger.project_id "
                        + "AND fee.tenant_id = project_cost_ledger.tenant_id "
                        + "AND " + CONFIRMED_COST_APPLY_WHERE + ")"));
    }

    /** 台账项目范围已在外层查询生效。只核对同租户台账来源的状态，不读取申请人数据。 */
    @InterceptorIgnore(dataPermission = "true")
    @Select("<script>SELECT id FROM project_cost_apply WHERE tenant_id = #{tenantId} "
            + "AND " + CONFIRMED_COST_APPLY_WHERE + " AND id IN "
            + "<foreach collection='sourceIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "<if test='currentRead'> ORDER BY id FOR SHARE</if></script>")
    List<Long> selectConfirmedCostApplyIds(@Param("tenantId") Long tenantId, @Param("sourceIds") List<Long> sourceIds,
                                          @Param("currentRead") boolean currentRead);

    default List<ProjectCostLedgerDO> retainConfirmedCostApplyRows(List<ProjectCostLedgerDO> rows, boolean currentRead) {
        List<Long> sourceIds = rows.stream()
                .filter(row -> ProjectBizTypeConstants.COST_APPLY.equals(row.getSourceType()))
                .map(ProjectCostLedgerDO::getSourceId)
                .filter(Objects::nonNull)
                .distinct().sorted().collect(Collectors.toList());
        if (sourceIds.isEmpty()) {
            return rows.stream().filter(row -> !ProjectBizTypeConstants.COST_APPLY.equals(row.getSourceType()))
                    .collect(Collectors.toList());
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        Set<Long> confirmedIds = new HashSet<>();
        int batchSize = 1000;
        for (int start = 0; start < sourceIds.size(); start += batchSize) {
            List<Long> batch = sourceIds.subList(start, Math.min(start + batchSize, sourceIds.size()));
            // 已显式绑定租户。当前读的 MySQL 锁子句需绕过 SQL 解析器，防止锁移到 ORDER BY 前。
            List<Long> confirmed = currentRead ? InterceptorIgnoreHelper.execute(
                    IgnoreStrategy.builder().tenantLine(true).dataPermission(true).build(),
                    () -> selectConfirmedCostApplyIds(tenantId, batch, true))
                    : selectConfirmedCostApplyIds(tenantId, batch, false);
            confirmedIds.addAll(confirmed);
        }
        return rows.stream().filter(row -> !ProjectBizTypeConstants.COST_APPLY.equals(row.getSourceType())
                || confirmedIds.contains(row.getSourceId())).collect(Collectors.toList());
    }

}
