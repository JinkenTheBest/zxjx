package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.module.project.service.customer.ProjectCustomerAssociationService;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.contract.ProjectContractMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.enums.ProjectWorkReportStatusEnum;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 仅补齐已授权项目响应的关联展示字段，不改变原查询范围。 */
@Component
public class ProjectBaseResponseAssembler {

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectCustomerAssociationService customerAssociationService;
    @Resource
    private DeptApi deptApi;
    @Resource
    private ProjectContractMapper projectContractMapper;
    @Resource
    private ProjectWorkReportMapper projectWorkReportMapper;
    @Resource
    private ProjectAcceptanceProgressQuery projectAcceptanceProgressQuery;

    public void fill(List<ProjectBaseRespVO> responses) {
        if (responses.isEmpty()) {
            return;
        }
        customerAssociationService.fillNames(responses);
        List<Long> userIds = ids(responses, ProjectBaseRespVO::getOwnerUserId);
        List<Long> deptIds = ids(responses, ProjectBaseRespVO::getOwnerDeptId);
        List<Long> contractIds = ids(responses, ProjectBaseRespVO::getContractId);
        List<Long> projectIds = ids(responses, ProjectBaseRespVO::getId);
        java.util.Set<Long> generatedProjectIds = projectProcessTaskMapper.selectGeneratedProjectIds(projectIds).stream()
                .map(cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO::getProjectId)
                .collect(Collectors.toSet());
        Map<Long, AdminUserRespDTO> users = userIds.isEmpty() ? Collections.emptyMap()
                : adminUserApi.getUserMap(userIds);
        Map<Long, DeptRespDTO> depts = deptIds.isEmpty() ? Collections.emptyMap() : deptApi.getDeptMap(deptIds);
        Map<Long, ProjectContractDO> contracts = contractIds.isEmpty() ? Collections.emptyMap()
                : projectContractMapper.selectList(ProjectContractDO::getId, contractIds).stream()
                .collect(Collectors.toMap(ProjectContractDO::getId, Function.identity()));
        Map<Long, BigDecimal> totalWorkHours = totalWorkHours(projectIds);
        Map<Long, BigDecimal> acceptedQualifiedQty = projectAcceptanceProgressQuery.qualifiedQuantities(projectIds);
        for (ProjectBaseRespVO response : responses) {
            response.setProcessQuantityLocked(generatedProjectIds.contains(response.getId()));
            AdminUserRespDTO user = users.get(response.getOwnerUserId());
            if (user != null) {
                response.setOwnerUserName(user.getNickname());
            }
            DeptRespDTO dept = depts.get(response.getOwnerDeptId());
            if (dept != null) {
                response.setOwnerDeptName(dept.getName());
            }
            ProjectContractDO contract = contracts.get(response.getContractId());
            if (contract != null) {
                response.setContractNo(contract.getContractNo());
            }
            response.setTotalWorkHours(totalWorkHours.getOrDefault(response.getId(), BigDecimal.ZERO));
            BigDecimal qualifiedQty = acceptedQualifiedQty.getOrDefault(response.getId(), BigDecimal.ZERO);
            response.setAcceptedQualifiedQty(qualifiedQty);
            response.setAcceptanceProgressPercent(projectAcceptanceProgressQuery.calculate(
                    response.getId(), response.getProductQty(), qualifiedQty));
        }
    }

    private Map<Long, BigDecimal> totalWorkHours(List<Long> projectIds) {
        Map<Long, BigDecimal> result = new HashMap<>();
        List<ProjectWorkReportDO> reports = projectWorkReportMapper.selectListByProjectIdsAndStatus(projectIds,
                ProjectWorkReportStatusEnum.NORMAL.getStatus());
        for (ProjectWorkReportDO report : reports) {
            if (report.getProjectId() == null) {
                continue;
            }
            result.merge(report.getProjectId(), report.getWorkHours() == null ? BigDecimal.ZERO : report.getWorkHours(),
                    BigDecimal::add);
        }
        return result;
    }

    private List<Long> ids(List<ProjectBaseRespVO> responses, Function<ProjectBaseRespVO, Long> field) {
        return responses.stream().map(field).filter(Objects::nonNull).distinct().collect(Collectors.toList());
    }
}
