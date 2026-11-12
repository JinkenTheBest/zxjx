package cn.iocoder.yudao.module.project.dal.mysql.project;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import org.apache.ibatis.annotations.Mapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Project base archive mapper.
 */
@Mapper
public interface ProjectBaseMapper extends BaseMapperX<ProjectBaseDO> {

    /** 仅供已经通过工序/报工归属校验的关联 ID 查询展示名称，保留租户与逻辑删除过滤。 */
    default List<ProjectBaseDO> selectNamesByAuthorizedIds(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) return Collections.emptyList();
        return DataPermissionUtils.executeIgnore(
                () -> selectList(new LambdaQueryWrapperX<ProjectBaseDO>()
                        .select(ProjectBaseDO::getId, ProjectBaseDO::getProjectName, ProjectBaseDO::getProjectCode, ProjectBaseDO::getProjectType)
                        .in(ProjectBaseDO::getId, projectIds)));
    }

    default PageResult<ProjectBaseDO> selectOptionsByAuthorizedIds(ProjectBasePageReqVO reqVO,
            Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) return new PageResult<>(Collections.emptyList(), 0L);
        return DataPermissionUtils.executeIgnore(
                () -> selectPage(reqVO, new LambdaQueryWrapperX<ProjectBaseDO>()
                        .eqIfPresent(ProjectBaseDO::getId, reqVO.getId())
                        .eqIfPresent(ProjectBaseDO::getProjectType, reqVO.getProjectType())
                        .likeIfPresent(ProjectBaseDO::getProjectCode, reqVO.getProjectCode())
                        .likeIfPresent(ProjectBaseDO::getProjectName, reqVO.getProjectName())
                        .and(StrUtil.isNotBlank(reqVO.getKeyword()), query -> query
                                .like(ProjectBaseDO::getProjectCode, reqVO.getKeyword()).or()
                                .like(ProjectBaseDO::getProjectName, reqVO.getKeyword()))
                        .orderByDesc(ProjectBaseDO::getId)
                        .in(ProjectBaseDO::getId, projectIds)
                        .select(ProjectBaseDO::getId, ProjectBaseDO::getProjectName, ProjectBaseDO::getProjectCode, ProjectBaseDO::getProjectType)));
    }

    /** 当前租户的精简项目选项，不查询客户、金额等业务字段。 */
    default PageResult<ProjectBaseDO> selectOptionPage(ProjectBasePageReqVO reqVO, Long tenantId) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectBaseDO>()
                .eq(ProjectBaseDO::getTenantId, tenantId)
                .eqIfPresent(ProjectBaseDO::getId, reqVO.getId())
                .eqIfPresent(ProjectBaseDO::getProjectType, reqVO.getProjectType())
                .likeIfPresent(ProjectBaseDO::getProjectCode, reqVO.getProjectCode())
                .likeIfPresent(ProjectBaseDO::getProjectName, reqVO.getProjectName())
                .and(StrUtil.isNotBlank(reqVO.getKeyword()), query -> query
                        .like(ProjectBaseDO::getProjectCode, reqVO.getKeyword()).or()
                        .like(ProjectBaseDO::getProjectName, reqVO.getKeyword()))
                .orderByDesc(ProjectBaseDO::getId)
                .select(ProjectBaseDO::getId, ProjectBaseDO::getProjectName, ProjectBaseDO::getProjectCode, ProjectBaseDO::getProjectType));
    }

    default PageResult<ProjectBaseDO> selectPage(ProjectBasePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectBaseDO>()
                .eqIfPresent(ProjectBaseDO::getId, reqVO.getId())
                .eqIfPresent(ProjectBaseDO::getProjectType, reqVO.getProjectType())
                .likeIfPresent(ProjectBaseDO::getProjectCode, reqVO.getProjectCode())
                .likeIfPresent(ProjectBaseDO::getProjectName, reqVO.getProjectName())
                .eqIfPresent(ProjectBaseDO::getCustomerId, reqVO.getCustomerId())
                .eqIfPresent(ProjectBaseDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ProjectBaseDO::getOwnerUserId, reqVO.getOwnerUserId())
                .eqIfPresent(ProjectBaseDO::getOwnerDeptId, reqVO.getOwnerDeptId())
                .eqIfPresent(ProjectBaseDO::getStatus, reqVO.getStatus())
                .apply(StrUtil.isNotBlank(reqVO.getCustomerName()),
                        "EXISTS (SELECT 1 FROM project_customer c WHERE c.id = project_base.customer_id"
                        + " AND c.tenant_id = project_base.tenant_id AND c.deleted = 0 AND c.customer_name LIKE {0})",
                        "%" + reqVO.getCustomerName() + "%")
                .and(StrUtil.isNotBlank(reqVO.getKeyword()), query -> query
                        .like(ProjectBaseDO::getProjectCode, reqVO.getKeyword())
                        .or()
                        .like(ProjectBaseDO::getProjectName, reqVO.getKeyword()))
                .orderByDesc(ProjectBaseDO::getId));
    }

    default PageResult<ProjectBaseDO> selectPageForQualityTrace(PageParam pageParam, String productName,
            String customerName) {
        return selectPage(pageParam, new LambdaQueryWrapperX<ProjectBaseDO>()
                .likeIfPresent(ProjectBaseDO::getProductName, productName)
                .apply(StrUtil.isNotBlank(customerName),
                        "EXISTS (SELECT 1 FROM project_customer c WHERE c.id = project_base.customer_id"
                        + " AND c.tenant_id = project_base.tenant_id AND c.deleted = 0 AND c.customer_name LIKE {0})",
                        "%" + customerName + "%")
                .orderByDesc(ProjectBaseDO::getId));
    }

    default ProjectBaseDO selectByProjectCode(String projectCode) {
        return selectOne(ProjectBaseDO::getProjectCode, projectCode);
    }

    default ProjectBaseDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectBaseDO::getId, id);
    }

    /** 申请关联只校验当前租户的未删除项目，不要求申请人是项目负责人；不用于项目编辑。 */
    default ProjectBaseDO selectByIdForApplication(Long id) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return DataPermissionUtils.executeIgnore(() -> selectOne(new LambdaQueryWrapperX<ProjectBaseDO>()
                .select(ProjectBaseDO::getId, ProjectBaseDO::getStatus,
                        ProjectBaseDO::getAcceptanceStatus, ProjectBaseDO::getProductQty, ProjectBaseDO::getProjectType)
                .eq(ProjectBaseDO::getId, id)
                .eq(ProjectBaseDO::getTenantId, tenantId)));
    }

    /** 保留原申请写入事务的项目行锁，忽略范围仅覆盖这一条关联查询。 */
    default ProjectBaseDO selectByIdForApplicationForUpdate(Long id) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        return DataPermissionUtils.executeIgnore(() -> selectOne(new LambdaQueryWrapperX<ProjectBaseDO>()
                .select(ProjectBaseDO::getId, ProjectBaseDO::getStatus,
                        ProjectBaseDO::getAcceptanceStatus, ProjectBaseDO::getProductQty, ProjectBaseDO::getProjectType)
                .eq(ProjectBaseDO::getId, id)
                .eq(ProjectBaseDO::getTenantId, tenantId)
                .last("FOR UPDATE")));
    }

    default ProjectBaseDO selectByIdForHandoverReviewForUpdate(Long id) {
        return selectByIdForProcessFlowForUpdate(id);
    }

    default ProjectBaseDO selectByIdForProcessFlowForUpdate(Long id) {
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().dataPermission(true).build(),
                () -> selectOneForUpdate(ProjectBaseDO::getId, id));
    }

    default int updateProgressForProcess(Long projectId, BigDecimal progressPercent) {
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().dataPermission(true).build(),
                () -> updateById(ProjectBaseDO.builder()
                        .id(projectId)
                        .progressPercent(progressPercent)
                        .build()));
    }

    default int updateStatusForProcessFlow(Long projectId, String status) {
        return InterceptorIgnoreHelper.execute(
                IgnoreStrategy.builder().dataPermission(true).build(),
                () -> updateById(ProjectBaseDO.builder()
                        .id(projectId)
                        .status(status)
                        .build()));
    }

    default int updateContractId(Long projectId, Long contractId) {
        return update(null, new LambdaUpdateWrapper<ProjectBaseDO>()
                .eq(ProjectBaseDO::getId, projectId)
                .set(ProjectBaseDO::getContractId, contractId));
    }

    default List<ProjectBaseDO> selectListByContractIds(Collection<Long> contractIds) {
        if (contractIds == null || contractIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ProjectBaseDO>()
                .in(ProjectBaseDO::getContractId, contractIds)
                .orderByAsc(ProjectBaseDO::getId));
    }

    default List<ProjectBaseDO> selectListForDashboardSummary() {
        return selectList(new LambdaQueryWrapperX<ProjectBaseDO>());
    }

    default List<ProjectBaseDO> selectListForDashboardProjectProgress() {
        return selectList(new LambdaQueryWrapperX<ProjectBaseDO>()
                .orderByDesc(ProjectBaseDO::getProgressPercent)
                .orderByDesc(ProjectBaseDO::getId));
    }

    default List<ProjectBaseDO> selectListForDashboardWorkHourProjects(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ProjectBaseDO>()
                .in(ProjectBaseDO::getId, projectIds));
    }

    default List<ProjectBaseDO> selectListByIds(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ProjectBaseDO>()
                .in(ProjectBaseDO::getId, projectIds)
                .orderByAsc(ProjectBaseDO::getId));
    }

    default List<ProjectBaseDO> selectListForDashboardMaterialProjects(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ProjectBaseDO>()
                .in(ProjectBaseDO::getId, projectIds));
    }

    default List<ProjectBaseDO> selectListForDashboardExpenseProjects(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ProjectBaseDO>()
                .in(ProjectBaseDO::getId, projectIds));
    }

    default List<ProjectBaseDO> selectListForDashboardOverdueProjects(LocalDate today) {
        return selectList(new LambdaQueryWrapperX<ProjectBaseDO>()
                .lt(ProjectBaseDO::getPlanFinishDate, today)
                .orderByAsc(ProjectBaseDO::getPlanFinishDate)
                .orderByAsc(ProjectBaseDO::getId));
    }

    default List<ProjectBaseDO> selectExpiredWarrantyProjects(LocalDate asOfDate) {
        return selectList(new LambdaQueryWrapperX<ProjectBaseDO>()
                .select(ProjectBaseDO::getId)
                .eq(ProjectBaseDO::getStatus, ProjectMainStatusEnum.WARRANTY.getStatus())
                .lt(ProjectBaseDO::getWarrantyEndDate, asOfDate)
                .orderByAsc(ProjectBaseDO::getId));
    }

}
