package cn.iocoder.yudao.module.project.dal.mysql.plan;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanPurchaseItemDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface ProjectPlanPurchaseItemMapper extends BaseMapperX<ProjectPlanPurchaseItemDO> {
    default List<ProjectPlanPurchaseItemDO> selectListByPlanApprovalId(Long planApprovalId) {
        return selectList(new LambdaQueryWrapperX<ProjectPlanPurchaseItemDO>()
                .eq(ProjectPlanPurchaseItemDO::getPlanApprovalId, planApprovalId)
                .orderByAsc(ProjectPlanPurchaseItemDO::getId));
    }

    default int deleteByPlanApprovalId(Long planApprovalId) {
        return delete(ProjectPlanPurchaseItemDO::getPlanApprovalId, planApprovalId);
    }
}
