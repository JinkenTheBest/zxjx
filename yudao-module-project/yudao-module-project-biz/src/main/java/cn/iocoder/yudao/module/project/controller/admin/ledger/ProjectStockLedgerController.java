package cn.iocoder.yudao.module.project.controller.admin.ledger;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.web.core.handler.GlobalExceptionHandler;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectStockLedgerPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectStockLedgerRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.service.material.ProjectStockLedgerService;
import cn.iocoder.yudao.module.project.service.material.ProjectStockLedgerResponseAssembler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.BindException;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;

@Tag(name = "Admin - Project stock ledger")
@RestController
@RequestMapping("/project/stock-ledger")
@Validated
@Slf4j
public class ProjectStockLedgerController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectStockLedgerService projectStockLedgerService;

    @Resource
    private ProjectStockLedgerResponseAssembler responseAssembler;

    @Resource
    private GlobalExceptionHandler globalExceptionHandler;

    @GetMapping("/page")
    @Operation(summary = "Get project stock ledger page")
    public CommonResult<PageResult<ProjectStockLedgerRespVO>> getStockLedgerPage(
            @Valid ProjectStockLedgerPageReqVO pageReqVO) {
        PageResult<ProjectStockLedgerDO> pageResult = projectStockLedgerService.getStockLedgerPage(pageReqVO);
        return success(projectNameAssembler.fill(new PageResult<>(
                responseAssembler.assemble(pageResult.getList()), pageResult.getTotal())));
    }

    @ExceptionHandler(BindException.class)
    public CommonResult<?> invalidWarehouseFilter(BindException error) {
        if (error.getFieldError("warehouseId") == null) {
            return globalExceptionHandler.bindExceptionHandler(error);
        }
        log.warn("库存流水查询失败：仓库编号格式错误或超出有效范围", error);
        return CommonResult.error(BAD_REQUEST.getCode(), "库存流水查询失败：仓库编号必须为有效的正整数");
    }

}
