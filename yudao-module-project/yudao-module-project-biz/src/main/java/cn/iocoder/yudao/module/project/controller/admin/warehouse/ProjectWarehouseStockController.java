package cn.iocoder.yudao.module.project.controller.admin.warehouse;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseBatchPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseBatchRespVO;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseStockPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseStockRespVO;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseBatchQueryService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseStockQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import javax.validation.constraints.Positive;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;

@Tag(name = "管理后台 - 仓库库存查询")
@RestController
@RequestMapping("/project/warehouse")
@Validated
@Slf4j
public class ProjectWarehouseStockController {
    @Resource private ProjectWarehouseStockQueryService stockQueryService;
    @Resource private ProjectWarehouseBatchQueryService batchQueryService;

    @GetMapping("/stock")
    @Operation(summary = "查询所选仓库的物料库存")
    @PreAuthorize("@ss.hasAnyPermissions('project:warehouse:query', 'project:material:query', "
            + "'project:product-inbound:create', 'project:product-inbound:update', "
            + "'project:material-requisition:create', 'project:material-requisition:update', "
            + "'project:product-outbound:create', 'project:product-outbound:update')")
    public CommonResult<ProjectWarehouseStockRespVO> getStock(
            @RequestParam("warehouseId") @Positive(message = "仓库库存查询失败：仓库编号必须大于零") Long warehouseId,
            @RequestParam("materialId") @Positive(message = "仓库库存查询失败：物料编号必须大于零") Long materialId,
            @RequestParam(name = "requisition", defaultValue = "false") boolean requisition) {
        return success(requisition ? stockQueryService.getRequisitionStock(warehouseId, materialId)
                : stockQueryService.getStock(warehouseId, materialId));
    }

    @GetMapping("/stock-page")
    @Operation(summary = "分页查询本仓库存")
    @PreAuthorize("@ss.hasAnyPermissions('project:warehouse:query', 'project:material:query', "
            + "'project:product-inbound:create', 'project:product-inbound:update', "
            + "'project:material-requisition:create', 'project:material-requisition:update', "
            + "'project:product-outbound:create', 'project:product-outbound:update')")
    public CommonResult<PageResult<ProjectWarehouseStockRespVO>> getStockPage(@Valid ProjectWarehouseStockPageReqVO pageReqVO) {
        return success(stockQueryService.getStockPage(pageReqVO));
    }

    @GetMapping("/batch-page")
    @Operation(summary = "分页查询本仓物料批次")
    @PreAuthorize("@ss.hasAnyPermissions('project:warehouse:query', 'project:material:query', "
            + "'project:product-inbound:create', 'project:product-inbound:update', "
            + "'project:material-requisition:create', 'project:material-requisition:update', "
            + "'project:product-outbound:create', 'project:product-outbound:update')")
    public CommonResult<PageResult<ProjectWarehouseBatchRespVO>> getBatchPage(@Valid ProjectWarehouseBatchPageReqVO pageReqVO) {
        return success(batchQueryService.getBatchPage(pageReqVO));
    }

    @GetMapping("/batch-detail")
    @Operation(summary = "查询本仓批次详情")
    @PreAuthorize("@ss.hasAnyPermissions('project:warehouse:query', 'project:material:query', "
            + "'project:product-inbound:create', 'project:product-inbound:update', "
            + "'project:material-requisition:create', 'project:material-requisition:update', "
            + "'project:product-outbound:create', 'project:product-outbound:update')")
    public CommonResult<ProjectWarehouseBatchRespVO.Detail> getBatchDetail(
            @RequestParam("warehouseId") String warehouseId, @RequestParam("batchId") String batchId) {
        return success(batchQueryService.getBatchDetail(warehouseId, batchId));
    }

    @ExceptionHandler(BindException.class)
    public CommonResult<?> invalidStockPageParameter(BindException error, HttpServletRequest request) {
        if (isBatchQuery(request)) {
            log.warn("仓库批次查询失败：仓库编号、物料编号或分页参数不正确", error);
            return CommonResult.error(BAD_REQUEST.getCode(), "仓库批次查询失败：请检查仓库编号、物料编号和分页参数，页码须为正整数，每页条数须为1至200");
        }
        log.warn("仓库库存查询失败：仓库编号或分页参数不正确", error);
        return CommonResult.error(BAD_REQUEST.getCode(), "仓库库存查询失败：请检查仓库编号和分页参数，页码须为正整数，每页条数须为1至200");
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class})
    public CommonResult<?> invalidStockParameter(Exception error, HttpServletRequest request) {
        if (isBatchQuery(request)) {
            log.warn("仓库批次查询失败：仓库编号或批次编号缺失、格式错误或超出有效范围", error);
            return CommonResult.error(BAD_REQUEST.getCode(), "仓库批次查询失败：请提供有效的仓库编号和批次编号（正整数）");
        }
        log.warn("仓库库存查询失败：仓库编号或物料编号缺失、格式错误或超出有效范围", error);
        return CommonResult.error(BAD_REQUEST.getCode(), "仓库库存查询失败：请提供有效的仓库编号和物料编号（正整数）");
    }

    private boolean isBatchQuery(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.endsWith("/project/warehouse/batch-page") || path.endsWith("/project/warehouse/batch-detail");
    }
}
