package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseStatusTransitionReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;

import javax.validation.Valid;

public interface ProjectBaseService {

    Long createProject(@Valid ProjectBaseSaveReqVO createReqVO);

    void updateProject(@Valid ProjectBaseSaveReqVO updateReqVO);

    void transitionProject(Long operatorUserId, Long operatorDeptId, @Valid ProjectBaseStatusTransitionReqVO reqVO);

    void deleteProject(Long id, Long operatorUserId);

    ProjectBaseDO getProject(Long id);

    ProjectBaseDO validateProject(Long id);

    PageResult<ProjectBaseDO> getProjectPage(ProjectBasePageReqVO pageReqVO);

}
