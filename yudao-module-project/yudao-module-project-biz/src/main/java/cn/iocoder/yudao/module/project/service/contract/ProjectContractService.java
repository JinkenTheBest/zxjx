package cn.iocoder.yudao.module.project.service.contract;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;

public interface ProjectContractService {

    Long createContract(ProjectContractSaveReqVO createReqVO);

    void updateContract(Long id, ProjectContractSaveReqVO updateReqVO);

    void voidContract(Long id, Long operatorUserId);

    ProjectContractDO validateContract(Long id);

    PageResult<ProjectContractDO> getContractPage(ProjectContractPageReqVO pageReqVO);

}
