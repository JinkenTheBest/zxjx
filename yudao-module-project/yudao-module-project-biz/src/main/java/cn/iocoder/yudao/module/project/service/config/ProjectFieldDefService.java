package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO;

import javax.validation.Valid;

public interface ProjectFieldDefService {

    Long createFieldDef(@Valid ProjectFieldDefSaveReqVO createReqVO);

    void updateFieldDef(@Valid ProjectFieldDefSaveReqVO updateReqVO);

    void deleteFieldDef(Long id, Long operatorUserId, String reason);

    ProjectFieldDefDO getFieldDef(Long id);

    PageResult<ProjectFieldDefDO> getFieldDefPage(ProjectFieldDefPageReqVO pageReqVO);

}
