package cn.iocoder.yudao.module.project.dal.mysql.cost;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostRevisionDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

@Mapper
public interface ProjectCostRevisionMapper extends BaseMapperX<ProjectCostRevisionDO> {
    default ProjectCostRevisionDO selectByRevisionKey(String key) {
        return selectOneForUpdate(ProjectCostRevisionDO::getRevisionKey, key);
    }

    default ProjectCostRevisionDO selectLatestByLedgerId(Long ledgerId) {
        return selectOne(new LambdaQueryWrapperX<ProjectCostRevisionDO>()
                .eq(ProjectCostRevisionDO::getLedgerId, ledgerId)
                .orderByDesc(ProjectCostRevisionDO::getId).last("LIMIT 1"));
    }

    default List<ProjectCostRevisionDO> selectLatestByLedgerIds(Collection<Long> ledgerIds) {
        return ledgerIds.isEmpty() ? Collections.emptyList() : selectLatestRevisions(ledgerIds);
    }

    @Select({"<script>",
            "SELECT r.* FROM project_cost_revision r WHERE r.deleted = 0 AND r.id IN (",
            "SELECT MAX(h.id) FROM project_cost_revision h WHERE h.deleted = 0 AND h.ledger_id IN",
            "<foreach collection='ledgerIds' item='ledgerId' open='(' separator=',' close=')'>",
            "#{ledgerId}",
            "</foreach>",
            "GROUP BY h.ledger_id)",
            "</script>"})
    List<ProjectCostRevisionDO> selectLatestRevisions(@Param("ledgerIds") Collection<Long> ledgerIds);
}
