package cn.iocoder.yudao.module.project.dal.mysql.ai;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiQwenCredentialDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

/**
 * Tenant-bound Qwen connection persistence.
 */
@Mapper
public interface ProjectAiQwenCredentialMapper extends BaseMapperX<ProjectAiQwenCredentialDO> {

    default ProjectAiQwenCredentialDO selectByTenantId(Long tenantId) {
        if (!isCurrentTenant(tenantId)) {
            return null;
        }
        return selectByTenantIdSql(tenantId);
    }

    default int saveConfiguration(ProjectAiQwenCredentialDO configuration) {
        assertCurrentTenant(configuration == null ? null : configuration.getTenantId());
        return saveConfigurationSql(configuration);
    }

    @Select("SELECT id, tenant_id, api_key, api_host, chat_model, embedding_model, creator, create_time, updater, update_time, deleted "
            + "FROM project_ai_qwen_credential "
            + "WHERE tenant_id = #{tenantId} AND deleted = 0 LIMIT 1")
    @InterceptorIgnore(tenantLine = "true", dataPermission = "true")
    @Results(id = "projectAiQwenCredentialResult", value = {
            @Result(column = "id", property = "id", id = true),
            @Result(column = "tenant_id", property = "tenantId"),
            @Result(column = "api_key", property = "apiKey"),
            @Result(column = "api_host", property = "apiHost"),
            @Result(column = "chat_model", property = "chatModel"),
            @Result(column = "embedding_model", property = "embeddingModel"),
            @Result(column = "creator", property = "creator"),
            @Result(column = "create_time", property = "createTime"),
            @Result(column = "updater", property = "updater"),
            @Result(column = "update_time", property = "updateTime"),
            @Result(column = "deleted", property = "deleted")
    })
    ProjectAiQwenCredentialDO selectByTenantIdSql(@Param("tenantId") Long tenantId);

    @Insert("INSERT INTO project_ai_qwen_credential (tenant_id, api_key, api_host, chat_model, embedding_model, deleted) "
            + "VALUES (#{configuration.tenantId}, #{configuration.apiKey}, #{configuration.apiHost}, "
            + "#{configuration.chatModel}, #{configuration.embeddingModel}, 0) "
            + "ON DUPLICATE KEY UPDATE api_key = VALUES(api_key), api_host = VALUES(api_host), "
            + "chat_model = VALUES(chat_model), embedding_model = VALUES(embedding_model), "
            + "deleted = 0, update_time = CURRENT_TIMESTAMP")
    @InterceptorIgnore(tenantLine = "true", dataPermission = "true")
    int saveConfigurationSql(@Param("configuration") ProjectAiQwenCredentialDO configuration);

    default boolean isCurrentTenant(Long tenantId) {
        return tenantId != null && tenantId.equals(TenantContextHolder.getRequiredTenantId());
    }

    default void assertCurrentTenant(Long tenantId) {
        if (!isCurrentTenant(tenantId)) {
            throw new IllegalArgumentException("credential tenant does not match current tenant");
        }
    }

}
