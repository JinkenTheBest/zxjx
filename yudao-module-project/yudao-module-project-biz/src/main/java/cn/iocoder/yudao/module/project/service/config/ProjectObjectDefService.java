package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectObjectDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectObjectDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO;

import javax.validation.Valid;

public interface ProjectObjectDefService {

    Long createObjectDef(@Valid ProjectObjectDefSaveReqVO createReqVO);

    void updateObjectDef(@Valid ProjectObjectDefSaveReqVO updateReqVO);

    void deleteObjectDef(Long id, Long operatorUserId, String reason);

    ProjectObjectDefDO getObjectDef(Long id);

    PageResult<ProjectObjectDefDO> getObjectDefPage(ProjectObjectDefPageReqVO pageReqVO);

}
