package cn.iocoder.yudao.module.project.dal.mysql.purchase;

import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundCompanySourcePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundCompanySourceRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 仅供公司采购入库服务读取来源事实；所有查询明确收敛到本租户的合法公司采购。 */
@Mapper
public interface ProjectPurchaseInboundCompanySourceMapper {
    String ORIGINAL_COMPANY_SOURCE = " FROM project_plan_approval p WHERE p.tenant_id = #{tenantId} AND p.deleted = 0"
            + " AND LOWER(TRIM(p.plan_type)) IN ('purchase', '采购')"
            + " AND EXISTS (SELECT 1 FROM project_plan_purchase_item s WHERE s.plan_approval_id = p.id"
            + " AND s.tenant_id = p.tenant_id AND s.deleted = 0 AND HEX(s.owner_type) = HEX('COMPANY') AND s.project_id IS NULL)";
    String COMPANY_SOURCE = ORIGINAL_COMPANY_SOURCE + " AND HEX(p.status) = HEX('approved')";
    String PENDING_INBOUND_ITEMS = " AND EXISTS (SELECT 1 FROM project_plan_purchase_item s"
            + " WHERE s.plan_approval_id = p.id AND s.tenant_id = p.tenant_id AND s.deleted = 0"
            + " AND s.qty > COALESCE((SELECT SUM(i.qty) FROM project_purchase_inbound_item i"
            + " JOIN project_purchase_inbound h ON h.id = i.inbound_id AND h.tenant_id = i.tenant_id"
            + " WHERE i.plan_item_id = s.id AND i.tenant_id = s.tenant_id AND i.deleted = 0"
            + " AND h.plan_approval_id = s.plan_approval_id AND h.deleted = 0 AND h.status = 'confirmed'"
            + " AND (h.project_id = s.project_id OR (h.project_id IS NULL AND s.project_id IS NULL))), 0))";

    @Select("SELECT p.id, p.plan_no, p.plan_type, p.status" + ORIGINAL_COMPANY_SOURCE + " AND p.id = #{id}")
    ProjectPlanApprovalDO selectOriginal(@Param("id") Long id, @Param("tenantId") Long tenantId);

    @Select("SELECT p.id, p.plan_no, p.plan_type, p.status" + ORIGINAL_COMPANY_SOURCE + " AND p.id = #{id} FOR UPDATE")
    ProjectPlanApprovalDO selectOriginalForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);

    @Select("SELECT p.id, p.plan_no, p.plan_type, p.status" + COMPANY_SOURCE + " AND p.id = #{id} FOR UPDATE")
    ProjectPlanApprovalDO selectApprovedForUpdate(@Param("id") Long id, @Param("tenantId") Long tenantId);

    @Select("<script>SELECT p.id, p.plan_no" + COMPANY_SOURCE + PENDING_INBOUND_ITEMS
            + " <if test=\"req.planNo != null and req.planNo != ''\"> AND p.plan_no LIKE CONCAT('%', #{req.planNo}, '%') </if>"
            + " ORDER BY p.id DESC</script>")
    IPage<ProjectPurchaseInboundCompanySourceRespVO> selectPage(IPage<ProjectPurchaseInboundCompanySourceRespVO> page,
            @Param("req") ProjectPurchaseInboundCompanySourcePageReqVO req, @Param("tenantId") Long tenantId);
}
