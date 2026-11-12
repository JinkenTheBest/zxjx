package cn.iocoder.yudao.module.project.service.freight;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.freight.vo.*;
public interface ProjectFreightService {
    Long create(ProjectFreightCreateReqVO req, Long userId, Long deptId);
    ProjectFreightRespVO get(Long id);
    PageResult<ProjectFreightRespVO> page(ProjectFreightPageReqVO req);
}
