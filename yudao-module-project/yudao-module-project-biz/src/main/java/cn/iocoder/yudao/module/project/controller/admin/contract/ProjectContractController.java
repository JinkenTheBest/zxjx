package cn.iocoder.yudao.module.project.controller.admin.contract;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractBindReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractRespVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractTransferReqVO;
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
import javax.validation.constraints.NotBlank;
import java.util.Collections;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 项目合同")
@RestController
@RequestMapping("/project/contract")
@Validated
public class ProjectContractController {

    @Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectContractService projectContractService;
    @Resource
    private ProjectContractBindingService projectContractBindingService;

    @PostMapping("/create")
    @Operation(summary = "创建合同")
    @PreAuthorize("@ss.hasPermission('project:contract:create')")
    public CommonResult<Long> createContract(@Valid @RequestBody ProjectContractSaveReqVO createReqVO) {
        return success(projectContractService.createContract(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "修改合同")
    @PreAuthorize("@ss.hasPermission('project:contract:update')")
    public CommonResult<Boolean> updateContract(@RequestParam("id") Long id,
                                                @Valid @RequestBody ProjectContractSaveReqVO updateReqVO) {
        projectContractService.updateContract(id, updateReqVO);
        return success(true);
    }

    @PutMapping("/void")
    @Operation(summary = "作废合同")
    @PreAuthorize("@ss.hasPermission('project:contract:void')")
    public CommonResult<Boolean> voidContract(@RequestParam("id") Long id) {
        projectContractService.voidContract(id, getLoginUserId());
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获取合同详情")
    @Parameter(name = "id", description = "合同 ID", required = true)
    public CommonResult<ProjectContractRespVO> getContract(@RequestParam("id") Long id) {
        ProjectContractDO contract = projectContractService.validateContract(id);
        Map<Long, List<Long>> projectIds = projectContractBindingService
                .getProjectIdsByContractIds(Collections.singletonList(id));
        return success(toRespVO(contract, projectIds));
    }

    @GetMapping("/page")
    @Operation(summary = "获取合同分页")
    public CommonResult<PageResult<ProjectContractRespVO>> getContractPage(
            @Valid ProjectContractPageReqVO pageReqVO) {
        PageResult<ProjectContractDO> page = projectContractService.getContractPage(pageReqVO);
        List<Long> contractIds = page.getList().stream().map(ProjectContractDO::getId).collect(Collectors.toList());
        Map<Long, List<Long>> projectIds = projectContractBindingService.getProjectIdsByContractIds(contractIds);
        PageResult<ProjectContractRespVO> response = BeanUtils.toBean(page, ProjectContractRespVO.class);
        Map<Long, BigDecimal> amounts = projectContractBindingService.getProjectAmountsByContractIds(contractIds);
        response.getList().forEach(item -> item.setContractAmount(amounts.getOrDefault(item.getId(), BigDecimal.ZERO)));
        response.getList().forEach(item -> item.setProjectIds(
                projectIds.getOrDefault(item.getId(), Collections.emptyList())));
        projectNameAssembler.fillContracts(response.getList());
        return success(response);
    }

    @PutMapping("/bind")
    @Operation(summary = "归集订单到合同")
    @PreAuthorize("@ss.hasPermission('project:contract:bind')")
    public CommonResult<Boolean> bindContract(@Valid @RequestBody ProjectContractBindReqVO reqVO) {
        projectContractBindingService.bind(reqVO.getContractId(), reqVO.getProjectId(), getLoginUserId());
        return success(true);
    }

    @PutMapping("/unbind")
    @Operation(summary = "将订单移出合同")
    @PreAuthorize("@ss.hasPermission('project:contract:unbind')")
    public CommonResult<Boolean> unbindContract(@RequestParam("projectId") Long projectId,
                                                @RequestParam("reason") @NotBlank String reason) {
        projectContractBindingService.unbind(projectId, reason, getLoginUserId());
        return success(true);
    }

    @PutMapping("/transfer")
    @Operation(summary = "将订单转移到其他合同")
    @PreAuthorize("@ss.hasPermission('project:contract:transfer')")
    public CommonResult<Boolean> transferContract(@Valid @RequestBody ProjectContractTransferReqVO reqVO) {
        projectContractBindingService.transfer(reqVO.getProjectId(), reqVO.getTargetContractId(),
                reqVO.getReason(), getLoginUserId());
        return success(true);
    }

    private ProjectContractRespVO toRespVO(ProjectContractDO contract, Map<Long, List<Long>> projectIds) {
        ProjectContractRespVO response = BeanUtils.toBean(contract, ProjectContractRespVO.class);
        response.setProjectIds(projectIds.getOrDefault(contract.getId(), Collections.emptyList()));
        response.setContractAmount(projectContractBindingService
                .getProjectAmountsByContractIds(Collections.singletonList(contract.getId()))
                .getOrDefault(contract.getId(), BigDecimal.ZERO));
        projectNameAssembler.fillContracts(Collections.singletonList(response));
        return response;
    }

}
