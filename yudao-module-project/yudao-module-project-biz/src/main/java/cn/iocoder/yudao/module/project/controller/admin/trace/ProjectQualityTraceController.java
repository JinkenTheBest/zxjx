package cn.iocoder.yudao.module.project.controller.admin.trace;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.trace.vo.ProjectQualityTraceReqVO;
import cn.iocoder.yudao.module.project.controller.admin.trace.vo.ProjectQualityTraceRespVO;
import cn.iocoder.yudao.module.project.service.trace.ProjectQualityTraceService;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceQueryDTO;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceResultDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;
import java.util.List;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 项目质量追溯")
@RestController
@RequestMapping("/project/quality-trace")
@Validated
public class ProjectQualityTraceController {

    @Resource
    private ProjectQualityTraceService projectQualityTraceService;

    @PostMapping("/query")
    @Operation(summary = "查询项目质量追溯时间线",
            description = "任一查询条件定位项目后，返回该项目完整的质量与履约事实时间线")
    public CommonResult<PageResult<ProjectQualityTraceRespVO>> queryQualityTrace(
            @Valid @RequestBody ProjectQualityTraceReqVO reqVO) {
        ProjectQualityTraceQueryDTO query = ProjectQualityTraceQueryDTO.builder()
                .projectId(reqVO.getProjectId())
                .productName(reqVO.getProductName())
                .acceptanceNo(reqVO.getAcceptanceNo())
                .customerName(reqVO.getCustomerName())
                .processTaskId(reqVO.getProcessTaskId())
                .pageNo(reqVO.getPageNo())
                .pageSize(reqVO.getPageSize())
                .build();
        PageResult<ProjectQualityTraceResultDTO> page = projectQualityTraceService.queryQualityTrace(query);
        List<ProjectQualityTraceRespVO> list = page.getList().stream()
                .map(this::convert)
                .collect(Collectors.toList());
        return success(new PageResult<>(list, page.getTotal()));
    }

    private ProjectQualityTraceRespVO convert(ProjectQualityTraceResultDTO trace) {
        ProjectQualityTraceRespVO response = BeanUtils.toBean(trace, ProjectQualityTraceRespVO.class);
        response.setEvents(trace.getEvents().stream().map(event -> {
            ProjectQualityTraceRespVO.Event eventVO = BeanUtils.toBean(event, ProjectQualityTraceRespVO.Event.class);
            if (event.getItems() != null) {
                eventVO.setItems(BeanUtils.toBean(event.getItems(), ProjectQualityTraceRespVO.Item.class));
            }
            return eventVO;
        }).collect(Collectors.toList()));
        return response;
    }

}
