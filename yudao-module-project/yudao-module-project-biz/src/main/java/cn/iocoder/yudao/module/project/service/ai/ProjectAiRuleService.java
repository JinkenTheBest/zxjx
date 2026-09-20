package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiRulePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiRuleSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiRuleDefDO;

import javax.validation.Valid;
import java.util.List;

public interface ProjectAiRuleService {

    Long createRule(@Valid ProjectAiRuleSaveReqVO createReqVO);

    void updateRule(@Valid ProjectAiRuleSaveReqVO updateReqVO);

    void deleteRule(Long id, Long operatorUserId, String reason);

    ProjectAiRuleDefDO getRule(Long id);

    PageResult<ProjectAiRuleDefDO> getRulePage(ProjectAiRulePageReqVO pageReqVO);

    List<ProjectAiRuleDefDO> getEnabledRules(String bizObject, String analysisType);

}
