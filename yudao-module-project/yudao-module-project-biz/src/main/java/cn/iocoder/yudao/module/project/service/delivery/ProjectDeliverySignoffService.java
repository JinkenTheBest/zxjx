package cn.iocoder.yudao.module.project.service.delivery;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;

public interface ProjectDeliverySignoffService {

    Long createSignoff(Long operatorUserId, ProjectDeliverySignoffSaveReqVO createReqVO);

    void updateSignoff(Long operatorUserId, ProjectDeliverySignoffSaveReqVO updateReqVO);

    void confirmSignoff(Long operatorUserId, Long id, String reason);

    void cancelSignoff(Long operatorUserId, Long id, String reason);

    ProjectDeliverySignoffDO getDeliverySignoff(Long id);

    ProjectDeliverySignoffDO validateDeliverySignoff(Long id);

    PageResult<ProjectDeliverySignoffDO> getDeliverySignoffPage(ProjectDeliverySignoffPageReqVO pageReqVO);

}
