package cn.iocoder.yudao.module.project.service.cost;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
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

/** 只补齐已授权成本流水关联的项目名称，不扩大流水查询范围。 */
@Component
public class ProjectCostLedgerResponseAssembler {

    @Resource
    private ProjectBaseMapper projectBaseMapper;

    @Resource
    private ProjectCostSourceNameQuery sourceNameQuery;

    public List<ProjectCostLedgerRespVO> assemble(List<ProjectCostLedgerDO> ledgers) {
        if (ledgers.isEmpty()) return Collections.emptyList();
        List<Long> ids = ledgers.stream().map(ProjectCostLedgerDO::getProjectId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, ProjectBaseDO> projects = ids.isEmpty() ? Collections.emptyMap()
                : projectBaseMapper.selectNamesByAuthorizedIds(ids).stream()
                .collect(Collectors.toMap(ProjectBaseDO::getId, Function.identity()));
        List<ProjectCostLedgerRespVO> responses = ledgers.stream().map(ledger -> {
            ProjectCostLedgerRespVO response = BeanUtils.toBean(ledger, ProjectCostLedgerRespVO.class);
            ProjectBaseDO project = projects.get(ledger.getProjectId());
            if (project != null) {
                response.setProjectName(project.getProjectName());
                response.setProjectCode(project.getProjectCode());
            }
            return response;
        }).collect(Collectors.toList());
        sourceNameQuery.fill(responses);
        return responses;
    }
}
