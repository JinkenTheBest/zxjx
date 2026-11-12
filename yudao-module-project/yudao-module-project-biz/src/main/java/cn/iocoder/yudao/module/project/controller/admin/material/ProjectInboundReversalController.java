package cn.iocoder.yudao.module.project.controller.admin.material;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.*;
import cn.iocoder.yudao.module.project.service.material.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.validation.Valid;
import java.util.List;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 入库数量冲销审批")
@RestController
@RequestMapping("/project/inbound-reversal")
@Validated
public class ProjectInboundReversalController {
    @Resource private ProjectInboundReversalService reversalService;
    @Resource private ProjectInboundReversalQueryService queryService;

    @PostMapping("/submit")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:update')")
    public CommonResult<String> submit(@Valid @RequestBody ProjectInboundReversalSubmitReqVO request) {
        return success(String.valueOf(reversalService.submit(
                BeanUtils.toBean(request, ProjectInboundReversalSubmitReqDTO.class), getLoginUserId())));
    }

    @GetMapping("/history")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:query')")
    public CommonResult<List<ProjectInboundReversalRespVO>> history(@RequestParam("sourceType") String sourceType,
            @RequestParam("sourceDocumentId") Long sourceDocumentId, @RequestParam("warehouseId") Long warehouseId) {
        return success(queryService.getHistory(sourceType, sourceDocumentId, warehouseId));
    }

    @GetMapping("/get")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:query')")
    public CommonResult<ProjectInboundReversalDetailRespVO> get(@RequestParam("id") Long id,
            @RequestParam("warehouseId") Long warehouseId) {
        return success(queryService.get(id, warehouseId));
    }
}
