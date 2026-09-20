package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldPermissionPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFieldPermissionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldPermissionDO;

import javax.validation.Valid;

public interface ProjectFieldPermissionService {

    Long createFieldPermission(@Valid ProjectFieldPermissionSaveReqVO createReqVO);

    void updateFieldPermission(@Valid ProjectFieldPermissionSaveReqVO updateReqVO);

    void deleteFieldPermission(Long id, Long operatorUserId, String reason);

    ProjectFieldPermissionDO getFieldPermission(Long id);

    PageResult<ProjectFieldPermissionDO> getFieldPermissionPage(ProjectFieldPermissionPageReqVO pageReqVO);

}
