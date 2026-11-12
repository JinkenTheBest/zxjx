package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectInboundReversalDO;
import org.apache.ibatis.annotations.*;
import java.util.List;

/** 申请内部持久化；来源访问授权由原单Mapper完成，所有读取显式限定当前租户。 */
@Mapper
public interface ProjectInboundReversalMapper extends BaseMapperX<ProjectInboundReversalDO> {
    @Select("SELECT * FROM project_inbound_reversal WHERE tenant_id=#{tenantId} AND request_key=#{key} FOR UPDATE")
    ProjectInboundReversalDO lockByKey(@Param("tenantId") Long tenantId,@Param("key") String key);
    @Select("SELECT * FROM project_inbound_reversal WHERE tenant_id=#{tenantId} AND id=#{id}")
    ProjectInboundReversalDO find(@Param("tenantId") Long tenantId,@Param("id") Long id);
    @Select("SELECT * FROM project_inbound_reversal WHERE tenant_id=#{tenantId} AND id=#{id} FOR UPDATE")
    ProjectInboundReversalDO lock(@Param("tenantId") Long tenantId,@Param("id") Long id);
    @Select("SELECT * FROM project_inbound_reversal WHERE tenant_id=#{tenantId} AND source_type=#{type} AND source_document_id=#{id} FOR UPDATE")
    List<ProjectInboundReversalDO> lockSource(@Param("tenantId") Long tenantId,@Param("type") String type,@Param("id") Long id);

    @Select("SELECT * FROM project_inbound_reversal WHERE tenant_id=#{tenantId} AND deleted=0 AND process_instance_id=#{instanceId}")
    ProjectInboundReversalDO findByProcessInstance(@Param("tenantId") Long tenantId, @Param("instanceId") String instanceId);

    @Select("SELECT * FROM project_inbound_reversal WHERE tenant_id=#{tenantId} AND deleted=0 AND source_type=#{type} AND source_document_id=#{id} ORDER BY submit_time,id")
    List<ProjectInboundReversalDO> history(@Param("tenantId") Long tenantId, @Param("type") String type, @Param("id") Long id);

    @Select("SELECT DISTINCT process_definition_key FROM project_inbound_reversal WHERE tenant_id=#{tenantId} AND deleted=0 AND process_instance_id IS NOT NULL ORDER BY process_definition_key")
    List<String> savedProcessKeys(@Param("tenantId") Long tenantId);
}
