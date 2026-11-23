package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationRespVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceRespVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceReinspectionOptionRespVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceApplicationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 仅补齐已授权质量记录的关联名称，关联查询沿用租户及数据权限过滤。 */
@Component
public class ProjectQualityResponseAssembler {

    @Resource
    private ProjectProcessTaskMapper processTaskMapper;
    @Resource
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Resource
    private ProjectAcceptanceApplicationMapper acceptanceApplicationMapper;
    @Resource
    private SecurityFrameworkService securityFrameworkService;
    @Resource
    private ProjectReworkRecordMapper reworkRecordMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private ProjectAcceptanceProgressQueryService acceptanceProgressQueryService;

    public ProjectAcceptanceApplicationRespVO fillApplication(ProjectAcceptanceApplicationRespVO response) {
        if (response != null) fillApplication(Collections.singletonList(response));
        return response;
    }

    public PageResult<ProjectAcceptanceApplicationRespVO> fillApplication(
            PageResult<ProjectAcceptanceApplicationRespVO> page) {
        if (page != null) fillApplication(page.getList());
        return page;
    }

    public List<ProjectAcceptanceApplicationRespVO> fillApplication(
            List<ProjectAcceptanceApplicationRespVO> responses) {
        if (responses == null || responses.isEmpty()) return responses;
        List<ProjectAcceptanceApplicationRespVO> records = responses.stream().filter(Objects::nonNull)
                .collect(Collectors.toList());
        acceptanceProgressQueryService.fill(records);
        Map<Long, String> processes = processNames(records.stream()
                .map(ProjectAcceptanceApplicationRespVO::getProcessTaskId));
        Map<Long, String> acceptances = acceptanceNumbers(records.stream()
                .flatMap(record -> Stream.of(record.getSourceAcceptanceId(), record.getAcceptanceRecordId())));
        Map<Long, String> reworks = reworkNumbers(records.stream()
                .map(ProjectAcceptanceApplicationRespVO::getReworkId));
        Map<Long, String> users = userNames(records.stream()
                .flatMap(record -> Stream.of(record.getApplicantUserId(), record.getInspectorUserId())));
        for (ProjectAcceptanceApplicationRespVO response : records) {
            response.setProcessName(processes.get(response.getProcessTaskId()));
            response.setSourceAcceptanceNo(acceptances.get(response.getSourceAcceptanceId()));
            response.setAcceptanceRecordNo(acceptances.get(response.getAcceptanceRecordId()));
            response.setReworkNo(reworks.get(response.getReworkId()));
            response.setApplicantUserName(users.get(response.getApplicantUserId()));
            response.setInspectorUserName(users.get(response.getInspectorUserId()));
        }
        return responses;
    }

    public ProjectAcceptanceRespVO fillAcceptance(ProjectAcceptanceRespVO response) {
        if (response != null) fillAcceptance(Collections.singletonList(response));
        return response;
    }

    public PageResult<ProjectAcceptanceRespVO> fillAcceptance(PageResult<ProjectAcceptanceRespVO> page) {
        if (page != null) fillAcceptance(page.getList());
        return page;
    }

    public List<ProjectAcceptanceRespVO> fillAcceptance(List<ProjectAcceptanceRespVO> responses) {
        if (responses == null || responses.isEmpty()) return responses;
        List<ProjectAcceptanceRespVO> records = responses.stream().filter(Objects::nonNull)
                .collect(Collectors.toList());
        Map<Long, String> processes = processNames(records.stream().map(ProjectAcceptanceRespVO::getProcessTaskId));
        Map<Long, String> acceptances = acceptanceNumbers(records.stream()
                .map(ProjectAcceptanceRespVO::getSourceAcceptanceId));
        Map<Long, String> reworks = reworkNumbers(records.stream().map(ProjectAcceptanceRespVO::getReworkId));
        Map<Long, String> users = userNames(records.stream().map(ProjectAcceptanceRespVO::getInspectorUserId));
        for (ProjectAcceptanceRespVO response : records) {
            response.setProcessName(processes.get(response.getProcessTaskId()));
            response.setSourceAcceptanceNo(acceptances.get(response.getSourceAcceptanceId()));
            response.setReworkNo(reworks.get(response.getReworkId()));
            response.setInspectorUserName(users.get(response.getInspectorUserId()));
        }
        return responses;
    }

    public ProjectReworkRespVO fillRework(ProjectReworkRespVO response) {
        if (response != null) fillRework(Collections.singletonList(response));
        return response;
    }

    public PageResult<ProjectReworkRespVO> fillRework(PageResult<ProjectReworkRespVO> page) {
        if (page != null) fillRework(page.getList());
        return page;
    }

    public List<ProjectReworkRespVO> fillRework(List<ProjectReworkRespVO> responses) {
        if (responses == null || responses.isEmpty()) return responses;
        List<ProjectReworkRespVO> records = responses.stream().filter(Objects::nonNull).collect(Collectors.toList());
        Map<Long, ProjectAcceptanceRecordDO> acceptances = acceptanceRecords(records.stream()
                .flatMap(record -> Stream.of(record.getAcceptanceId(), record.getVerifyAcceptanceId())));
        Map<Long, ProjectReworkRespVO> pendingReworks = records.stream()
                .filter(record -> record.getId() != null && record.getProjectId() != null
                        && record.getAcceptanceId() != null && record.getVerifyAcceptanceId() == null
                        && ProjectReworkStatusEnum.PENDING_RECHECK.getStatus().equals(record.getStatus()))
                .collect(Collectors.toMap(ProjectReworkRespVO::getId, record -> record, (first, second) -> first));
        Map<Long, ProjectAcceptanceApplicationDO> pendingApplications = pendingReworks.isEmpty()
                ? Collections.emptyMap()
                : acceptanceApplicationMapper.selectPendingReinspections(pendingReworks.keySet()).stream()
                        .filter(application -> {
                            ProjectReworkRespVO source = pendingReworks.get(application.getReworkId());
                            return source != null && Objects.equals(source.getProjectId(), application.getProjectId())
                                    && Objects.equals(source.getAcceptanceId(), application.getSourceAcceptanceId());
                        })
                        .collect(Collectors.toMap(ProjectAcceptanceApplicationDO::getReworkId, application -> application,
                                (latest, earlier) -> latest));
        boolean canQueryApplications = !pendingApplications.isEmpty()
                && securityFrameworkService.hasPermission("project:acceptance-application:query");
        for (ProjectReworkRespVO response : records) {
            if (response.getFeeDate() != null && response.getOriginalCostAmount() == null) {
                response.setOriginalCostAmount(response.getCostAmount());
            }
            response.setCostAmount(ProjectTaxMoney.effective(response.getCostAmount(), response.getNetCostAmount()));
            ProjectAcceptanceRecordDO source = acceptances.get(response.getAcceptanceId());
            ProjectAcceptanceRecordDO verification = acceptances.get(response.getVerifyAcceptanceId());
            response.setAcceptanceNo(source == null ? null : source.getAcceptanceNo());
            response.setReworkQty(source == null ? null : source.getUnqualifiedQty());
            response.setVerifyAcceptanceNo(verification == null ? null : verification.getAcceptanceNo());
            ProjectAcceptanceApplicationDO pending = pendingApplications.get(response.getId());
            response.setPendingReinspection(pending != null);
            ProjectAcceptanceApplicationDO visibleApplication = canQueryApplications ? pending : null;
            response.setPendingReinspectionApplicationId(visibleApplication == null ? null : visibleApplication.getId());
            response.setPendingReinspectionApplicationNo(visibleApplication == null ? null : visibleApplication.getAcceptanceNo());
            response.setPendingReinspectionApplicationStatus(visibleApplication == null ? null : visibleApplication.getStatus());
            response.setSourceAcceptanceType(source == null ? null : source.getAcceptanceType());
            response.setDisplayName(buildReworkDisplayName(response.getProjectName(), source,
                    response.getReworkNo()));
        }
        return responses;
    }

    public List<ProjectAcceptanceReinspectionOptionRespVO> fillReinspectionOptions(
            List<ProjectAcceptanceReinspectionOptionRespVO> responses) {
        if (responses == null || responses.isEmpty()) return responses;
        List<ProjectAcceptanceReinspectionOptionRespVO> records = responses.stream()
                .filter(Objects::nonNull).collect(Collectors.toList());
        Map<Long, ProjectAcceptanceRecordDO> acceptances = acceptanceRecords(records.stream()
                .map(ProjectAcceptanceReinspectionOptionRespVO::getSourceAcceptanceId));
        for (ProjectAcceptanceReinspectionOptionRespVO response : records) {
            ProjectAcceptanceRecordDO source = acceptances.get(response.getSourceAcceptanceId());
            response.setSourceAcceptanceNo(source == null ? null : source.getAcceptanceNo());
            response.setSourceAcceptanceType(source == null ? null : source.getAcceptanceType());
            response.setDisplayName(buildReworkDisplayName(response.getProjectName(), source,
                    response.getReworkNo()));
        }
        return responses;
    }

    private Map<Long, String> processNames(Stream<Long> references) {
        List<Long> ids = references.filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (ids.isEmpty()) return Collections.emptyMap();
        return processTaskMapper.selectBatchIds(ids).stream().filter(record -> record.getProcessName() != null)
                .collect(Collectors.toMap(ProjectProcessTaskDO::getId, ProjectProcessTaskDO::getProcessName));
    }

    private Map<Long, String> acceptanceNumbers(Stream<Long> references) {
        List<Long> ids = references.filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (ids.isEmpty()) return Collections.emptyMap();
        return acceptanceRecordMapper.selectBatchIds(ids).stream().filter(record -> record.getAcceptanceNo() != null)
                .collect(Collectors.toMap(ProjectAcceptanceRecordDO::getId, ProjectAcceptanceRecordDO::getAcceptanceNo));
    }

    private Map<Long, ProjectAcceptanceRecordDO> acceptanceRecords(Stream<Long> references) {
        List<Long> ids = references.filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (ids.isEmpty()) return Collections.emptyMap();
        return acceptanceRecordMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(ProjectAcceptanceRecordDO::getId, record -> record));
    }

    private String buildReworkDisplayName(String projectName, ProjectAcceptanceRecordDO source,
            String reworkNo) {
        if (StrUtil.isBlank(projectName) || source == null || StrUtil.isBlank(reworkNo)
                || !ProjectAcceptanceTypeEnum.isValid(source.getAcceptanceType())) {
            return null;
        }
        String kind = ProjectAcceptanceTypeEnum.REINSPECTION.getType().equals(source.getAcceptanceType())
                ? "复验返工" : "初验返工";
        return projectName + " · " + kind + " · " + reworkNo;
    }

    private Map<Long, String> reworkNumbers(Stream<Long> references) {
        List<Long> ids = references.filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (ids.isEmpty()) return Collections.emptyMap();
        return reworkRecordMapper.selectBatchIds(ids).stream().filter(record -> record.getReworkNo() != null)
                .collect(Collectors.toMap(ProjectReworkRecordDO::getId, ProjectReworkRecordDO::getReworkNo));
    }

    private Map<Long, String> userNames(Stream<Long> references) {
        List<Long> ids = references.filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (ids.isEmpty()) return Collections.emptyMap();
        return adminUserApi.getUserList(ids).stream().filter(user -> user.getNickname() != null)
                .collect(Collectors.toMap(AdminUserRespDTO::getId, AdminUserRespDTO::getNickname));
    }
}
