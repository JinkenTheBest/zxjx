package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectStockLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;

@Service
@Validated
public class ProjectStockLedgerServiceImpl implements ProjectStockLedgerService {

    @Resource
    private ProjectStockLedgerMapper projectStockLedgerMapper;

    @Override
    public PageResult<ProjectStockLedgerDO> getStockLedgerPage(ProjectStockLedgerPageReqVO pageReqVO) {
        return projectStockLedgerMapper.selectPage(pageReqVO);
    }

}
