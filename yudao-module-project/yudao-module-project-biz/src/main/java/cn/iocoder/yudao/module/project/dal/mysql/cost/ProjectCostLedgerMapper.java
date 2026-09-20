package cn.iocoder.yudao.module.project.dal.mysql.cost;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import org.apache.ibatis.annotations.Mapper;

import java.math.BigDecimal;
import java.util.List;

/**
 * Project cost ledger mapper.
 */
@Mapper
public interface ProjectCostLedgerMapper extends BaseMapperX<ProjectCostLedgerDO> {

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

    default ProjectCostLedgerDO selectBySource(String sourceType, Long sourceId) {
        return selectOne(new LambdaQueryWrapperX<ProjectCostLedgerDO>()
                .eq(ProjectCostLedgerDO::getSourceType, sourceType)
                .eq(ProjectCostLedgerDO::getSourceId, sourceId));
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
        return selectListByProjectId(projectId).stream()
                .map(ProjectCostLedgerDO::getAmount)
                .map(amount -> amount == null ? BigDecimal.ZERO : amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

}
