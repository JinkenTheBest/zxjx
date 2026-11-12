package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 外协产品取有权项目，名称允许为空；不依赖仓库物料。 */
@Service
@Slf4j
public class ProjectOutsourcingProjectProductService {
    @Resource
    private ProjectBaseMapper projectMapper;

    public ProjectBaseDO getProjectProduct(Long projectId) {
        ProjectBaseDO project = projectMapper.selectById(projectId);
        if (project == null) {
            log.warn("外协项目产品读取失败：项目不存在或无权访问，项目编号={}", projectId);
            throw invalidParamException("外协项目产品读取失败：项目不存在或无权访问");
        }
        return project;
    }

    public void snapshot(ProjectOutsourcingOrderDO order) {
        ProjectBaseDO project = getProjectProduct(order.getProjectId());
        order.setProductNameSnapshot(project.getProductName());
        order.setProductQtySnapshot(project.getProductQty());
        order.setProductUnitSnapshot(project.getProductUnit());
    }
}
