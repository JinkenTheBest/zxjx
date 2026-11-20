package cn.iocoder.yudao.module.project.controller.admin.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingActionReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingIssueCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingIssuePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingIssueRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingIssueUpdateReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssueService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingResponseAssembler;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueDetailDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueItemDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssuePageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueUpdateDTO;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "Admin - project outsourcing issue")
@RestController
@RequestMapping("/project/outsourcing/issue")
@Validated
public class ProjectOutsourcingIssueController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectOutsourcingIssueService issueService;

    @Resource
    private ProjectOutsourcingResponseAssembler responseAssembler;

    @PostMapping("/create")
    @Operation(summary = "Create outsourcing issue")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-issue:create')")
    public CommonResult<Long> createIssue(@Valid @RequestBody ProjectOutsourcingIssueCreateReqVO request) {
        return success(issueService.createIssue(toCreateDTO(request), getLoginUserId()));
    }

    @PutMapping("/update")
    @Operation(summary = "Update outsourcing issue")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-issue:update')")
    public CommonResult<Boolean> updateIssue(@Valid @RequestBody ProjectOutsourcingIssueUpdateReqVO request) {
        issueService.updateIssue(toUpdateDTO(request), getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "Delete outsourcing issue")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-issue:delete')")
    public CommonResult<Boolean> deleteIssue(@RequestParam("id") @Positive Long id,
                                              @Valid @RequestBody ProjectOutsourcingActionReqVO request) {
        issueService.deleteIssue(id, toActionDTO(request), getLoginUserId());
        return success(true);
    }

    @PostMapping("/confirm")
    @Operation(summary = "Confirm outsourcing issue")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-issue:confirm')")
    public CommonResult<Boolean> confirmIssue(@RequestParam("id") @Positive Long id,
                                               @Valid @RequestBody ProjectOutsourcingActionReqVO request) {
        issueService.confirmIssue(id, toActionDTO(request), getLoginUserId());
        return success(true);
    }

    @PostMapping("/reverse")
    @Operation(summary = "Reverse outsourcing issue")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-issue:reverse')")
    public CommonResult<Boolean> reverseIssue(@RequestParam("id") @Positive Long id,
                                               @Valid @RequestBody ProjectOutsourcingActionReqVO request) {
        issueService.reverseIssue(id, toActionDTO(request), getLoginUserId());
        return success(true);
    }

    @GetMapping("/fractional-order-items")
    @Operation(summary = "读取有历史小数发料依据的订单明细")
    @PreAuthorize("@ss.hasPermission('project:outsourcing-order:query') and "
            + "@ss.hasAnyPermissions('project:outsourcing-issue:create', 'project:outsourcing-issue:update')")
    public CommonResult<List<String>> getFractionalOrderItemIds(@RequestParam("orderId") @Positive Long orderId) {
        return success(issueService.getFractionalOrderItemIds(orderId));
    }

    @GetMapping("/get")
    @Operation(summary = "Get outsourcing issue")
    public CommonResult<ProjectOutsourcingIssueRespVO> getIssue(@RequestParam("id") @Positive Long id) {
        ProjectOutsourcingIssueDetailDTO detail = issueService.getIssueDetail(id);
        if (detail == null) {
            return success(null);
        }
        ProjectOutsourcingIssueRespVO response = BeanUtils.toBean(
                detail.getIssue(), ProjectOutsourcingIssueRespVO.class);
        List<ProjectOutsourcingIssueRespVO.Item> items = new ArrayList<>(detail.getItems().size());
        for (ProjectOutsourcingIssueDetailDTO.Item detailItem : detail.getItems()) {
            ProjectOutsourcingIssueRespVO.Item item = BeanUtils.toBean(
                    detailItem.getItem(), ProjectOutsourcingIssueRespVO.Item.class);
            item.setPlannedQuantity(detailItem.getPlannedQuantity());
            item.setCancelledQuantity(detailItem.getCancelledQuantity());
            item.setConfirmedNetQuantity(detailItem.getConfirmedNetQuantity());
            item.setRemainingIssueQuantity(detailItem.getRemainingIssueQuantity());
            items.add(item);
        }
        response.setItems(items);
        responseAssembler.fillIssues(Collections.singletonList(response));
        return success(projectNameAssembler.fill(response));
    }

    @GetMapping("/page")
    @Operation(summary = "Get outsourcing issue page")
    public CommonResult<PageResult<ProjectOutsourcingIssueRespVO>> getIssuePage(
            @Valid ProjectOutsourcingIssuePageReqVO request) {
        ProjectOutsourcingIssuePageDTO pageRequest = BeanUtils.toBean(request, ProjectOutsourcingIssuePageDTO.class);
        PageResult<ProjectOutsourcingIssueDO> page = issueService.getIssuePage(pageRequest);
        PageResult<ProjectOutsourcingIssueRespVO> response = BeanUtils.toBean(page, ProjectOutsourcingIssueRespVO.class);
        responseAssembler.fillIssues(response.getList());
        return success(projectNameAssembler.fill(response));
    }

    private ProjectOutsourcingIssueCreateDTO toCreateDTO(ProjectOutsourcingIssueCreateReqVO request) {
        ProjectOutsourcingIssueCreateDTO result = BeanUtils.toBean(request, ProjectOutsourcingIssueCreateDTO.class);
        result.setItems(BeanUtils.toBean(request.getItems(), ProjectOutsourcingIssueItemDTO.class));
        return result;
    }

    private ProjectOutsourcingIssueUpdateDTO toUpdateDTO(ProjectOutsourcingIssueUpdateReqVO request) {
        ProjectOutsourcingIssueUpdateDTO result = BeanUtils.toBean(request, ProjectOutsourcingIssueUpdateDTO.class);
        result.setItems(BeanUtils.toBean(request.getItems(), ProjectOutsourcingIssueItemDTO.class));
        return result;
    }

    private ProjectOutsourcingActionDTO toActionDTO(ProjectOutsourcingActionReqVO request) {
        return BeanUtils.toBean(request, ProjectOutsourcingActionDTO.class);
    }

}
