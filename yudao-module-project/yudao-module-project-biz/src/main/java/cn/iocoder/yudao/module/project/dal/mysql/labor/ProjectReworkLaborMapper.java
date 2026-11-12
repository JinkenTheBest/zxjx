package cn.iocoder.yudao.module.project.dal.mysql.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkLaborPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectReworkLaborDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface ProjectReworkLaborMapper extends BaseMapperX<ProjectReworkLaborDO> {
    default PageResult<ProjectReworkLaborDO> selectPage(ProjectReworkLaborPageReqVO req) {
        return selectPage(req, new LambdaQueryWrapperX<ProjectReworkLaborDO>()
                .eq(ProjectReworkLaborDO::getReworkId, req.getId()).orderByDesc(ProjectReworkLaborDO::getId));
    }
    default ProjectReworkLaborDO selectByRequestForUpdate(Long reworkId, Long operator, String requestId) {
        return selectOne(new LambdaQueryWrapperX<ProjectReworkLaborDO>()
                .eq(ProjectReworkLaborDO::getReworkId, reworkId)
                .eq(ProjectReworkLaborDO::getOperatorUserId, operator)
                .eq(ProjectReworkLaborDO::getRequestId, requestId).last("FOR UPDATE"));
    }
    default List<ProjectReworkLaborDO> selectByReworkForUpdate(Long reworkId) {
        // 现有租户SQL解析器不支持ORDER BY叠加FOR UPDATE；排序在领域服务内完成。
        return selectList(new LambdaQueryWrapperX<ProjectReworkLaborDO>()
                .eq(ProjectReworkLaborDO::getReworkId, reworkId).last("FOR UPDATE"));
    }
}
