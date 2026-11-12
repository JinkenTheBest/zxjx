package cn.iocoder.yudao.module.project.dal.mysql.labor;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectProcessLaborDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.*;
@Mapper
public interface ProjectProcessLaborMapper extends BaseMapperX<ProjectProcessLaborDO> {
 default ProjectProcessLaborDO selectByRequest(Long taskId,Long operatorId,String requestId) {
  return selectOne(new LambdaQueryWrapperX<ProjectProcessLaborDO>().eq(ProjectProcessLaborDO::getProcessTaskId,taskId)
   .eq(ProjectProcessLaborDO::getKind,"additional").eq(ProjectProcessLaborDO::getOperatorUserId,operatorId)
   .eq(ProjectProcessLaborDO::getRequestId,requestId).last("FOR UPDATE"));
 }
 // 当前读不能附带ORDER BY：现有租户SQL解析器会将FOR UPDATE错误前移。需要排序由消费方在内存完成。
 default List<ProjectProcessLaborDO> selectByTaskId(Long taskId) {
  return selectList(new LambdaQueryWrapperX<ProjectProcessLaborDO>().eq(ProjectProcessLaborDO::getProcessTaskId,taskId).last("FOR UPDATE"));
 }
 // 当前读不能附带ORDER BY：现有租户SQL解析器会将FOR UPDATE错误前移。需要排序由消费方在内存完成。
 default List<ProjectProcessLaborDO> selectByTaskIds(Collection<Long> ids) {
  return ids.isEmpty()?Collections.emptyList():selectList(new LambdaQueryWrapperX<ProjectProcessLaborDO>().in(ProjectProcessLaborDO::getProcessTaskId,ids));
 }
 default List<ProjectProcessLaborDO> selectByHistoryIds(Collection<Long> ids) {
  return ids.isEmpty()?Collections.emptyList():selectList(new LambdaQueryWrapperX<ProjectProcessLaborDO>().in(ProjectProcessLaborDO::getDispatchHistoryId,ids));
 }
}
