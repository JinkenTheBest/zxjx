package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormGroupDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormGroupDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormGroupDefDO;

import javax.validation.Valid;

public interface ProjectFormGroupDefService {

    Long createFormGroupDef(@Valid ProjectFormGroupDefSaveReqVO createReqVO);

    void updateFormGroupDef(@Valid ProjectFormGroupDefSaveReqVO updateReqVO);

    void deleteFormGroupDef(Long id, Long operatorUserId, String reason);

    ProjectFormGroupDefDO getFormGroupDef(Long id);

    PageResult<ProjectFormGroupDefDO> getFormGroupDefPage(ProjectFormGroupDefPageReqVO pageReqVO);

}
