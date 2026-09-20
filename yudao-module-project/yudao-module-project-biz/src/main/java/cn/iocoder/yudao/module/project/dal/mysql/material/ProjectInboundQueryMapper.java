package cn.iocoder.yudao.module.project.dal.mysql.material;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectInboundPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectInboundRespVO;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
/** Both source tables remain visible to tenant and project data-permission interceptors. */
@Mapper
public interface ProjectInboundQueryMapper {
    @Select("<script>"
            + "SELECT i.id, 'acceptance' AS inbound_type, CONVERT(i.inbound_no USING utf8mb4) COLLATE utf8mb4_unicode_ci AS inbound_no, i.project_id, i.inbound_date, CONVERT(i.status USING utf8mb4) COLLATE utf8mb4_unicode_ci AS status, i.total_qty, i.create_time, i.confirm_time, i.confirm_user_id, CONVERT(i.remark USING utf8mb4) COLLATE utf8mb4_unicode_ci AS remark, CONVERT(i.delivery_unit USING utf8mb4) COLLATE utf8mb4_unicode_ci AS delivery_unit, CONVERT(i.warehouse_code USING utf8mb4) COLLATE utf8mb4_unicode_ci AS warehouse_code, CONVERT(i.warehouse_name USING utf8mb4) COLLATE utf8mb4_unicode_ci AS warehouse_name, NULL AS plan_approval_id, NULL AS plan_no FROM project_product_inbound i WHERE i.deleted = 0 AND i.tenant_id = #{tenantId} "
            + "<if test=\"req.inboundType != null and req.inboundType != 'acceptance'\"> AND 1 = 0 </if> "
            + "<if test=\"req.projectId != null\"> AND i.project_id = #{req.projectId} </if> "
            + "<if test=\"req.inboundNo != null and req.inboundNo != ''\"> AND i.inbound_no LIKE CONCAT('%', #{req.inboundNo}, '%') </if> "
            + "<if test=\"req.status != null and req.status != ''\"> AND i.status = #{req.status} </if> "
            + "<if test=\"req.deliveryUnit != null and req.deliveryUnit != ''\"> AND i.delivery_unit LIKE CONCAT('%', #{req.deliveryUnit}, '%') </if> "
            + "UNION ALL "
            + "SELECT i.id, 'purchase' AS inbound_type, CONVERT(i.inbound_no USING utf8mb4) COLLATE utf8mb4_unicode_ci AS inbound_no, i.project_id, i.inbound_date, CONVERT(i.status USING utf8mb4) COLLATE utf8mb4_unicode_ci AS status, i.total_qty, i.create_time, i.confirm_time, i.confirm_user_id, CONVERT(i.remark USING utf8mb4) COLLATE utf8mb4_unicode_ci AS remark, NULL AS delivery_unit, 'default' AS warehouse_code, '默认仓库' AS warehouse_name, i.plan_approval_id, CONVERT(i.plan_no USING utf8mb4) COLLATE utf8mb4_unicode_ci AS plan_no FROM project_purchase_inbound i WHERE i.deleted = 0 AND i.tenant_id = #{tenantId} "
            + "<if test=\"req.inboundType != null and req.inboundType != 'purchase'\"> AND 1 = 0 </if> "
            + "<if test=\"req.projectId != null\"> AND i.project_id = #{req.projectId} </if> "
            + "<if test=\"req.inboundNo != null and req.inboundNo != ''\"> AND i.inbound_no LIKE CONCAT('%', #{req.inboundNo}, '%') </if> "
            + "<if test=\"req.status != null and req.status != ''\"> AND i.status = #{req.status} </if> "
            + "<if test=\"req.deliveryUnit != null and req.deliveryUnit != ''\"> AND 1 = 0 </if>  ORDER BY create_time DESC, id DESC, inbound_type ASC</script>")
    IPage<ProjectInboundRespVO> selectPage(IPage<ProjectInboundRespVO> page,
            @Param("req") ProjectInboundPageReqVO req, @Param("tenantId") Long tenantId);
}
