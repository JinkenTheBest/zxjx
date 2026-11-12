package cn.iocoder.yudao.module.project.dal.mysql.contract;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Project contract mapper.
 */
@Mapper
public interface ProjectContractMapper extends BaseMapperX<ProjectContractDO> {

    default ProjectContractDO selectByContractNo(String contractNo) {
        return selectOne(ProjectContractDO::getContractNo, contractNo);
    }

    default ProjectContractDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectContractDO::getId, id);
    }

    default PageResult<ProjectContractDO> selectPage(ProjectContractPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectContractDO>()
                .likeIfPresent(ProjectContractDO::getContractNo, reqVO.getContractNo())
                .eqIfPresent(ProjectContractDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ProjectContractDO::getCustomerId, reqVO.getCustomerId())
                .orderByDesc(ProjectContractDO::getId));
    }

    /**
     * Page the union of visible associated contracts and unbound contracts.
     * Each branch is paged and counted by the database; the unbound branch ignores
     * data permission only while proving that no tenant project association exists.
     */
    default PageResult<ProjectContractDO> selectPageByProjectAccess(ProjectContractPageReqVO reqVO) {
        int pageNo = reqVO.getPageNo() == null ? 1 : reqVO.getPageNo();
        int pageSize = reqVO.getPageSize() == null ? 10 : reqVO.getPageSize();
        long requestedRows = (long) pageNo * pageSize;
        int queryPageSize = requestedRows >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) requestedRows;

        List<Long> visibleIds = selectVisibleContractIds(reqVO.getContractNo(), reqVO.getStatus(), reqVO.getCustomerId(),
                0, queryPageSize);
        List<Long> unboundIds = DataPermissionUtils.executeIgnore(
                () -> selectUnboundContractIds(reqVO.getContractNo(), reqVO.getStatus(), reqVO.getCustomerId(), 0, queryPageSize));
        List<Long> merged = new ArrayList<>(visibleIds.size() + unboundIds.size());
        merged.addAll(visibleIds);
        merged.addAll(unboundIds);
        merged.sort(Comparator.nullsLast(Comparator.reverseOrder()));

        int fromIndex = (int) Math.min((long) (pageNo - 1) * pageSize, merged.size());
        int toIndex = Math.min(fromIndex + pageSize, merged.size());
        List<Long> pageIds = merged.subList(fromIndex, toIndex);
        List<ProjectContractDO> contracts = pageIds.isEmpty() ? new ArrayList<>()
                : selectList(new QueryWrapper<ProjectContractDO>().in("id", pageIds).orderByDesc("id"));
        return new PageResult<>(contracts,
                selectVisibleContractCount(reqVO.getContractNo(), reqVO.getStatus(), reqVO.getCustomerId())
                        + DataPermissionUtils.executeIgnore(
                        () -> selectUnboundContractCount(reqVO.getContractNo(), reqVO.getStatus(), reqVO.getCustomerId())));
    }

    @Select("<script>"
            + "SELECT DISTINCT pc.id FROM project_contract pc "
            + "INNER JOIN project_base visible_project ON visible_project.contract_id = pc.id "
            + "AND visible_project.deleted = false "
            + "WHERE pc.deleted = false "
            + "<if test='contractNo != null and contractNo != \"\"'>AND pc.contract_no LIKE CONCAT('%', #{contractNo}, '%')</if> "
            + "<if test='status != null and status != \"\"'>AND pc.status = #{status}</if> "
            + "<if test='customerId != null'>AND pc.customer_id = #{customerId}</if> "
            + "ORDER BY pc.id DESC LIMIT #{offset}, #{limit}"
            + "</script>")
    List<Long> selectVisibleContractIds(@Param("contractNo") String contractNo, @Param("status") String status, @Param("customerId") Long customerId,
                                        @Param("offset") long offset, @Param("limit") int limit);

    @Select("<script>"
            + "SELECT DISTINCT pc.id FROM project_contract pc "
            + "LEFT JOIN project_base associated_project ON associated_project.contract_id = pc.id "
            + "AND associated_project.deleted = false "
            + "WHERE pc.deleted = false AND associated_project.id IS NULL "
            + "<if test='contractNo != null and contractNo != \"\"'>AND pc.contract_no LIKE CONCAT('%', #{contractNo}, '%')</if> "
            + "<if test='status != null and status != \"\"'>AND pc.status = #{status}</if> "
            + "<if test='customerId != null'>AND pc.customer_id = #{customerId}</if> "
            + "ORDER BY pc.id DESC LIMIT #{offset}, #{limit}"
            + "</script>")
    List<Long> selectUnboundContractIds(@Param("contractNo") String contractNo, @Param("status") String status, @Param("customerId") Long customerId,
                                        @Param("offset") long offset, @Param("limit") int limit);

    @Select("<script>"
            + "SELECT COUNT(DISTINCT pc.id) FROM project_contract pc "
            + "INNER JOIN project_base visible_project ON visible_project.contract_id = pc.id "
            + "AND visible_project.deleted = false "
            + "WHERE pc.deleted = false "
            + "<if test='contractNo != null and contractNo != \"\"'>AND pc.contract_no LIKE CONCAT('%', #{contractNo}, '%')</if> "
            + "<if test='status != null and status != \"\"'>AND pc.status = #{status}</if> "
            + "<if test='customerId != null'>AND pc.customer_id = #{customerId}</if> "
            + "</script>")
    long selectVisibleContractCount(@Param("contractNo") String contractNo, @Param("status") String status, @Param("customerId") Long customerId);

    @Select("<script>"
            + "SELECT COUNT(DISTINCT pc.id) FROM project_contract pc "
            + "LEFT JOIN project_base associated_project ON associated_project.contract_id = pc.id "
            + "AND associated_project.deleted = false "
            + "WHERE pc.deleted = false AND associated_project.id IS NULL "
            + "<if test='contractNo != null and contractNo != \"\"'>AND pc.contract_no LIKE CONCAT('%', #{contractNo}, '%')</if> "
            + "<if test='status != null and status != \"\"'>AND pc.status = #{status}</if> "
            + "<if test='customerId != null'>AND pc.customer_id = #{customerId}</if> "
            + "</script>")
    long selectUnboundContractCount(@Param("contractNo") String contractNo, @Param("status") String status, @Param("customerId") Long customerId);

    default int clearCustomerId(Long id) {
        return update(null, new LambdaUpdateWrapper<ProjectContractDO>()
                .eq(ProjectContractDO::getId, id).set(ProjectContractDO::getCustomerId, null));
    }

}
