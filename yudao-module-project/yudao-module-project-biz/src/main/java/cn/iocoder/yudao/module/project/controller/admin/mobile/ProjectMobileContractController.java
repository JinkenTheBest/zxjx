package cn.iocoder.yudao.module.project.controller.admin.mobile;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractBindReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractRespVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractTransferReqVO;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileContractUnbindReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;
import cn.iocoder.yudao.module.project.service.contract.ProjectContractBindingService;
import cn.iocoder.yudao.module.project.service.contract.ProjectContractService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Mobile - Project contracts")
@RestController
@RequestMapping("/project/mobile/contract")
@Validated
public class ProjectMobileContractController {

    @Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectContractService contractService;
    @Resource
    private ProjectContractBindingService bindingService;

    @PostMapping("/create")
    @Operation(summary = "Create contract metadata")
    @PreAuthorize("@ss.hasPermission('project:contract:create')")
    public CommonResult<Long> createContract(@Valid @RequestBody ProjectContractSaveReqVO reqVO) {
        return success(contractService.createContract(reqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "Update contract metadata")
    @PreAuthorize("@ss.hasPermission('project:contract:update')")
    public CommonResult<Boolean> updateContract(@RequestParam("id") Long id,
            @Valid @RequestBody ProjectContractSaveReqVO reqVO) {
        contractService.updateContract(id, reqVO);
        return success(true);
    }

    @PutMapping("/void")
    @Operation(summary = "Void a contract")
    @PreAuthorize("@ss.hasPermission('project:contract:void')")
    public CommonResult<Boolean> voidContract(@RequestParam("id") Long id) {
        contractService.voidContract(id, getLoginUserId());
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get contract metadata and associated order IDs")
    @Parameter(name = "id", description = "Contract ID", required = true, example = "1024")
    public CommonResult<ProjectContractRespVO> getContract(@RequestParam("id") Long id) {
        ProjectContractDO contract = contractService.validateContract(id);
        Map<Long, List<Long>> projectIds = bindingService
                .getProjectIdsByContractIds(Collections.singletonList(id));
        return success(toRespVO(contract, projectIds));
    }

    @GetMapping("/page")
    @Operation(summary = "Get contract metadata page")
    public CommonResult<PageResult<ProjectContractRespVO>> getContractPage(
            @Valid ProjectContractPageReqVO pageReqVO) {
        PageResult<ProjectContractDO> page = contractService.getContractPage(pageReqVO);
        List<Long> contractIds = page.getList().stream().map(ProjectContractDO::getId).collect(Collectors.toList());
        Map<Long, List<Long>> projectIds = bindingService.getProjectIdsByContractIds(contractIds);
        Map<Long, BigDecimal> amounts = bindingService.getProjectAmountsByContractIds(contractIds);
        PageResult<ProjectContractRespVO> response = BeanUtils.toBean(page, ProjectContractRespVO.class);
        response.getList().forEach(item -> {
            item.setProjectIds(projectIds.getOrDefault(item.getId(), Collections.emptyList()));
            item.setContractAmount(amounts.getOrDefault(item.getId(), BigDecimal.ZERO));
        });
        projectNameAssembler.fillContracts(response.getList());
        return success(response);
    }

    @PutMapping("/bind")
    @Operation(summary = "Bind an order to a contract")
    @PreAuthorize("@ss.hasPermission('project:contract:bind')")
    public CommonResult<Boolean> bindContract(@Valid @RequestBody ProjectContractBindReqVO reqVO) {
        bindingService.bind(reqVO.getContractId(), reqVO.getProjectId(), getLoginUserId());
        return success(true);
    }

    @PutMapping("/unbind")
    @Operation(summary = "Remove an order from its contract")
    @PreAuthorize("@ss.hasPermission('project:contract:unbind')")
    public CommonResult<Boolean> unbindContract(@Valid @RequestBody ProjectMobileContractUnbindReqVO reqVO) {
        bindingService.unbind(reqVO.getProjectId(), reqVO.getReason(), getLoginUserId());
        return success(true);
    }

    @PutMapping("/transfer")
    @Operation(summary = "Transfer an order to another contract")
    @PreAuthorize("@ss.hasPermission('project:contract:transfer')")
    public CommonResult<Boolean> transferContract(@Valid @RequestBody ProjectContractTransferReqVO reqVO) {
        bindingService.transfer(reqVO.getProjectId(), reqVO.getTargetContractId(), reqVO.getReason(),
                getLoginUserId());
        return success(true);
    }

    private ProjectContractRespVO toRespVO(ProjectContractDO contract, Map<Long, List<Long>> projectIds) {
        ProjectContractRespVO response = BeanUtils.toBean(contract, ProjectContractRespVO.class);
        response.setProjectIds(projectIds.getOrDefault(contract.getId(), Collections.emptyList()));
        response.setContractAmount(bindingService.getProjectAmountsByContractIds(Collections.singletonList(contract.getId()))
                .getOrDefault(contract.getId(), BigDecimal.ZERO));
        projectNameAssembler.fillContracts(Collections.singletonList(response));
        return response;
    }

}
