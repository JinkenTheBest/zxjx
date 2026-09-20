package cn.iocoder.yudao.module.project.dal.mysql.purchase;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundDO;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundPageReqVO;
import org.apache.ibatis.annotations.Mapper;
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
                .orderByDesc(ProjectPurchaseInboundDO::getId));
    }
    default List<ProjectPurchaseInboundDO> selectConfirmedByPlanProject(Long planId, Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectPurchaseInboundDO>()
                .eq(ProjectPurchaseInboundDO::getPlanApprovalId, planId)
                .eq(ProjectPurchaseInboundDO::getProjectId, projectId)
                .eq(ProjectPurchaseInboundDO::getStatus, CONFIRMED.getStatus()));
    }
}
