package cn.iocoder.yudao.module.project.service.process;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplatePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateMapper;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TEMPLATE_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TEMPLATE_ITEM_EMPTY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TEMPLATE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TEMPLATE_WEIGHT_INVALID;

@Service
@Validated
public class ProjectProcessTemplateServiceImpl implements ProjectProcessTemplateService {

    private static final BigDecimal MIN_WEIGHT = BigDecimal.ZERO;
    private static final BigDecimal MAX_WEIGHT = new BigDecimal("100.0000");
    private static final int REASON_MAX_LENGTH = 500;

    @Resource
    private ProjectProcessTemplateMapper projectProcessTemplateMapper;
    @Resource
    private ProjectProcessTemplateItemMapper projectProcessTemplateItemMapper;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createProcessTemplate(ProjectProcessTemplateSaveReqVO createReqVO) {
        validateTemplateCodeUnique(null, createReqVO.getTemplateCode());
        validateItemNotEmpty(createReqVO.getItems());
        validateItemWeights(createReqVO.getItems());
        List<ProjectProcessTemplateItemDO> items = buildItemList(createReqVO.getItems());
        ProjectProcessTemplateDO template = BeanUtils.toBean(createReqVO, ProjectProcessTemplateDO.class);
        projectProcessTemplateMapper.insert(template);
        items.forEach(item -> item.setTemplateId(template.getId()));
        projectProcessTemplateItemMapper.insertBatch(items);
        return template.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProcessTemplate(ProjectProcessTemplateSaveReqVO updateReqVO) {
        validateProcessTemplateForUpdate(updateReqVO.getId());
        validateTemplateCodeUnique(updateReqVO.getId(), updateReqVO.getTemplateCode());
        validateItemNotEmpty(updateReqVO.getItems());
        validateItemWeights(updateReqVO.getItems());
        List<ProjectProcessTemplateItemDO> items = buildItemList(updateReqVO.getItems());
        items.forEach(item -> item.setTemplateId(updateReqVO.getId()));
        int updatedTemplateRows = projectProcessTemplateMapper.updateById(
                BeanUtils.toBean(updateReqVO, ProjectProcessTemplateDO.class));
        if (updatedTemplateRows != 1) {
            throw persistenceWriteFailure("update process template", updatedTemplateRows, 1);
        }
        projectProcessTemplateItemMapper.deleteByTemplateId(updateReqVO.getId());
        projectProcessTemplateItemMapper.insertBatch(items);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteProcessTemplate(Long id, Long operatorUserId, String reason) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = normalizeRequiredReason(reason);
        ProjectProcessTemplateDO template = validateProcessTemplateForUpdate(id);
        List<ProjectProcessTemplateItemDO> items = projectProcessTemplateItemMapper.selectListByTemplateId(id);
        Map<String, Object> beforeSnapshot = buildDeleteSnapshot(template, items);
        int deletedItemRows = projectProcessTemplateItemMapper.deleteByTemplateId(id);
        if (deletedItemRows != items.size()) {
            throw persistenceWriteFailure("delete process template items", deletedItemRows, items.size());
        }
        int deletedTemplateRows = projectProcessTemplateMapper.deleteById(id);
        if (deletedTemplateRows != 1) {
            throw persistenceWriteFailure("delete process template", deletedTemplateRows, 1);
        }
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project_process_template")
                .bizId(id)
                .actionType("process_template_delete")
                .actionName("删除工序模板")
                .reason(normalizedReason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(Collections.singletonMap("deleted", true))
                .build());
    }

    @Override
    public ProjectProcessTemplateDO validateProcessTemplate(Long id) {
        ProjectProcessTemplateDO template = projectProcessTemplateMapper.selectById(id);
        if (template == null) {
            throw exception(PROCESS_TEMPLATE_NOT_EXISTS);
        }
        return template;
    }

    private ProjectProcessTemplateDO validateProcessTemplateForUpdate(Long id) {
        ProjectProcessTemplateDO template = projectProcessTemplateMapper.selectByIdForUpdate(id);
        if (template == null) {
            throw exception(PROCESS_TEMPLATE_NOT_EXISTS);
        }
        return template;
    }

    private void validateTemplateCodeUnique(Long id, String templateCode) {
        ProjectProcessTemplateDO template = projectProcessTemplateMapper.selectByTemplateCode(templateCode);
        if (template == null) {
            return;
        }
        if (id == null || ObjectUtil.notEqual(template.getId(), id)) {
            throw exception(PROCESS_TEMPLATE_CODE_DUPLICATE);
        }
    }

    private void validateItemNotEmpty(List<?> items) {
        if (CollUtil.isEmpty(items)) {
            throw exception(PROCESS_TEMPLATE_ITEM_EMPTY);
        }
    }

    private void validateItemWeights(List<ProjectProcessTemplateSaveReqVO.Item> items) {
        int index = 0;
        for (ProjectProcessTemplateSaveReqVO.Item item : items) {
            BigDecimal weightPercent = item.getWeightPercent();
            if (weightPercent == null || weightPercent.compareTo(MIN_WEIGHT) < 0
                    || weightPercent.compareTo(MAX_WEIGHT) > 0) {
                throw exception(PROCESS_TEMPLATE_WEIGHT_INVALID);
            }
            ProjectProcessPlanPolicy.validate(item.getInitialLaborAmount(), item.getTargetQty(),
                    item.getPlanStartDate(), item.getPlanFinishDate(), "工序模板第" + (++index) + "行保存");
        }
    }

    private List<ProjectProcessTemplateItemDO> buildItemList(List<ProjectProcessTemplateSaveReqVO.Item> items) {
        return items.stream().map(item -> {
            ProjectProcessTemplateItemDO itemDO = BeanUtils.toBean(item, ProjectProcessTemplateItemDO.class);
            itemDO.setId(null);
            BigDecimal rate = ProjectTaxMoney.rate(item.getTaxRate(), "工序模板工费保存失败");
            itemDO.setTaxRate(rate);
            itemDO.setNetInitialLaborAmount(ProjectTaxMoney.net(item.getInitialLaborAmount(), rate));
            return itemDO;
        }).collect(Collectors.toList());
    }

    private Map<String, Object> buildDeleteSnapshot(ProjectProcessTemplateDO template,
            List<ProjectProcessTemplateItemDO> items) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", template.getId());
        snapshot.put("templateCode", template.getTemplateCode());
        snapshot.put("templateName", template.getTemplateName());
        snapshot.put("enabled", template.getEnabled());
        snapshot.put("remark", template.getRemark());
        snapshot.put("items", items.stream().map(this::buildItemSnapshot).collect(Collectors.toList()));
        return snapshot;
    }

    private Map<String, Object> buildItemSnapshot(ProjectProcessTemplateItemDO item) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", item.getId());
        snapshot.put("templateId", item.getTemplateId());
        snapshot.put("processCode", item.getProcessCode());
        snapshot.put("processName", item.getProcessName());
        snapshot.put("sortNo", item.getSortNo());
        snapshot.put("weightPercent", item.getWeightPercent());
        snapshot.put("initialLaborAmount", item.getInitialLaborAmount());
        snapshot.put("taxRate", item.getTaxRate());
        snapshot.put("netInitialLaborAmount", item.getNetInitialLaborAmount());
        snapshot.put("targetQty", item.getTargetQty());
        snapshot.put("planStartDate", item.getPlanStartDate());
        snapshot.put("planFinishDate", item.getPlanFinishDate());
        snapshot.put("defaultOwnerDeptId", item.getDefaultOwnerDeptId());
        snapshot.put("defaultOwnerUserId", item.getDefaultOwnerUserId());
        snapshot.put("remark", item.getRemark());
        return snapshot;
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId must not be null");
        }
    }

    private String normalizeRequiredReason(String reason) {
        String normalizedReason = trimUnicodeWhitespace(reason);
        if (normalizedReason == null || normalizedReason.isEmpty()) {
            throw new IllegalArgumentException("reason must not be blank");
        }
        if (normalizedReason.codePointCount(0, normalizedReason.length()) > REASON_MAX_LENGTH) {
            throw new IllegalArgumentException("reason cannot exceed 500 characters");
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

    @Override
    public ProjectProcessTemplateDO getProcessTemplate(Long id) {
        return projectProcessTemplateMapper.selectById(id);
    }

    @Override
    public List<ProjectProcessTemplateItemDO> getProcessTemplateItemList(Long templateId) {
        return projectProcessTemplateItemMapper.selectListByTemplateId(templateId);
    }

    @Override
    public PageResult<ProjectProcessTemplateDO> getProcessTemplatePage(ProjectProcessTemplatePageReqVO pageReqVO) {
        return projectProcessTemplateMapper.selectPage(pageReqVO);
    }

}
