package cn.iocoder.yudao.module.project.controller.admin.dispatch;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.dispatch.vo.ProjectDispatchHistoryPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.dispatch.vo.ProjectDispatchHistoryRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.dispatch.ProjectDispatchHistoryDO;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryService;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryResponseAssembler;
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

@Tag(name = "Admin - Project dispatch history")
@RestController
@RequestMapping("/project/dispatch-history")
@Validated
public class ProjectDispatchHistoryController {

    @javax.annotation.Resource
    private cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler projectNameAssembler;

    @Resource
    private ProjectDispatchHistoryService projectDispatchHistoryService;

    @Resource
    private ProjectDispatchHistoryResponseAssembler dispatchHistoryResponseAssembler;

    @GetMapping("/get")
    @Operation(summary = "Get project dispatch history detail")
    @Parameter(name = "id", description = "Dispatch history ID", required = true, example = "1024")
    public CommonResult<ProjectDispatchHistoryRespVO> getDispatchHistory(@RequestParam("id") Long id) {
        ProjectDispatchHistoryDO dispatchHistory = projectDispatchHistoryService.validateDispatchHistory(id);
        return success(dispatchHistoryResponseAssembler.fill(projectNameAssembler.fill(
                BeanUtils.toBean(dispatchHistory, ProjectDispatchHistoryRespVO.class))));
    }

    @GetMapping("/page")
    @Operation(summary = "Get project dispatch history page")
    public CommonResult<PageResult<ProjectDispatchHistoryRespVO>> getDispatchHistoryPage(
            @Valid ProjectDispatchHistoryPageReqVO pageReqVO) {
        PageResult<ProjectDispatchHistoryDO> pageResult = projectDispatchHistoryService.getDispatchHistoryPage(pageReqVO);
        return success(dispatchHistoryResponseAssembler.fill(projectNameAssembler.fill(
                BeanUtils.toBean(pageResult, ProjectDispatchHistoryRespVO.class))));
    }

}
