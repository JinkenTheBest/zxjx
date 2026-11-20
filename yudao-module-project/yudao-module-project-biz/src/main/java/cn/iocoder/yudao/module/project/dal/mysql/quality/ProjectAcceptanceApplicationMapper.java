package cn.iocoder.yudao.module.project.dal.mysql.quality;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceApplicationStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import org.apache.ibatis.annotations.Mapper;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

@Mapper
public interface ProjectAcceptanceApplicationMapper extends BaseMapperX<ProjectAcceptanceApplicationDO> {

    default ProjectAcceptanceApplicationDO selectByRequestId(Long applicantUserId, String requestId) {
        return selectOne(new LambdaQueryWrapperX<ProjectAcceptanceApplicationDO>()
                .eq(ProjectAcceptanceApplicationDO::getApplicantUserId, applicantUserId)
                .eq(ProjectAcceptanceApplicationDO::getRequestId, requestId));
    }

    /** 已授权项目下的写事务当前读；租户与逻辑删除过滤始终保留。 */
    default ProjectAcceptanceApplicationDO selectByRequestIdForUpdate(Long applicantUserId, String requestId) {
        return cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils.executeIgnore(() ->
                selectOne(new LambdaQueryWrapperX<ProjectAcceptanceApplicationDO>()
                        .eq(ProjectAcceptanceApplicationDO::getApplicantUserId, applicantUserId)
                        .eq(ProjectAcceptanceApplicationDO::getRequestId, requestId).last("FOR UPDATE")));
    }

    default java.util.List<ProjectAcceptanceApplicationDO> selectInitialForCapacity(Long projectId, boolean currentRead) {
        return cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils.executeIgnore(() -> {
            LambdaQueryWrapperX<ProjectAcceptanceApplicationDO> query = new LambdaQueryWrapperX<ProjectAcceptanceApplicationDO>()
                    .eq(ProjectAcceptanceApplicationDO::getProjectId, projectId)
                    .eq(ProjectAcceptanceApplicationDO::getAcceptanceType,
                            cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum.INITIAL.getType());
            if (currentRead) query.last("FOR UPDATE");
            return selectList(query);
        });
    }

    default ProjectAcceptanceApplicationDO selectInitialForUpdate(Long projectId) {
        return cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils.executeIgnore(() ->
                selectOne(new LambdaQueryWrapperX<ProjectAcceptanceApplicationDO>()
                        .eq(ProjectAcceptanceApplicationDO::getProjectId, projectId)
                        .eq(ProjectAcceptanceApplicationDO::getAcceptanceType,
                                cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum.INITIAL.getType())
                        .last("FOR UPDATE")));
    }

    default ProjectAcceptanceApplicationDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectAcceptanceApplicationDO::getId, id);
    }

    default List<ProjectAcceptanceApplicationDO> selectPendingReinspections(Collection<Long> reworkIds) {
        return selectList(pendingReinspections()
                .in(ProjectAcceptanceApplicationDO::getReworkId, reworkIds)
                .orderByDesc(ProjectAcceptanceApplicationDO::getId));
    }

    /** 在写事务中当前读同轮在途复验。租户 SQL 改写会重排 LIMIT 和 FOR UPDATE，只读主键并保留行锁。 */
    default boolean existsPendingReinspectionForUpdate(Long projectId, Long reworkId, Long sourceAcceptanceId) {
        return !selectList(pendingReinspections()
                .eq(ProjectAcceptanceApplicationDO::getProjectId, projectId)
                .eq(ProjectAcceptanceApplicationDO::getReworkId, reworkId)
                .eq(ProjectAcceptanceApplicationDO::getSourceAcceptanceId, sourceAcceptanceId)
                .select(ProjectAcceptanceApplicationDO::getId)
                .last("FOR UPDATE")).isEmpty();
    }

    static LambdaQueryWrapperX<ProjectAcceptanceApplicationDO> pendingReinspections() {
        return new LambdaQueryWrapperX<ProjectAcceptanceApplicationDO>()
                .eq(ProjectAcceptanceApplicationDO::getAcceptanceType, ProjectAcceptanceTypeEnum.REINSPECTION.getType())
                .in(ProjectAcceptanceApplicationDO::getStatus, Arrays.asList(
                        ProjectAcceptanceApplicationStatusEnum.SUBMITTED.getStatus(),
                        ProjectAcceptanceApplicationStatusEnum.PROCESSING.getStatus()));
    }

    default PageResult<ProjectAcceptanceApplicationDO> selectPage(ProjectAcceptanceApplicationPageReqVO reqVO) {
        return selectPage(reqVO, (Long) null);
    }

    default PageResult<ProjectAcceptanceApplicationDO> selectPage(ProjectAcceptanceApplicationPageReqVO reqVO,
                                                                Long applicantUserId) {
        LambdaQueryWrapperX<ProjectAcceptanceApplicationDO> query = new LambdaQueryWrapperX<ProjectAcceptanceApplicationDO>()
                .eqIfPresent(ProjectAcceptanceApplicationDO::getApplicantUserId, applicantUserId)
                .likeIfPresent(ProjectAcceptanceApplicationDO::getAcceptanceNo, reqVO.getAcceptanceNo())
                .eqIfPresent(ProjectAcceptanceApplicationDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectAcceptanceApplicationDO::getProcessTaskId, reqVO.getProcessTaskId())
                .eqIfPresent(ProjectAcceptanceApplicationDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ProjectAcceptanceApplicationDO::getResult, reqVO.getResult());
        if (applicantUserId == null && (reqVO.getStatus() == null || reqVO.getStatus().isEmpty())) {
            query.last("ORDER BY CASE WHEN status IN ('"
                    + ProjectAcceptanceApplicationStatusEnum.SUBMITTED.getStatus() + "', '"
                    + ProjectAcceptanceApplicationStatusEnum.PROCESSING.getStatus()
                    + "') THEN 0 ELSE 1 END, apply_time DESC, id DESC");
        } else {
            query.orderByDesc(ProjectAcceptanceApplicationDO::getApplyTime)
                    .orderByDesc(ProjectAcceptanceApplicationDO::getId);
        }
        return selectPage(reqVO, query);
    }

}
