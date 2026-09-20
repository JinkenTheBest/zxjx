package cn.iocoder.yudao.module.project.dal.mysql.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormFieldDefPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormFieldDefDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project form field definition mapper.
 */
@Mapper
public interface ProjectFormFieldDefMapper extends BaseMapperX<ProjectFormFieldDefDO> {

    default ProjectFormFieldDefDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectFormFieldDefDO::getId, id);
    }

    default PageResult<ProjectFormFieldDefDO> selectPage(ProjectFormFieldDefPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectFormFieldDefDO>()
                .eqIfPresent(ProjectFormFieldDefDO::getFormId, reqVO.getFormId())
                .eqIfPresent(ProjectFormFieldDefDO::getGroupId, reqVO.getGroupId())
                .likeIfPresent(ProjectFormFieldDefDO::getFieldCode, reqVO.getFieldCode())
                .eqIfPresent(ProjectFormFieldDefDO::getComponentType, reqVO.getComponentType())
                .eqIfPresent(ProjectFormFieldDefDO::getRequired, reqVO.getRequired())
                .eqIfPresent(ProjectFormFieldDefDO::getReadonly, reqVO.getReadonly())
                .eqIfPresent(ProjectFormFieldDefDO::getHidden, reqVO.getHidden())
                .orderByAsc(ProjectFormFieldDefDO::getSortNo)
                .orderByDesc(ProjectFormFieldDefDO::getId));
    }

    default List<ProjectFormFieldDefDO> selectListByFormId(Long formId) {
        return selectList(new LambdaQueryWrapperX<ProjectFormFieldDefDO>()
                .eq(ProjectFormFieldDefDO::getFormId, formId)
                .orderByAsc(ProjectFormFieldDefDO::getSortNo)
                .orderByDesc(ProjectFormFieldDefDO::getId));
    }

}
