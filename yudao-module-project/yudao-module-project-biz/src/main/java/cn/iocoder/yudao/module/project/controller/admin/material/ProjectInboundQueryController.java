package cn.iocoder.yudao.module.project.controller.admin.material;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectInboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectInboundRespVO;
import cn.iocoder.yudao.module.project.service.material.ProjectInboundQueryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import javax.annotation.Resource;
import javax.validation.Valid;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
@RestController
@RequestMapping("/project/inbound")
@Validated
public class ProjectInboundQueryController {
    @Resource private ProjectInboundQueryService service;
    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('project:product-inbound:query')")
    public CommonResult<PageResult<ProjectInboundRespVO>> page(@Valid ProjectInboundPageReqVO req) {
        return success(service.page(req));
    }
}
