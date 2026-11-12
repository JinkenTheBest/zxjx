package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectNamedResponse;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.springframework.stereotype.Component;
import cn.iocoder.yudao.module.project.service.contract.ProjectContractCustomerService;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 在业务查询完成授权后批量补名称，不扩大业务记录范围，不逐条查询。 */
@Component
public class ProjectResponseNameAssembler {

    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectContractCustomerService contractCustomerService;

    public void fillContracts(List<ProjectContractRespVO> contracts) {
        if (contracts == null || contracts.isEmpty()) return;
        List<Long> ids = contracts.stream().filter(Objects::nonNull)
                .map(ProjectContractRespVO::getProjectIds).filter(Objects::nonNull)
                .flatMap(List::stream).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> names = projectBaseMapper.selectNamesByAuthorizedIds(ids).stream()
                .filter(project -> project.getProjectName() != null)
                .collect(Collectors.toMap(ProjectBaseDO::getId, ProjectBaseDO::getProjectName));
        for (ProjectContractRespVO contract : contracts) {
            if (contract == null) continue;
            Map<String, String> projectNames = new java.util.LinkedHashMap<>();
            if (contract.getProjectIds() != null) {
                for (Long id : contract.getProjectIds()) {
                    if (names.containsKey(id)) projectNames.put(String.valueOf(id), names.get(id));
                }
            }
            contract.setProjectNames(projectNames);
        }
        if (contracts.stream().filter(Objects::nonNull).anyMatch(contract -> contract.getCustomerId() != null)) {
            contractCustomerService.fillNames(contracts);
        }
    }

    public <T extends ProjectNamedResponse> T fill(T response) {
        if (response != null) fill(Collections.singletonList(response));
        return response;
    }

    public <T extends ProjectNamedResponse> PageResult<T> fill(PageResult<T> page) {
        if (page != null) fill(page.getList());
        return page;
    }

    public <T extends ProjectNamedResponse> List<T> fill(List<T> responses) {
        if (responses == null || responses.isEmpty()) return responses;
        List<Long> ids = responses.stream().filter(Objects::nonNull)
                .map(ProjectNamedResponse::getProjectId).filter(Objects::nonNull)
                .distinct().collect(Collectors.toList());
        if (ids.isEmpty()) return responses;
        Map<Long, ProjectBaseDO> projects = projectBaseMapper.selectNamesByAuthorizedIds(ids).stream()
                .collect(Collectors.toMap(ProjectBaseDO::getId, Function.identity()));
        for (T response : responses) {
            if (response == null) continue;
            ProjectBaseDO project = projects.get(response.getProjectId());
            if (project != null) response.setProjectName(project.getProjectName());
        }
        return responses;
    }
}
