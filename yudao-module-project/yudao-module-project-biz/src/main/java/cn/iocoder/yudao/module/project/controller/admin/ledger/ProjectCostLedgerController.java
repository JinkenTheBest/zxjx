package cn.iocoder.yudao.module.project.controller.admin.ledger;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerResponseAssembler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "Admin - Project cost ledger")
@RestController
@RequestMapping("/project/cost-ledger")
@Validated
public class ProjectCostLedgerController {

    @Resource
    private ProjectCostLedgerService projectCostLedgerService;

    @Resource
    private ProjectCostLedgerResponseAssembler responseAssembler;

    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('project:cost-ledger:query')")
    @Operation(summary = "Get project cost ledger page")
    public CommonResult<PageResult<ProjectCostLedgerRespVO>> getCostLedgerPage(
            @Valid ProjectCostLedgerPageReqVO pageReqVO) {
        PageResult<ProjectCostLedgerDO> pageResult = projectCostLedgerService.getCostLedgerPage(pageReqVO);
        return success(new PageResult<>(responseAssembler.assemble(pageResult.getList()), pageResult.getTotal()));
    }

}
