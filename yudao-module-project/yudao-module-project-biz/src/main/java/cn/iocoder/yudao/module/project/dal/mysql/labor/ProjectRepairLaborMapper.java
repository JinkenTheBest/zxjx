package cn.iocoder.yudao.module.project.dal.mysql.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.labor.vo.ProjectRepairLaborPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectRepairLaborDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;
import java.math.BigDecimal;

@Mapper
public interface ProjectRepairLaborMapper extends BaseMapperX<ProjectRepairLaborDO> {
    default ProjectRepairLaborDO selectByRequest(Long projectId, Long operatorUserId, String requestId) {
        return selectOne(new LambdaQueryWrapperX<ProjectRepairLaborDO>()
                .eq(ProjectRepairLaborDO::getProjectId, projectId)
                .eq(ProjectRepairLaborDO::getOperatorUserId, operatorUserId)
                .eq(ProjectRepairLaborDO::getRequestId, requestId).last("FOR UPDATE"));
    }

    default PageResult<ProjectRepairLaborDO> selectPage(ProjectRepairLaborPageReqVO req) {
        return selectPage(req, new LambdaQueryWrapperX<ProjectRepairLaborDO>()
                .eq(ProjectRepairLaborDO::getProjectId, req.getProjectId())
                .orderByDesc(ProjectRepairLaborDO::getCreateTime).orderByDesc(ProjectRepairLaborDO::getId));
    }

    default BigDecimal sumByProjectId(Long projectId) {
        ProjectRepairLaborDO aggregate = selectOne(new QueryWrapper<ProjectRepairLaborDO>()
                .select("COALESCE(SUM(COALESCE(net_amount, amount)), 0) AS amount").eq("project_id", projectId));
        return aggregate.getAmount();
    }
}
