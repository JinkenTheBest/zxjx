package cn.iocoder.yudao.module.project.service.receipt;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.springframework.stereotype.Component;
import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 仅补已授权回款的项目显示字段，不改变回款查询权限和业务关联。 */
@Component
public class ProjectReceiptResponseAssembler {
    @Resource
    private ProjectBaseMapper projectBaseMapper;

    public ProjectReceiptRecordRespVO fill(ProjectReceiptRecordRespVO response) {
        if (response != null) fill(Collections.singletonList(response));
        return response;
    }

    public PageResult<ProjectReceiptRecordRespVO> fill(PageResult<ProjectReceiptRecordRespVO> page) {
        if (page != null) fill(page.getList());
        return page;
    }

    private void fill(List<ProjectReceiptRecordRespVO> responses) {
        if (responses == null || responses.isEmpty()) return;
        List<Long> ids = responses.stream().filter(Objects::nonNull).map(ProjectReceiptRecordRespVO::getProjectId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (ids.isEmpty()) return;
        Map<Long, ProjectBaseDO> projects = projectBaseMapper.selectNamesByAuthorizedIds(ids).stream()
                .collect(Collectors.toMap(ProjectBaseDO::getId, Function.identity()));
        for (ProjectReceiptRecordRespVO response : responses) {
            if (response == null) continue;
            ProjectBaseDO project = projects.get(response.getProjectId());
            if (project != null) response.setProjectName(project.getProjectName()).setProjectCode(project.getProjectCode());
        }
    }
}
