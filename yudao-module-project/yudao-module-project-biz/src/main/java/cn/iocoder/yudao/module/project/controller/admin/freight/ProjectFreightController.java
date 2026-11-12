package cn.iocoder.yudao.module.project.controller.admin.freight;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.project.controller.admin.freight.vo.*;
import cn.iocoder.yudao.module.project.service.freight.ProjectFreightService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.validation.Valid;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
@Tag(name = "管理后台 - 运费管理")
@RestController @RequestMapping("/project/freight") @Validated
public class ProjectFreightController {
    @Resource private ProjectFreightService service;
    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermission('project:freight:create')")
    public CommonResult<Long> create(@RequestBody ProjectFreightCreateReqVO req) {
        return success(service.create(req, SecurityFrameworkUtils.getLoginUserId(), SecurityFrameworkUtils.getLoginUserDeptId()));
    }
    @GetMapping("/get")
    @PreAuthorize("@ss.hasPermission('project:freight:query')")
    public CommonResult<ProjectFreightRespVO> get(@RequestParam("id") Long id) { return success(service.get(id)); }
    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('project:freight:query')")
    public CommonResult<PageResult<ProjectFreightRespVO>> page(@Valid ProjectFreightPageReqVO req) { return success(service.page(req)); }
}
