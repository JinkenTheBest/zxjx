package cn.iocoder.yudao.module.project.dal.mysql.freight;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.freight.vo.ProjectFreightPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.freight.ProjectFreightDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.Set;
import java.util.stream.Collectors;
@Mapper
public interface ProjectFreightMapper extends BaseMapperX<ProjectFreightDO> {
    default ProjectFreightDO selectByRequest(Long userId, String requestId) {
        return selectOne(new LambdaQueryWrapperX<ProjectFreightDO>()
                .eq(ProjectFreightDO::getOperatorUserId, userId).eq(ProjectFreightDO::getRequestId, requestId));
    }
    default PageResult<ProjectFreightDO> selectVisiblePage(ProjectFreightPageReqVO req, Set<Long> visibleProjects) {
        if (visibleProjects.isEmpty()) return PageResult.empty();
        // 仅使用经过项目权限查询的 Long 主键拼接，用户字符串不进入 SQL。
        String ids = visibleProjects.stream().sorted().map(String::valueOf).collect(Collectors.joining(","));
        LambdaQueryWrapperX<ProjectFreightDO> query = new LambdaQueryWrapperX<>();
        query.inSql(ProjectFreightDO::getId, "SELECT freight_id FROM project_freight_allocation WHERE deleted=0 "
                        + "GROUP BY freight_id HAVING SUM(project_id NOT IN (" + ids + "))=0");
        query.eqIfPresent(ProjectFreightDO::getDirection, req.getDirection())
                .geIfPresent(ProjectFreightDO::getOccurDate, req.getStartDate())
                .leIfPresent(ProjectFreightDO::getOccurDate, req.getEndDate())
                .orderByDesc(ProjectFreightDO::getOccurDate).orderByDesc(ProjectFreightDO::getId);
        if (req.getProjectId() != null) query.inSql(ProjectFreightDO::getId,
                "SELECT freight_id FROM project_freight_allocation WHERE deleted=0 AND project_id=" + req.getProjectId());
        return selectPage(req, query);
    }
}
