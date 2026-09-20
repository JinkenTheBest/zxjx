package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormFieldDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormFieldDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormFieldDefDO;

import javax.validation.Valid;

public interface ProjectFormFieldDefService {

    Long createFormFieldDef(@Valid ProjectFormFieldDefSaveReqVO createReqVO);

    void updateFormFieldDef(@Valid ProjectFormFieldDefSaveReqVO updateReqVO);

    void deleteFormFieldDef(Long id, Long operatorUserId, String reason);

    ProjectFormFieldDefDO getFormFieldDef(Long id);

    PageResult<ProjectFormFieldDefDO> getFormFieldDefPage(ProjectFormFieldDefPageReqVO pageReqVO);

}
