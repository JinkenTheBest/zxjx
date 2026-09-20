package cn.iocoder.yudao.module.project.controller.admin.quality;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptancePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceService;
import cn.iocoder.yudao.module.project.service.quality.ProjectQualityResponseAssembler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "Admin - Project acceptance")
@RestController
@RequestMapping("/project/acceptance-record")
@Validated
public class ProjectAcceptanceController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectAcceptanceService projectAcceptanceService;

    @Resource
    private ProjectQualityResponseAssembler qualityResponseAssembler;

    @GetMapping("/get")
    @Operation(summary = "Get project acceptance record")
    @Parameter(name = "id", description = "Acceptance record ID", required = true, example = "1024")
    public CommonResult<ProjectAcceptanceRespVO> getAcceptanceRecord(@RequestParam("id") Long id) {
        ProjectAcceptanceRecordDO record = projectAcceptanceService.validateAcceptanceRecord(id);
        return success(projectNameAssembler.fill(qualityResponseAssembler.fillAcceptance(
                BeanUtils.toBean(record, ProjectAcceptanceRespVO.class))));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project acceptance record page")
    public CommonResult<PageResult<ProjectAcceptanceRespVO>> getAcceptanceRecordPage(
            @Valid ProjectAcceptancePageReqVO pageReqVO) {
        PageResult<ProjectAcceptanceRecordDO> pageResult =
                projectAcceptanceService.getAcceptanceRecordPage(pageReqVO);
        return success(projectNameAssembler.fill(qualityResponseAssembler.fillAcceptance(
                BeanUtils.toBean(pageResult, ProjectAcceptanceRespVO.class))));
    }

}
