package cn.iocoder.yudao.module.project.controller.admin.operationlog;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogResponseAssembler;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 项目操作日志")
@RestController
@RequestMapping("/project/operation-log")
@Validated
public class ProjectOperationLogController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectOperationLogService service;

    @Resource
    private ProjectOperationLogResponseAssembler responseAssembler;

    @GetMapping("/page")
    @Operation(summary = "获得项目操作日志分页")
    public CommonResult<PageResult<ProjectOperationLogRespVO>> getOperationLogPage(
            @Valid ProjectOperationLogPageReqVO pageReqVO) {
        PageResult<ProjectOperationLogDO> pageResult = service.getOperationLogPage(pageReqVO);
        return success(projectNameAssembler.fill(responseAssembler.assemble(pageResult)));
    }

    @GetMapping("/project-page")
    @Operation(summary = "获得项目操作轨迹分页")
    public CommonResult<PageResult<ProjectOperationLogRespVO>> getProjectOperationLogPage(
            @RequestParam("projectId") Long projectId, @Valid PageParam pageParam) {
        PageResult<ProjectOperationLogDO> pageResult = service.getProjectOperationLogPage(projectId, pageParam);
        return success(projectNameAssembler.fill(responseAssembler.assemble(pageResult)));
    }

    @GetMapping("/contract-page")
    @Operation(summary = "获得合同操作轨迹分页")
    public CommonResult<PageResult<ProjectOperationLogRespVO>> getContractOperationLogPage(
            @RequestParam("contractId") Long contractId, @Valid PageParam pageParam) {
        PageResult<ProjectOperationLogDO> pageResult = service.getContractOperationLogPage(contractId, pageParam);
        return success(projectNameAssembler.fill(responseAssembler.assemble(pageResult)));
    }
}
