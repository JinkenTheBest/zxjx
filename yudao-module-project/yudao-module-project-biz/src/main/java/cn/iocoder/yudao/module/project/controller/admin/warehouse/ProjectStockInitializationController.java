package cn.iocoder.yudao.module.project.controller.admin.warehouse;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectStockInitializationReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectStockInitializationRespVO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockInitializationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.validation.Valid;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 首次库存初始化")
@RestController
@RequestMapping("/project/stock-initialization")
public class ProjectStockInitializationController {
    @Resource private ProjectStockInitializationService initializationService;

    @PostMapping("/confirm")
    @Operation(summary = "确认首次库存数量与单价")
    @PreAuthorize("@ss.hasPermission('project:stock-initialization:create')")
    public CommonResult<ProjectStockInitializationRespVO> confirm(@Valid @RequestBody ProjectStockInitializationReqVO request) {
        return success(initializationService.confirm(request));
    }
}
