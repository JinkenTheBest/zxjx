package cn.iocoder.yudao.module.project.service.customer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.ProjectCustomerSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.ProjectCustomerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.customer.ProjectCustomerDO;
import java.util.List;

public interface ProjectCustomerService {
    Long createCustomer(ProjectCustomerSaveReqVO reqVO);
    void updateCustomer(ProjectCustomerSaveReqVO reqVO);
    ProjectCustomerDO getCustomer(Long id);
    PageResult<ProjectCustomerDO> getCustomerPage(ProjectCustomerPageReqVO reqVO);
    List<ProjectCustomerDO> getCustomerSimpleList();
}
