package cn.iocoder.yudao.module.project.controller.admin.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingActionReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReceiptCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReceiptItemReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReceiptPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReceiptRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReceiptUpdateReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingResponseAssembler;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingConsumptionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptUpdateDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;
import javax.validation.constraints.Positive;
import java.util.Collections;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - project outsourcing receipt")
@RestController
@RequestMapping("/project/outsourcing/receipt")
@Validated
public class ProjectOutsourcingReceiptController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectOutsourcingReceiptService receiptService;

    @Resource
    private ProjectOutsourcingResponseAssembler responseAssembler;

    @PostMapping("/create")
    @Operation(summary = "Create outsourcing receipt")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-receipt:create')")
    public CommonResult<Long> createReceipt(@Valid @RequestBody ProjectOutsourcingReceiptCreateReqVO request) {
        return success(receiptService.createReceipt(toCreateDTO(request), getLoginUserId()));
    }

    @PutMapping("/update")
    @Operation(summary = "Update outsourcing receipt")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-receipt:update')")
    public CommonResult<Boolean> updateReceipt(@Valid @RequestBody ProjectOutsourcingReceiptUpdateReqVO request) {
        receiptService.updateReceipt(toUpdateDTO(request), getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete outsourcing receipt")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-receipt:delete')")
    public CommonResult<Boolean> deleteReceipt(@RequestParam("id") @Positive Long id,
                                                @Valid @RequestBody ProjectOutsourcingActionReqVO request) {
        receiptService.deleteReceipt(id, toActionDTO(request), getLoginUserId());
        return success(true);
    }

    @PostMapping("/confirm")
    @Operation(summary = "Confirm outsourcing receipt")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-receipt:confirm')")
    public CommonResult<Boolean> confirmReceipt(@RequestParam("id") @Positive Long id,
                                                 @Valid @RequestBody ProjectOutsourcingActionReqVO request) {
        receiptService.confirmReceipt(id, toActionDTO(request), getLoginUserId());
        return success(true);
    }

    @PostMapping("/reverse")
    @Operation(summary = "Reverse outsourcing receipt")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-receipt:reverse')")
    public CommonResult<Boolean> reverseReceipt(@RequestParam("id") @Positive Long id,
                                                 @Valid @RequestBody ProjectOutsourcingActionReqVO request) {
        receiptService.reverseReceipt(id, toActionDTO(request), getLoginUserId());
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "Get outsourcing receipt")
    public CommonResult<ProjectOutsourcingReceiptRespVO> getReceipt(@RequestParam("id") @Positive Long id) {
        ProjectOutsourcingReceiptDO receipt = receiptService.getReceipt(id);
        if (receipt == null) {
            return success(null);
        }
        ProjectOutsourcingReceiptRespVO response = BeanUtils.toBean(receipt, ProjectOutsourcingReceiptRespVO.class);
        response.setItems(BeanUtils.toBean(receiptService.getReceiptItems(id),
                ProjectOutsourcingReceiptRespVO.Item.class));
        response.setConsumptionMappings(BeanUtils.toBean(receiptService.getReceiptConsumptionMappings(id),
                ProjectOutsourcingReceiptRespVO.ConsumptionMapping.class));
        response.setOutputCostAllocations(BeanUtils.toBean(receiptService.getReceiptOutputCostAllocations(id),
                ProjectOutsourcingReceiptRespVO.OutputCostAllocation.class));
        responseAssembler.fillReceipts(Collections.singletonList(response));
        return success(projectNameAssembler.fill(response));
    }

    @GetMapping("/page")
    @Operation(summary = "Get outsourcing receipt page")
    public CommonResult<PageResult<ProjectOutsourcingReceiptRespVO>> getReceiptPage(
            @Valid ProjectOutsourcingReceiptPageReqVO request) {
        ProjectOutsourcingReceiptPageDTO pageRequest =
                BeanUtils.toBean(request, ProjectOutsourcingReceiptPageDTO.class);
        PageResult<ProjectOutsourcingReceiptDO> page = receiptService.getReceiptPage(pageRequest);
        PageResult<ProjectOutsourcingReceiptRespVO> response = BeanUtils.toBean(page, ProjectOutsourcingReceiptRespVO.class);
        responseAssembler.fillReceipts(response.getList());
        return success(projectNameAssembler.fill(response));
    }

    private ProjectOutsourcingReceiptCreateDTO toCreateDTO(ProjectOutsourcingReceiptCreateReqVO request) {
        ProjectOutsourcingReceiptCreateDTO result =
                BeanUtils.toBean(request, ProjectOutsourcingReceiptCreateDTO.class);
        result.setItems(request.getItems().stream().map(this::toItemDTO).collect(Collectors.toList()));
        return result;
    }

    private ProjectOutsourcingReceiptUpdateDTO toUpdateDTO(ProjectOutsourcingReceiptUpdateReqVO request) {
        ProjectOutsourcingReceiptUpdateDTO result =
                BeanUtils.toBean(request, ProjectOutsourcingReceiptUpdateDTO.class);
        result.setItems(request.getItems().stream().map(this::toItemDTO).collect(Collectors.toList()));
        return result;
    }

    private ProjectOutsourcingReceiptItemDTO toItemDTO(ProjectOutsourcingReceiptItemReqVO request) {
        ProjectOutsourcingReceiptItemDTO result = BeanUtils.toBean(request, ProjectOutsourcingReceiptItemDTO.class);
        result.setConsumptions(BeanUtils.toBean(request.getConsumptions(), ProjectOutsourcingConsumptionDTO.class));
        return result;
    }

    private ProjectOutsourcingActionDTO toActionDTO(ProjectOutsourcingActionReqVO request) {
        return BeanUtils.toBean(request, ProjectOutsourcingActionDTO.class);
    }

}
