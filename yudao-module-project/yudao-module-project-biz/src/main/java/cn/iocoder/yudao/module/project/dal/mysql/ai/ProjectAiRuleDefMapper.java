package cn.iocoder.yudao.module.project.dal.mysql.ai;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiRulePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiRuleDefDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * Project AI rule definition mapper.
 */
@Mapper
public interface ProjectAiRuleDefMapper extends BaseMapperX<ProjectAiRuleDefDO> {

    default ProjectAiRuleDefDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectAiRuleDefDO::getId, id);
    }

    default int updateByIdAndVersion(ProjectAiRuleDefDO rule, Long expectedVersion) {
        return updateByIdAndVersionSql(rule, TenantContextHolder.getRequiredTenantId(), expectedVersion);
    }

    default int softDeleteByIdAndVersion(Long id, Long expectedVersion) {
        return softDeleteByIdAndVersionSql(id, TenantContextHolder.getRequiredTenantId(), expectedVersion);
    }

    @Update("UPDATE project_ai_rule_def SET rule_code = #{rule.ruleCode}, rule_name = #{rule.ruleName}, "
            + "biz_object = #{rule.bizObject}, analysis_type = #{rule.analysisType}, "
            + "rule_type = #{rule.ruleType}, rule_config = #{rule.ruleConfig, "
            + "typeHandler=com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler}, "
            + "prompt_template = #{rule.promptTemplate}, enabled = #{rule.enabled}, sort_no = #{rule.sortNo}, "
            + "version = version + 1, update_time = CURRENT_TIMESTAMP "
            + "WHERE id = #{rule.id} AND tenant_id = #{tenantId} AND version = #{expectedVersion} AND deleted = 0")
    @InterceptorIgnore(tenantLine = "true", dataPermission = "true")
    int updateByIdAndVersionSql(@Param("rule") ProjectAiRuleDefDO rule, @Param("tenantId") Long tenantId,
                                @Param("expectedVersion") Long expectedVersion);

    @Update("UPDATE project_ai_rule_def SET deleted = b'1', version = version + 1, "
            + "update_time = CURRENT_TIMESTAMP "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND version = #{expectedVersion} AND deleted = 0")
    @InterceptorIgnore(tenantLine = "true", dataPermission = "true")
    int softDeleteByIdAndVersionSql(@Param("id") Long id, @Param("tenantId") Long tenantId,
                                    @Param("expectedVersion") Long expectedVersion);

    default PageResult<ProjectAiRuleDefDO> selectPage(ProjectAiRulePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectAiRuleDefDO>()
                .likeIfPresent(ProjectAiRuleDefDO::getRuleCode, reqVO.getRuleCode())
                .likeIfPresent(ProjectAiRuleDefDO::getRuleName, reqVO.getRuleName())
                .eqIfPresent(ProjectAiRuleDefDO::getBizObject, reqVO.getBizObject())
                .eqIfPresent(ProjectAiRuleDefDO::getAnalysisType, reqVO.getAnalysisType())
                .eqIfPresent(ProjectAiRuleDefDO::getRuleType, reqVO.getRuleType())
                .eqIfPresent(ProjectAiRuleDefDO::getEnabled, reqVO.getEnabled())
                .orderByAsc(ProjectAiRuleDefDO::getSortNo)
                .orderByDesc(ProjectAiRuleDefDO::getId));
    }

    default ProjectAiRuleDefDO selectByRuleCode(String ruleCode) {
        return selectOne(ProjectAiRuleDefDO::getRuleCode, ruleCode);
    }

    default List<ProjectAiRuleDefDO> selectListByBizObjectAndAnalysisType(String bizObject, String analysisType) {
        return selectList(new LambdaQueryWrapperX<ProjectAiRuleDefDO>()
                .eq(ProjectAiRuleDefDO::getBizObject, bizObject)
                .eq(ProjectAiRuleDefDO::getAnalysisType, analysisType)
                .eq(ProjectAiRuleDefDO::getEnabled, true)
                .orderByAsc(ProjectAiRuleDefDO::getSortNo)
                .orderByAsc(ProjectAiRuleDefDO::getId));
    }

}
