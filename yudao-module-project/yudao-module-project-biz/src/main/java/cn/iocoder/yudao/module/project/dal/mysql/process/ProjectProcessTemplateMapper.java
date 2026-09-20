package cn.iocoder.yudao.module.project.dal.mysql.process;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplatePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * Project process template mapper.
 */
@Mapper
public interface ProjectProcessTemplateMapper extends BaseMapperX<ProjectProcessTemplateDO> {

    default ProjectProcessTemplateDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectProcessTemplateDO::getId, id);
    }

    default PageResult<ProjectProcessTemplateDO> selectPage(ProjectProcessTemplatePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectProcessTemplateDO>()
                .likeIfPresent(ProjectProcessTemplateDO::getTemplateCode, reqVO.getTemplateCode())
                .likeIfPresent(ProjectProcessTemplateDO::getTemplateName, reqVO.getTemplateName())
                .eqIfPresent(ProjectProcessTemplateDO::getEnabled, reqVO.getEnabled())
                .orderByDesc(ProjectProcessTemplateDO::getId));
    }

    default ProjectProcessTemplateDO selectByTemplateCode(String templateCode) {
        return selectOne(ProjectProcessTemplateDO::getTemplateCode, templateCode);
    }

}
