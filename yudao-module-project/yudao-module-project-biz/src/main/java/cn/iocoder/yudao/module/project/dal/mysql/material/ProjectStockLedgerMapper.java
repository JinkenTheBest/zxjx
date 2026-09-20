package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectStockLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project stock ledger mapper.
 */
@Mapper
public interface ProjectStockLedgerMapper extends BaseMapperX<ProjectStockLedgerDO> {

    default PageResult<ProjectStockLedgerDO> selectPage(ProjectStockLedgerPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectStockLedgerDO>()
                .eqIfPresent(ProjectStockLedgerDO::getId, reqVO.getLedgerId())
                .eqIfPresent(ProjectStockLedgerDO::getMaterialId, reqVO.getMaterialId())
                .eqIfPresent(ProjectStockLedgerDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectStockLedgerDO::getBizType, reqVO.getBizType())
                .eqIfPresent(ProjectStockLedgerDO::getBizId, reqVO.getBizId())
                .betweenIfPresent(ProjectStockLedgerDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ProjectStockLedgerDO::getCreateTime)
                .orderByDesc(ProjectStockLedgerDO::getId));
    }

    default List<ProjectStockLedgerDO> selectListByBiz(String bizType, Long bizId) {
        return selectList(new LambdaQueryWrapperX<ProjectStockLedgerDO>()
                .eq(ProjectStockLedgerDO::getBizType, bizType)
                .eq(ProjectStockLedgerDO::getBizId, bizId)
                .orderByDesc(ProjectStockLedgerDO::getId));
    }

    default List<ProjectStockLedgerDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectStockLedgerDO>()
                .eq(ProjectStockLedgerDO::getProjectId, projectId)
                .orderByDesc(ProjectStockLedgerDO::getId));
    }

    default List<ProjectStockLedgerDO> selectListByMaterialId(Long materialId) {
        return selectList(new LambdaQueryWrapperX<ProjectStockLedgerDO>()
                .eq(ProjectStockLedgerDO::getMaterialId, materialId)
                .orderByDesc(ProjectStockLedgerDO::getId));
    }

    default ProjectStockLedgerDO selectByIdempotencyKey(String idempotencyKey) {
        return selectOne(ProjectStockLedgerDO::getIdempotencyKey, idempotencyKey);
    }

    default ProjectStockLedgerDO selectByIdempotencyKeyForUpdate(String idempotencyKey) {
        return selectOne(new LambdaQueryWrapperX<ProjectStockLedgerDO>()
                .eq(ProjectStockLedgerDO::getIdempotencyKey, idempotencyKey)
                .last("FOR UPDATE"));
    }

    default ProjectStockLedgerDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectStockLedgerDO::getId, id);
    }

    default ProjectStockLedgerDO selectByReverseSourceIdForUpdate(Long reverseSourceId) {
        return selectOne(new LambdaQueryWrapperX<ProjectStockLedgerDO>()
                .eq(ProjectStockLedgerDO::getReverseSourceId, reverseSourceId)
                .last("FOR UPDATE"));
    }

}
