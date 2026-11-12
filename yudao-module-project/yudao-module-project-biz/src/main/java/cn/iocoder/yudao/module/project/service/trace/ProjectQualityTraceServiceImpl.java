package cn.iocoder.yudao.module.project.service.trace;

import cn.iocoder.yudao.module.project.service.customer.ProjectCustomerAssociationService;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessHandoverReviewMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceQueryDTO;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceResultDTO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.QUALITY_TRACE_CONDITION_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.QUALITY_TRACE_RELATION_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.QUALITY_TRACE_RESULT_TOO_LARGE;

@Service
@Validated
public class ProjectQualityTraceServiceImpl implements ProjectQualityTraceService {

    private static final int MAX_TRACE_FACTS = 10_000;

    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectCustomerAssociationService customerAssociationService;
    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectProcessHandoverReviewMapper projectProcessHandoverReviewMapper;
    @Resource
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;
    @Resource
    private ProjectReworkRecordMapper projectReworkRecordMapper;
    @Resource
    private ProjectProductInboundMapper projectProductInboundMapper;
    @Resource
    private ProjectProductInboundItemMapper projectProductInboundItemMapper;
    @Resource
    private ProjectProductOutboundMapper projectProductOutboundMapper;
    @Resource
    private ProjectProductOutboundItemMapper projectProductOutboundItemMapper;
    @Resource
    private ProjectDeliverySignoffMapper projectDeliverySignoffMapper;

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<ProjectQualityTraceResultDTO> queryQualityTrace(ProjectQualityTraceQueryDTO query) {
        normalizeAndValidate(query);
        PageResult<ProjectBaseDO> projectPage = resolveVisibleProjects(query);
        if (projectPage.getList().isEmpty()) {
            return PageResult.empty(projectPage.getTotal());
        }
        List<ProjectQualityTraceResultDTO> traces = new ArrayList<>(projectPage.getList().size());
        int requestFactCount = 0;
        for (ProjectBaseDO project : projectPage.getList()) {
            ProjectQualityTraceResultDTO trace = readProjectTrace(project);
            requestFactCount += trace.getEvents().size();
            requestFactCount += trace.getEvents().stream()
                    .filter(event -> event.getItems() != null)
                    .mapToInt(event -> event.getItems().size()).sum();
            validateResultSize(requestFactCount);
            traces.add(trace);
        }
        return new PageResult<>(traces, projectPage.getTotal());
    }

    private PageResult<ProjectBaseDO> resolveVisibleProjects(ProjectQualityTraceQueryDTO query) {
        Long exactProjectId = query.getProjectId();
        if (StrUtil.isNotBlank(query.getAcceptanceNo())) {
            ProjectAcceptanceRecordDO acceptance = DataPermissionUtils.executeIgnore(
                    () -> projectAcceptanceRecordMapper.selectByAcceptanceNo(query.getAcceptanceNo()));
            if (acceptance == null) {
                throw exception(PROJECT_NOT_EXISTS);
            }
            exactProjectId = mergeExactProjectId(exactProjectId, acceptance.getProjectId());
        }
        if (query.getProcessTaskId() != null) {
            ProjectProcessTaskDO task = DataPermissionUtils.executeIgnore(
                    () -> projectProcessTaskMapper.selectById(query.getProcessTaskId()));
            if (task == null) {
                throw exception(PROJECT_NOT_EXISTS);
            }
            exactProjectId = mergeExactProjectId(exactProjectId, task.getProjectId());
        }
        if (exactProjectId != null) {
            List<ProjectBaseDO> projects = projectBaseMapper.selectListByIds(Collections.singleton(exactProjectId));
            if (projects.isEmpty()) {
                throw exception(PROJECT_NOT_EXISTS);
            }
            customerAssociationService.fillProjectNames(projects);
            ProjectBaseDO project = projects.get(0);
            if (!matches(project.getProductName(), query.getProductName())
                    || !matches(project.getCustomerName(), query.getCustomerName())) {
                return PageResult.empty();
            }
            return new PageResult<>(Collections.singletonList(project), 1L);
        }
        PageParam pageParam = new PageParam();
        pageParam.setPageNo(query.getPageNo());
        pageParam.setPageSize(query.getPageSize());
        PageResult<ProjectBaseDO> page = projectBaseMapper.selectPageForQualityTrace(pageParam,
                query.getProductName(), query.getCustomerName());
        customerAssociationService.fillProjectNames(page.getList());
        return page;
    }

    private ProjectQualityTraceResultDTO readProjectTrace(ProjectBaseDO project) {
        return DataPermissionUtils.executeIgnore(() -> {
            Long projectId = project.getId();
            List<ProjectProcessTaskDO> tasks = projectProcessTaskMapper.selectListByProjectIdForQualityTrace(projectId);
            List<ProjectProcessHandoverReviewDO> handovers =
                    projectProcessHandoverReviewMapper.selectListByProjectId(projectId);
            List<ProjectAcceptanceRecordDO> acceptances =
                    projectAcceptanceRecordMapper.selectListByProjectId(projectId);
            List<ProjectReworkRecordDO> reworks = projectReworkRecordMapper.selectListByProjectIdForQualityTrace(projectId);
            List<ProjectProductInboundDO> inbounds = projectProductInboundMapper.selectListByProjectId(projectId);
            List<ProjectProductOutboundDO> outbounds = projectProductOutboundMapper.selectListByProjectId(projectId);
            List<ProjectDeliverySignoffDO> signoffs = projectDeliverySignoffMapper.selectListByProjectId(projectId);
            int parentFactCount = tasks.size() + handovers.size() + acceptances.size() + reworks.size()
                    + inbounds.size() + outbounds.size() + signoffs.size();
            validateResultSize(parentFactCount);
            validateProjectOwnership(projectId, tasks, ProjectProcessTaskDO::getProjectId);
            validateProjectOwnership(projectId, handovers, ProjectProcessHandoverReviewDO::getProjectId);
            validateProjectOwnership(projectId, acceptances, ProjectAcceptanceRecordDO::getProjectId);
            validateProjectOwnership(projectId, reworks, ProjectReworkRecordDO::getProjectId);
            validateProjectOwnership(projectId, inbounds, ProjectProductInboundDO::getProjectId);
            validateProjectOwnership(projectId, outbounds, ProjectProductOutboundDO::getProjectId);
            validateProjectOwnership(projectId, signoffs, ProjectDeliverySignoffDO::getProjectId);

            Set<Long> taskIds = new LinkedHashSet<>(ids(tasks, ProjectProcessTaskDO::getId));
            Set<Long> acceptanceIds = new LinkedHashSet<>(ids(acceptances, ProjectAcceptanceRecordDO::getId));
            Set<Long> reworkIds = new LinkedHashSet<>(ids(reworks, ProjectReworkRecordDO::getId));
            List<Long> inboundIds = ids(inbounds, ProjectProductInboundDO::getId);
            List<Long> outboundIds = ids(outbounds, ProjectProductOutboundDO::getId);
            validateReferences(taskIds, handovers, ProjectProcessHandoverReviewDO::getPreviousTaskId, true);
            validateReferences(taskIds, handovers, ProjectProcessHandoverReviewDO::getNextTaskId, true);
            validateReferences(taskIds, acceptances, ProjectAcceptanceRecordDO::getProcessTaskId, false);
            validateReferences(acceptanceIds, acceptances,
                    ProjectAcceptanceRecordDO::getSourceAcceptanceId, false);
            validateReferences(reworkIds, acceptances, ProjectAcceptanceRecordDO::getReworkId, false);
            validateReferences(acceptanceIds, reworks, ProjectReworkRecordDO::getAcceptanceId, false);
            validateReferences(acceptanceIds, reworks, ProjectReworkRecordDO::getVerifyAcceptanceId, false);
            validateReworkChain(acceptances, reworks);
            validateReferences(new LinkedHashSet<>(outboundIds), signoffs,
                    ProjectDeliverySignoffDO::getOutboundId, false);
            List<ProjectProductInboundItemDO> inboundItems = inboundIds.isEmpty()
                    ? Collections.emptyList() : projectProductInboundItemMapper.selectListByInboundIds(inboundIds);
            List<ProjectProductOutboundItemDO> outboundItems = outboundIds.isEmpty()
                    ? Collections.emptyList() : projectProductOutboundItemMapper.selectListByOutboundIds(outboundIds);
            validateResultSize(parentFactCount + inboundItems.size() + outboundItems.size());
            validateParentIds(inboundIds, inboundItems, ProjectProductInboundItemDO::getInboundId);
            validateParentIds(outboundIds, outboundItems, ProjectProductOutboundItemDO::getOutboundId);
            validateReferences(acceptanceIds, inboundItems,
                    ProjectProductInboundItemDO::getAcceptanceRecordId, false);

            return ProjectQualityTraceResultDTO.builder()
                    .projectId(projectId)
                    .projectCode(project.getProjectCode())
                    .projectName(project.getProjectName())
                    .productName(project.getProductName())
                    .specModel(project.getSpecModel())
                    .customerName(project.getCustomerName())
                    .outboundBatchLinked(false)
                    .events(ProjectQualityTraceEventAssembler.assemble(tasks, handovers, acceptances, reworks,
                            inbounds, inboundItems, outbounds, outboundItems, signoffs))
                    .build();
        });
    }

    private void normalizeAndValidate(ProjectQualityTraceQueryDTO query) {
        if (query == null) {
            throw exception(QUALITY_TRACE_CONDITION_INVALID);
        }
        query.setProductName(StrUtil.trim(query.getProductName()));
        query.setAcceptanceNo(StrUtil.trim(query.getAcceptanceNo()));
        query.setCustomerName(StrUtil.trim(query.getCustomerName()));
        boolean empty = query.getProjectId() == null && query.getProcessTaskId() == null
                && StrUtil.isBlank(query.getProductName()) && StrUtil.isBlank(query.getAcceptanceNo())
                && StrUtil.isBlank(query.getCustomerName());
        if (empty || query.getPageNo() == null || query.getPageNo() < 1
                || query.getPageSize() == null || query.getPageSize() < 1 || query.getPageSize() > 20
                || isUnsafeFuzzyCondition(query.getProductName())
                || isUnsafeFuzzyCondition(query.getCustomerName())) {
            throw exception(QUALITY_TRACE_CONDITION_INVALID);
        }
    }

    private boolean isUnsafeFuzzyCondition(String value) {
        return StrUtil.isNotBlank(value)
                && (value.length() < 2 || value.indexOf('%') >= 0 || value.indexOf('_') >= 0);
    }

    private Long mergeExactProjectId(Long current, Long candidate) {
        if (candidate == null || current != null && !Objects.equals(current, candidate)) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return candidate;
    }

    private boolean matches(String actual, String expected) {
        return StrUtil.isBlank(expected) || StrUtil.containsIgnoreCase(actual, expected);
    }

    private <T> void validateProjectOwnership(Long projectId, Collection<T> records,
            Function<T, Long> projectIdGetter) {
        if (records.stream().anyMatch(record -> !Objects.equals(projectId, projectIdGetter.apply(record)))) {
            throw exception(QUALITY_TRACE_RELATION_INVALID);
        }
    }

    private <T> void validateParentIds(Collection<Long> parentIds, Collection<T> items,
            Function<T, Long> parentIdGetter) {
        Set<Long> allowed = new LinkedHashSet<>(parentIds);
        if (items.stream().anyMatch(item -> !allowed.contains(parentIdGetter.apply(item)))) {
            throw exception(QUALITY_TRACE_RELATION_INVALID);
        }
    }

    private <T> void validateReferences(Set<Long> allowedIds, Collection<T> records,
            Function<T, Long> referenceGetter, boolean required) {
        if (records.stream().map(referenceGetter).anyMatch(
                referenceId -> referenceId == null ? required : !allowedIds.contains(referenceId))) {
            throw exception(QUALITY_TRACE_RELATION_INVALID);
        }
    }

    private void validateReworkChain(List<ProjectAcceptanceRecordDO> acceptances,
            List<ProjectReworkRecordDO> reworks) {
        Map<Long, ProjectAcceptanceRecordDO> acceptanceById = acceptances.stream()
                .collect(Collectors.toMap(ProjectAcceptanceRecordDO::getId, Function.identity()));
        Map<Long, ProjectReworkRecordDO> reworkById = reworks.stream()
                .collect(Collectors.toMap(ProjectReworkRecordDO::getId, Function.identity()));
        boolean invalidAcceptance = acceptances.stream().anyMatch(acceptance -> {
            if (acceptance.getSourceAcceptanceId() == null && acceptance.getReworkId() == null) {
                return false;
            }
            ProjectReworkRecordDO rework = reworkById.get(acceptance.getReworkId());
            return rework == null || !Objects.equals(acceptance.getSourceAcceptanceId(), rework.getAcceptanceId())
                    || !Objects.equals(acceptance.getId(), rework.getVerifyAcceptanceId());
        });
        boolean invalidRework = reworks.stream().filter(rework -> rework.getVerifyAcceptanceId() != null)
                .anyMatch(rework -> {
                    ProjectAcceptanceRecordDO acceptance = acceptanceById.get(rework.getVerifyAcceptanceId());
                    return acceptance == null || !Objects.equals(rework.getId(), acceptance.getReworkId())
                            || !Objects.equals(rework.getAcceptanceId(), acceptance.getSourceAcceptanceId());
                });
        if (invalidAcceptance || invalidRework) {
            throw exception(QUALITY_TRACE_RELATION_INVALID);
        }
    }

    private void validateResultSize(int factCount) {
        if (factCount > MAX_TRACE_FACTS) {
            throw exception(QUALITY_TRACE_RESULT_TOO_LARGE);
        }
    }

    private <T> List<Long> ids(Collection<T> records, Function<T, Long> idGetter) {
        return records.stream().map(idGetter).filter(Objects::nonNull).collect(Collectors.toList());
    }

}
