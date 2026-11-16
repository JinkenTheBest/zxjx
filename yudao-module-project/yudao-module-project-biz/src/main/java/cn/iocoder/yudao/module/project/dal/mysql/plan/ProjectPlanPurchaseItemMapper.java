package cn.iocoder.yudao.module.project.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanPurchaseItemDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.Collection;
import java.util.List;

@Mapper
public interface ProjectPlanPurchaseItemMapper extends BaseMapperX<ProjectPlanPurchaseItemDO> {
    /** 在申请锁内进行当前读，避免 RR 事务读取锁前的旧定价快照。 */
    default List<ProjectPlanPurchaseItemDO> selectListByPlanApprovalIdForUpdate(Long planApprovalId) {
        List<ProjectPlanPurchaseItemDO> items = selectList(new LambdaQueryWrapperX<ProjectPlanPurchaseItemDO>()
                .eq(ProjectPlanPurchaseItemDO::getPlanApprovalId, planApprovalId)
                .last("FOR UPDATE"));
        // 租户SQL解析器会将 FOR UPDATE 错排到 ORDER BY 前；锁后排序保留稳定行号。
        items.sort(java.util.Comparator.comparing(ProjectPlanPurchaseItemDO::getId));
        return items;
    }

    default List<ProjectPlanPurchaseItemDO> selectListByPlanApprovalId(Long planApprovalId) {
        return selectList(new LambdaQueryWrapperX<ProjectPlanPurchaseItemDO>()
                .eq(ProjectPlanPurchaseItemDO::getPlanApprovalId, planApprovalId)
                .orderByAsc(ProjectPlanPurchaseItemDO::getId));
    }

    default List<ProjectPlanPurchaseItemDO> selectOwnershipByPlanIds(Collection<Long> planIds) {
        return selectList(new LambdaQueryWrapperX<ProjectPlanPurchaseItemDO>()
                .select(ProjectPlanPurchaseItemDO::getPlanApprovalId, ProjectPlanPurchaseItemDO::getOwnerType,
                        ProjectPlanPurchaseItemDO::getProjectId)
                .in(ProjectPlanPurchaseItemDO::getPlanApprovalId, planIds)
                .groupBy(ProjectPlanPurchaseItemDO::getPlanApprovalId, ProjectPlanPurchaseItemDO::getOwnerType,
                        ProjectPlanPurchaseItemDO::getProjectId));
    }

    default int deleteByPlanApprovalId(Long planApprovalId) {
        return delete(ProjectPlanPurchaseItemDO::getPlanApprovalId, planApprovalId);
    }
}
