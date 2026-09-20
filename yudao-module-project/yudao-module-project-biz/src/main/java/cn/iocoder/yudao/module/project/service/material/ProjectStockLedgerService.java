package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectStockLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;

public interface ProjectStockLedgerService {

    PageResult<ProjectStockLedgerDO> getStockLedgerPage(ProjectStockLedgerPageReqVO pageReqVO);

}
