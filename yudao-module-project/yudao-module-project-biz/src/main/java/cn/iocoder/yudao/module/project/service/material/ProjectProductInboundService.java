package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;

import javax.validation.Valid;
import java.util.List;

public interface ProjectProductInboundService {

    Long createProductInbound(@Valid ProjectProductInboundSaveReqVO createReqVO);

    void updateProductInbound(@Valid ProjectProductInboundSaveReqVO updateReqVO);

    void deleteProductInbound(Long id, Long operatorUserId);

    void confirmProductInbound(Long id, Long operatorUserId);

    void reverseProductInbound(Long id, Long operatorUserId, String reason);

    ProjectProductInboundDO getProductInbound(Long id);

    ProjectProductInboundDO validateProductInbound(Long id);

    List<ProjectProductInboundItemDO> getProductInboundItemList(Long inboundId);

    PageResult<ProjectProductInboundDO> getProductInboundPage(ProjectProductInboundPageReqVO pageReqVO);

}
