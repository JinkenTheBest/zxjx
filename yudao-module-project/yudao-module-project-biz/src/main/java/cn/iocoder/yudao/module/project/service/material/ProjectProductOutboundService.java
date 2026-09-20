package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundItemDO;

import javax.validation.Valid;
import java.util.List;

public interface ProjectProductOutboundService {

    Long createProductOutbound(@Valid ProjectProductOutboundSaveReqVO createReqVO);

    void updateProductOutbound(@Valid ProjectProductOutboundSaveReqVO updateReqVO);

    void deleteProductOutbound(Long id, Long operatorUserId);

    void confirmProductOutbound(Long id, Long operatorUserId);

    void reverseProductOutbound(Long id, Long operatorUserId, String reason);

    ProjectProductOutboundDO getProductOutbound(Long id);

    ProjectProductOutboundDO validateProductOutbound(Long id);

    List<ProjectProductOutboundItemDO> getProductOutboundItemList(Long outboundId);

    PageResult<ProjectProductOutboundDO> getProductOutboundPage(ProjectProductOutboundPageReqVO pageReqVO);

}
