package cn.iocoder.yudao.module.project.service.warranty;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyActionReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.warranty.ProjectWarrantyDO;

public interface ProjectWarrantyService {

    Long createWarranty(Long operatorUserId, ProjectWarrantyCreateReqVO reqVO);

    ProjectWarrantyDO getWarranty(Long id);

    PageResult<ProjectWarrantyDO> getWarrantyPage(ProjectWarrantyPageReqVO pageReqVO);

    void openCase(Long operatorUserId, ProjectWarrantyActionReqVO reqVO);

    void startHandling(Long operatorUserId, ProjectWarrantyActionReqVO reqVO);

    void resolve(Long operatorUserId, ProjectWarrantyActionReqVO reqVO);

    void close(Long operatorUserId, ProjectWarrantyActionReqVO reqVO);
}
