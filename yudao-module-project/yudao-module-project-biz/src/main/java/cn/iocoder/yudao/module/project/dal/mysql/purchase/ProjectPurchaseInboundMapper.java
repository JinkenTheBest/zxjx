package cn.iocoder.yudao.module.project.dal.mysql.purchase;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundDO;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundPageReqVO;
import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import static cn.iocoder.yudao.module.project.enums.ProjectInboundStatusEnum.CONFIRMED;
@Mapper
public interface ProjectPurchaseInboundMapper extends BaseMapperX<ProjectPurchaseInboundDO> {
    default ProjectPurchaseInboundDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectPurchaseInboundDO::getId, id);
    }
    default PageResult<ProjectPurchaseInboundDO> selectPage(ProjectPurchaseInboundPageReqVO req) {
        return selectPage(req, new LambdaQueryWrapperX<ProjectPurchaseInboundDO>()
                .likeIfPresent(ProjectPurchaseInboundDO::getInboundNo, req.getInboundNo())
                .eqIfPresent(ProjectPurchaseInboundDO::getProjectId, req.getProjectId())
                .eqIfPresent(ProjectPurchaseInboundDO::getPlanApprovalId, req.getPlanApprovalId())
                .eqIfPresent(ProjectPurchaseInboundDO::getStatus, req.getStatus())
                .apply(req.getWarehouseId() != null, "EXISTS (SELECT 1 FROM project_purchase_inbound_item wi"
                        + " WHERE wi.inbound_id = project_purchase_inbound.id"
                        + " AND wi.tenant_id = project_purchase_inbound.tenant_id"
                        + " AND wi.deleted = 0 AND wi.warehouse_id = {0})",
                        req.getWarehouseId() == null ? null : Long.valueOf(req.getWarehouseId()))
                .orderByDesc(ProjectPurchaseInboundDO::getId));
    }
    default List<ProjectPurchaseInboundDO> selectConfirmedByPlanProject(Long planId, Long projectId) {
        return selectList(confirmedByPlan(planId)
                .eq(projectId != null, ProjectPurchaseInboundDO::getProjectId, projectId)
                .isNull(projectId == null, ProjectPurchaseInboundDO::getProjectId));
    }

    default List<ProjectPurchaseInboundDO> selectConfirmedByPlanProjects(Long planId, Collection<Long> projectIds) {
        if (projectIds.isEmpty()) return Collections.emptyList();
        return selectList(confirmedByPlan(planId)
                .in(ProjectPurchaseInboundDO::getProjectId, projectIds)
                .select(ProjectPurchaseInboundDO::getId, ProjectPurchaseInboundDO::getProjectId));
    }

    static LambdaQueryWrapperX<ProjectPurchaseInboundDO> confirmedByPlan(Long planId) {
        return new LambdaQueryWrapperX<ProjectPurchaseInboundDO>()
                .eq(ProjectPurchaseInboundDO::getPlanApprovalId, planId)
                .eq(ProjectPurchaseInboundDO::getStatus, CONFIRMED.getStatus());
    }

    /** 保留实体全部原更新策略，仅对已验证公司草稿显式清空项目外键。 */
    default int updateDraft(ProjectPurchaseInboundDO doc) {
        return update(doc, new LambdaUpdateWrapper<ProjectPurchaseInboundDO>()
                .eq(ProjectPurchaseInboundDO::getId, doc.getId())
                .set(doc.getProjectId() == null, ProjectPurchaseInboundDO::getProjectId, null));
    }
}
