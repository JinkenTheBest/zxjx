package cn.iocoder.yudao.module.project.service.material;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectInboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectInboundRespVO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectInboundQueryMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
@Service
public class ProjectInboundQueryService {
    @Resource private ProjectInboundQueryMapper mapper;
    @Resource private ProjectResponseNameAssembler nameAssembler;
    public PageResult<ProjectInboundRespVO> page(ProjectInboundPageReqVO req) {
        if (req.getPageSize() == null || req.getPageSize() < 1 || req.getPageSize() > 200
                || req.getPageNo() == null || req.getPageNo() < 1) throw invalidParamException("请使用1至200条的有效分页参数");
        Page<ProjectInboundRespVO> page = MyBatisUtils.buildPage(req);
        // UNION count must wrap the complete union so both types contribute to the same total.
        page.setOptimizeCountSql(false);
        IPage<ProjectInboundRespVO> result = mapper.selectPage(page, req, TenantContextHolder.getRequiredTenantId());
        for (ProjectInboundRespVO row : result.getRecords()) {
            boolean company = "purchase".equals(row.getInboundType()) && row.getProjectId() == null;
            row.setOwnerType(company ? "COMPANY" : "PROJECT");
            if (company) row.setProjectName("公司采购");
        }
        return nameAssembler.fill(new PageResult<>(result.getRecords(), result.getTotal()));
    }
}
