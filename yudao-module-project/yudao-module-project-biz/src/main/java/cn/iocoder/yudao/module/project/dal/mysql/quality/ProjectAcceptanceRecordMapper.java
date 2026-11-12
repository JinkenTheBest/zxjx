package cn.iocoder.yudao.module.project.dal.mysql.quality;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptancePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceResultEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Project acceptance record mapper.
 */
@Mapper
public interface ProjectAcceptanceRecordMapper extends BaseMapperX<ProjectAcceptanceRecordDO> {

    default PageResult<ProjectAcceptanceRecordDO> selectPage(ProjectAcceptancePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectAcceptanceRecordDO>()
                .likeIfPresent(ProjectAcceptanceRecordDO::getAcceptanceNo, reqVO.getAcceptanceNo())
                .eqIfPresent(ProjectAcceptanceRecordDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectAcceptanceRecordDO::getProcessTaskId, reqVO.getProcessTaskId())
                .eqIfPresent(ProjectAcceptanceRecordDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ProjectAcceptanceRecordDO::getResult, reqVO.getResult())
                .orderByDesc(ProjectAcceptanceRecordDO::getAcceptanceDate)
                .orderByDesc(ProjectAcceptanceRecordDO::getId));
    }

    default ProjectAcceptanceRecordDO selectByAcceptanceNo(String acceptanceNo) {
        return selectOne(new LambdaQueryWrapperX<ProjectAcceptanceRecordDO>()
                .eq(ProjectAcceptanceRecordDO::getAcceptanceNo, acceptanceNo));
    }

    default ProjectAcceptanceRecordDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectAcceptanceRecordDO::getId, id);
    }

    default boolean existsByProjectId(Long projectId) {
        return selectCount(new LambdaQueryWrapperX<ProjectAcceptanceRecordDO>()
                .eq(ProjectAcceptanceRecordDO::getProjectId, projectId)) > 0;
    }

    /** 仅对已授权项目汇总申请占量；写路径持有项目锁并使用当前读，避免RR快照漏掉刚提交批次。 */
    default List<ProjectAcceptanceRecordDO> selectInitialForApplicationCapacity(Long projectId, boolean currentRead) {
        return cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils.executeIgnore(() -> {
            LambdaQueryWrapperX<ProjectAcceptanceRecordDO> query = new LambdaQueryWrapperX<ProjectAcceptanceRecordDO>()
                    .eq(ProjectAcceptanceRecordDO::getProjectId, projectId)
                    .eq(ProjectAcceptanceRecordDO::getAcceptanceType, ProjectAcceptanceTypeEnum.INITIAL.getType());
            query.ne(ProjectAcceptanceRecordDO::getStatus, ProjectAcceptanceStatusEnum.VOIDED.getStatus());
            if (currentRead) query.last("FOR UPDATE");
            return selectList(query);
        });
    }

    default BigDecimal sumEffectiveInitialBatchQtyByProjectId(Long projectId) {
        QueryWrapper<ProjectAcceptanceRecordDO> query = new QueryWrapper<>();
        query.select("COALESCE(SUM(batch_qty), 0)")
                .eq("project_id", projectId)
                .eq("acceptance_type", ProjectAcceptanceTypeEnum.INITIAL.getType())
                .ne("status", ProjectAcceptanceStatusEnum.VOIDED.getStatus());
        return toBigDecimal(selectObjs(query));
    }

    default BigDecimal sumEffectiveQualifiedQtyByProjectId(Long projectId) {
        QueryWrapper<ProjectAcceptanceRecordDO> query = new QueryWrapper<>();
        query.select("COALESCE(SUM(qualified_qty), 0)")
                .eq("project_id", projectId)
                .ne("status", ProjectAcceptanceStatusEnum.VOIDED.getStatus());
        return toBigDecimal(selectObjs(query));
    }

    default List<ProjectAcceptanceRecordDO> selectEffectiveQualifiedQtyByProjectIds(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Collections.emptyList();
        }
        QueryWrapper<ProjectAcceptanceRecordDO> query = new QueryWrapper<>();
        query.select("project_id", "COALESCE(SUM(qualified_qty), 0) AS qualified_qty")
                .in("project_id", projectIds)
                .ne("status", ProjectAcceptanceStatusEnum.VOIDED.getStatus())
                .groupBy("project_id");
        return selectList(query);
    }

    default List<ProjectAcceptanceRecordDO> selectInboundEligibleListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectAcceptanceRecordDO>()
                .eq(ProjectAcceptanceRecordDO::getProjectId, projectId)
                .ne(ProjectAcceptanceRecordDO::getStatus, ProjectAcceptanceStatusEnum.VOIDED.getStatus())
                .in(ProjectAcceptanceRecordDO::getResult,
                        ProjectAcceptanceResultEnum.QUALIFIED.getResult(),
                        ProjectAcceptanceResultEnum.MIXED.getResult())
                .gt(ProjectAcceptanceRecordDO::getQualifiedQty, BigDecimal.ZERO)
                .orderByDesc(ProjectAcceptanceRecordDO::getAcceptanceDate)
                .orderByDesc(ProjectAcceptanceRecordDO::getId));
    }

    default List<ProjectAcceptanceRecordDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectAcceptanceRecordDO>()
                .eq(ProjectAcceptanceRecordDO::getProjectId, projectId)
                .orderByAsc(ProjectAcceptanceRecordDO::getAcceptanceDate)
                .orderByAsc(ProjectAcceptanceRecordDO::getId)
                .last("LIMIT 10001"));
    }

    static BigDecimal toBigDecimal(List<Object> aggregateValues) {
        if (aggregateValues == null || aggregateValues.isEmpty() || aggregateValues.get(0) == null) {
            return BigDecimal.ZERO;
        }
        Object value = aggregateValues.get(0);
        return value instanceof BigDecimal ? (BigDecimal) value : new BigDecimal(value.toString());
    }

}
