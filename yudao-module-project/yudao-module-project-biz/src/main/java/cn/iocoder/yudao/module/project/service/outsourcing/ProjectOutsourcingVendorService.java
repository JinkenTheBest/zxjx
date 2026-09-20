package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVendorDO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingVendorPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingVendorSaveDTO;

import javax.validation.Valid;

public interface ProjectOutsourcingVendorService {

    Long createVendor(@Valid ProjectOutsourcingVendorSaveDTO request, Long operatorUserId);

    void updateVendor(@Valid ProjectOutsourcingVendorSaveDTO request, Long operatorUserId);

    void disableVendor(Long vendorId, @Valid ProjectOutsourcingActionDTO action, Long operatorUserId);

    void deleteVendor(Long vendorId, @Valid ProjectOutsourcingActionDTO action, Long operatorUserId);

    ProjectOutsourcingVendorDO getVendor(Long vendorId);

    PageResult<ProjectOutsourcingVendorDO> getVendorPage(ProjectOutsourcingVendorPageDTO pageRequest);

}
