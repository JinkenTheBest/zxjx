package cn.iocoder.yudao.module.project.service.ai;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiRulePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiRuleSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiRuleDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiRuleDefMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_RULE_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_RULE_CONFIG_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_RULE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_RULE_VERSION_CONFLICT;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Service
@Validated
public class ProjectAiRuleServiceImpl implements ProjectAiRuleService {

    private static final String OBJECT_CODE = "project_ai_rule";
    private static final int REASON_MAX_LENGTH = 500;
    private static final String RULE_TYPE_THRESHOLD = "threshold";
    private static final String INVENTORY_COUNT_THRESHOLD_KEY = "frequentOutboundCountThreshold";
    private static final Set<String> PROJECT_RISK_THRESHOLD_KEYS = unmodifiableSet(
            "totalCostRateMediumThreshold", "totalCostRateHighThreshold", "paymentLagThreshold");
    private static final Set<String> COST_APPLY_RISK_THRESHOLD_KEYS = unmodifiableSet(
            "applyAmountRateMediumThreshold", "applyAmountRateHighThreshold", "projectedCostRateHighThreshold");
    private static final Set<String> MATERIAL_REQUISITION_RISK_THRESHOLD_KEYS = unmodifiableSet(
            "referencePriceRateMediumThreshold");
    private static final Set<String> INVENTORY_WARNING_THRESHOLD_KEYS = unmodifiableSet(INVENTORY_COUNT_THRESHOLD_KEY);

    @Resource
    private ProjectAiRuleDefMapper projectAiRuleDefMapper;
    @Resource
    private ProjectOperationLogService operationLogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createRule(ProjectAiRuleSaveReqVO createReqVO) {
        validateRuleCodeUnique(null, createReqVO.getRuleCode());
        validateRuleConfig(createReqVO);
        ProjectAiRuleDefDO rule = BeanUtils.toBean(createReqVO, ProjectAiRuleDefDO.class);
        applyDefaults(rule);
        int insertedRows = projectAiRuleDefMapper.insert(rule);
        if (insertedRows != 1) {
            throw persistenceWriteFailure("createRule", insertedRows, 1);
        }
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(rule.getId())
                .actionType("ai_rule_create")
                .actionName("新增 AI 规则")
                .operatorUserId(getLoginUserId())
                .beforeSnapshot(Collections.emptyMap())
                .afterSnapshot(buildSnapshot(rule))
                .build());
        return rule.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateRule(ProjectAiRuleSaveReqVO updateReqVO) {
        ProjectAiRuleDefDO existing = validateRuleExists(updateReqVO.getId());
        validateExpectedVersion(updateReqVO.getExpectedVersion(), existing.getVersion());
        validateRuleCodeUnique(updateReqVO.getId(), updateReqVO.getRuleCode());
        validateRuleConfig(updateReqVO);
        ProjectAiRuleDefDO updateObj = BeanUtils.toBean(updateReqVO, ProjectAiRuleDefDO.class);
        applyDefaults(updateObj);
        updateObj.setVersion(updateReqVO.getExpectedVersion() + 1);
        int updatedRows = projectAiRuleDefMapper.updateByIdAndVersion(updateObj, updateReqVO.getExpectedVersion());
        if (updatedRows != 1) {
            throw exception(AI_RULE_VERSION_CONFLICT);
        }
        boolean enabledChanged = !Objects.equals(existing.getEnabled(), updateObj.getEnabled());
        String actionType = enabledChanged
                ? (Boolean.TRUE.equals(updateObj.getEnabled()) ? "ai_rule_enable" : "ai_rule_disable")
                : "ai_rule_update";
        String actionName = enabledChanged
                ? (Boolean.TRUE.equals(updateObj.getEnabled()) ? "启用 AI 规则" : "停用 AI 规则")
                : "更新 AI 规则";
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(updateObj.getId())
                .actionType(actionType)
                .actionName(actionName)
                .operatorUserId(getLoginUserId())
                .beforeSnapshot(buildSnapshot(existing))
                .afterSnapshot(buildSnapshot(updateObj))
                .build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteRule(Long id, Long operatorUserId, String reason) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = normalizeRequiredReason(reason);
        ProjectAiRuleDefDO rule = validateRuleExists(id);
        Long nextVersion = incrementVersion(rule.getVersion());
        int deletedRows = projectAiRuleDefMapper.softDeleteByIdAndVersion(id, rule.getVersion());
        if (deletedRows != 1) {
            throw persistenceWriteFailure("deleteRule", deletedRows, 1);
        }
        Map<String, Object> afterSnapshot = buildSnapshot(rule);
        afterSnapshot.put("version", nextVersion);
        afterSnapshot.put("deleted", true);
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(id)
                .actionType("ai_rule_delete")
                .actionName("删除 AI 规则")
                .reason(normalizedReason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(buildSnapshot(rule))
                .afterSnapshot(afterSnapshot)
                .build());
    }

    @Override
    public ProjectAiRuleDefDO getRule(Long id) {
        return validateRuleExists(id);
    }

    @Override
    public PageResult<ProjectAiRuleDefDO> getRulePage(ProjectAiRulePageReqVO pageReqVO) {
        return projectAiRuleDefMapper.selectPage(pageReqVO);
    }

    @Override
    public List<ProjectAiRuleDefDO> getEnabledRules(String bizObject, String analysisType) {
        return projectAiRuleDefMapper.selectListByBizObjectAndAnalysisType(bizObject, analysisType);
    }

    private ProjectAiRuleDefDO validateRuleExists(Long id) {
        ProjectAiRuleDefDO rule = projectAiRuleDefMapper.selectById(id);
        if (rule == null) {
            throw exception(AI_RULE_NOT_EXISTS);
        }
        return rule;
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private void validateExpectedVersion(Long expectedVersion, Long currentVersion) {
        if (expectedVersion == null || expectedVersion < 1 || currentVersion == null
                || expectedVersion == Long.MAX_VALUE || !expectedVersion.equals(currentVersion)) {
            throw exception(AI_RULE_VERSION_CONFLICT);
        }
    }

    private Long incrementVersion(Long version) {
        if (version == null || version == Long.MAX_VALUE) {
            throw exception(AI_RULE_VERSION_CONFLICT);
        }
        return version + 1;
    }

    private String normalizeRequiredReason(String reason) {
        String normalizedReason = trimUnicodeWhitespace(reason);
        if (normalizedReason == null || normalizedReason.isEmpty()) {
            throw new IllegalArgumentException("reason cannot be blank");
        }
        if (normalizedReason.codePointCount(0, normalizedReason.length()) > REASON_MAX_LENGTH) {
            throw new IllegalArgumentException("reason cannot exceed 500 code points");
        }
        return normalizedReason;
    }

    private IllegalStateException persistenceWriteFailure(String operation, int actualRows, int expectedRows) {
        return new IllegalStateException("Persistence write failed: operation=" + operation
                + ", actualRows=" + actualRows + ", expectedRows=" + expectedRows);
    }

    private String trimUnicodeWhitespace(String value) {
        if (value == null) {
            return null;
        }
        int start = 0;
        int end = value.length();
        while (start < end) {
            int codePoint = value.codePointAt(start);
            if (!isUnicodeWhitespace(codePoint)) {
                break;
            }
            start += Character.charCount(codePoint);
        }
        while (start < end) {
            int codePoint = value.codePointBefore(end);
            if (!isUnicodeWhitespace(codePoint)) {
                break;
            }
            end -= Character.charCount(codePoint);
        }
        return value.substring(start, end);
    }

    private boolean isUnicodeWhitespace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint);
    }

    private Map<String, Object> buildSnapshot(ProjectAiRuleDefDO rule) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", rule.getId());
        snapshot.put("ruleCode", rule.getRuleCode());
        snapshot.put("ruleName", rule.getRuleName());
        snapshot.put("bizObject", rule.getBizObject());
        snapshot.put("analysisType", rule.getAnalysisType());
        snapshot.put("ruleType", rule.getRuleType());
        snapshot.put("ruleConfig", copySnapshotValue(rule.getRuleConfig()));
        snapshot.put("promptTemplate", rule.getPromptTemplate());
        snapshot.put("enabled", rule.getEnabled());
        snapshot.put("sortNo", rule.getSortNo());
        snapshot.put("version", rule.getVersion());
        return snapshot;
    }

    private Object copySnapshotValue(Object value) {
        return copySnapshotValue(value, new IdentityHashMap<>());
    }

    private Object copySnapshotValue(Object value, IdentityHashMap<Object, Boolean> activeContainers) {
        if (!(value instanceof Map) && !(value instanceof List)) {
            return value;
        }
        if (activeContainers.put(value, Boolean.TRUE) != null) {
            throw new IllegalStateException("AI rule snapshot contains a cyclic container");
        }
        try {
            if (value instanceof Map) {
                Map<Object, Object> copy = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                    copy.put(copySnapshotValue(entry.getKey(), activeContainers),
                            copySnapshotValue(entry.getValue(), activeContainers));
                }
                return copy;
            }
            List<Object> copy = new ArrayList<>(((List<?>) value).size());
            for (Object item : (List<?>) value) {
                copy.add(copySnapshotValue(item, activeContainers));
            }
            return copy;
        } finally {
            activeContainers.remove(value);
        }
    }

    private void validateRuleCodeUnique(Long id, String ruleCode) {
        ProjectAiRuleDefDO rule = projectAiRuleDefMapper.selectByRuleCode(ruleCode);
        if (rule == null) {
            return;
        }
        if (id == null || ObjectUtil.notEqual(rule.getId(), id)) {
            throw exception(AI_RULE_CODE_DUPLICATE);
        }
    }

    private void applyDefaults(ProjectAiRuleDefDO rule) {
        if (rule.getEnabled() == null) {
            rule.setEnabled(true);
        }
        if (rule.getSortNo() == null) {
            rule.setSortNo(0);
        }
        if (rule.getVersion() == null) {
            rule.setVersion(1L);
        }
    }

    private void validateRuleConfig(ProjectAiRuleSaveReqVO reqVO) {
        if (!RULE_TYPE_THRESHOLD.equals(reqVO.getRuleType())) {
            return;
        }
        Set<String> supportedKeys = getSupportedThresholdKeys(reqVO.getBizObject(), reqVO.getAnalysisType());
        if (supportedKeys == null) {
            return;
        }
        Map<String, Object> ruleConfig = reqVO.getRuleConfig();
        if (ruleConfig == null) {
            throw exception(AI_RULE_CONFIG_INVALID);
        }
        for (Map.Entry<String, Object> entry : ruleConfig.entrySet()) {
            if (!supportedKeys.contains(entry.getKey())) {
                throw exception(AI_RULE_CONFIG_INVALID);
            }
            validateThresholdValue(entry.getKey(), entry.getValue());
        }
    }

    private Set<String> getSupportedThresholdKeys(String bizObject, String analysisType) {
        if ("project".equals(bizObject) && "project_risk".equals(analysisType)) {
            return PROJECT_RISK_THRESHOLD_KEYS;
        }
        if ("cost_apply".equals(bizObject) && "cost_apply_risk".equals(analysisType)) {
            return COST_APPLY_RISK_THRESHOLD_KEYS;
        }
        if ("material_requisition".equals(bizObject) && "material_requisition_risk".equals(analysisType)) {
            return MATERIAL_REQUISITION_RISK_THRESHOLD_KEYS;
        }
        if ("inventory".equals(bizObject) && "inventory_warning".equals(analysisType)) {
            return INVENTORY_WARNING_THRESHOLD_KEYS;
        }
        return null;
    }

    private void validateThresholdValue(String key, Object value) {
        if (value == null) {
            throw exception(AI_RULE_CONFIG_INVALID);
        }
        BigDecimal threshold;
        try {
            threshold = value instanceof BigDecimal ? (BigDecimal) value : new BigDecimal(value.toString());
        } catch (NumberFormatException ex) {
            throw exception(AI_RULE_CONFIG_INVALID);
        }
        if (INVENTORY_COUNT_THRESHOLD_KEY.equals(key)) {
            if (threshold.compareTo(BigDecimal.ZERO) <= 0
                    || threshold.stripTrailingZeros().scale() > 0) {
                throw exception(AI_RULE_CONFIG_INVALID);
            }
            return;
        }
        if (threshold.compareTo(BigDecimal.ZERO) < 0) {
            throw exception(AI_RULE_CONFIG_INVALID);
        }
    }

    private static Set<String> unmodifiableSet(String... values) {
        return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(values)));
    }

}
