package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormDefDO;

import javax.validation.Valid;

public interface ProjectFormDefService {

    Long createFormDef(@Valid ProjectFormDefSaveReqVO createReqVO);

    void updateFormDef(@Valid ProjectFormDefSaveReqVO updateReqVO);

    void deleteFormDef(Long id, Long operatorUserId, String reason);

    ProjectFormDefDO getFormDef(Long id);

    PageResult<ProjectFormDefDO> getFormDefPage(ProjectFormDefPageReqVO pageReqVO);

}
