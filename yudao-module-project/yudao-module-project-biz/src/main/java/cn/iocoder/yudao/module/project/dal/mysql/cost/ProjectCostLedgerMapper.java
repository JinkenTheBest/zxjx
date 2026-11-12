package cn.iocoder.yudao.module.project.dal.mysql.cost;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.domain.cost.ProjectActualCostPolicy;
import org.apache.ibatis.annotations.Mapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Project cost ledger mapper.
 */
@Mapper
public interface ProjectCostLedgerMapper extends BaseMapperX<ProjectCostLedgerDO> {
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
        return selectList(new LambdaQueryWrapperX<ProjectCostLedgerDO>()
                .orderByAsc(ProjectCostLedgerDO::getCostType)
                .orderByAsc(ProjectCostLedgerDO::getSourceType)
                .orderByAsc(ProjectCostLedgerDO::getId));
    }

    default List<ProjectCostLedgerDO> selectListForDashboardCostPeriod(LocalDate start, LocalDate nextMonth) {
        return selectList(new LambdaQueryWrapperX<ProjectCostLedgerDO>()
                .ge(ProjectCostLedgerDO::getOccurDate, start)
                .lt(ProjectCostLedgerDO::getOccurDate, nextMonth)
                .orderByAsc(ProjectCostLedgerDO::getId));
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
        return selectList(new LambdaQueryWrapperX<ProjectCostLedgerDO>()
                .eq(ProjectCostLedgerDO::getProjectId, projectId)
                .last("FOR UPDATE")).stream()
                .filter(row -> ProjectActualCostPolicy.includes(row.getSourceType(), row.getCostType()))
                .map(ProjectCostLedgerDO::getAmount)
                .map(amount -> amount == null ? BigDecimal.ZERO : amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

}
