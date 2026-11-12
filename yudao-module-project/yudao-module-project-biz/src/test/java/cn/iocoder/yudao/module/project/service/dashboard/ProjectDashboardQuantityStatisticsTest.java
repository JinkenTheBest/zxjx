package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 真实数量域和组装器；Mapper边界替身，不冒充数据库或HTTP联调。 */
class ProjectDashboardQuantityStatisticsTest {
    ProjectDashboardServiceImpl service; ProjectProcessTaskMapper tasks;
    ProjectWorkReportMapper reports; ProjectBaseMapper projects;
    List<ProjectProcessTaskDO> taskRows; List<ProjectWorkReportDO> visible,all;
    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(1L);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "dashboard-quantity"),
                ProjectProcessTaskDO.class);
        tasks=mock(ProjectProcessTaskMapper.class,CALLS_REAL_METHODS);
        reports=mock(ProjectWorkReportMapper.class);projects=mock(ProjectBaseMapper.class);
        taskRows=new ArrayList<>(Arrays.asList(task(10,1,"10","finished"),task(11,2,"100","in_progress")));
        all=new ArrayList<>(Arrays.asList(report(1,10,1,101,201,"3"),report(2,10,1,102,202,"2"),report(3,11,2,102,202,"20")));
        visible=new ArrayList<>(all);
        when(tasks.selectList(any(Wrapper.class))).thenAnswer(i->taskRows);
        when(reports.selectListForDashboardWorkHours("normal")).thenAnswer(i->visible);
        when(reports.selectEffectiveForQuantity(anyList(),eq(false))).thenAnswer(i->{List<Long> ids=i.getArgument(0);List<ProjectWorkReportDO> rows=new ArrayList<>();for(ProjectWorkReportDO row:all)if(ids.contains(row.getProcessTaskId()))rows.add(row);return rows;});
        when(projects.selectListForDashboardWorkHourProjects(anyList())).thenReturn(Arrays.asList(
                ProjectBaseDO.builder().id(1L).projectCode("P1").projectName("项目一").build(),
                ProjectBaseDO.builder().id(2L).projectCode("P2").projectName("项目二").build()));
        service=new ProjectDashboardServiceImpl();ReflectionTestUtils.setField(service,"projectProcessTaskMapper",tasks);
        ReflectionTestUtils.setField(service,"projectWorkReportMapper",reports);ReflectionTestUtils.setField(service,"projectBaseMapper",projects);
        ProjectWorkReportQuantityService quantities=new ProjectWorkReportQuantityService();ReflectionTestUtils.setField(quantities,"reportMapper",reports);
        ReflectionTestUtils.setField(service,"quantityService",quantities);
    }
    @AfterEach void clear(){TenantContextHolder.clear();}
    @Test void historicalGroupsRemainSeparateFromWholeTaskFacts() {
        JsonNode result=json(service.getWorkHours());assertEquals(2,result.path("projectWorkHoursList").size());
        JsonNode users=result.path("userWorkHoursList");assertEquals(3,users.size());
        JsonNode a=find(users,"userId","101","processTaskId","10");
        JsonNode b=find(users,"userId","102","processTaskId","10");
        decimal(a,"groupReportedQty","3");decimal(b,"groupReportedQty","2");
        for(JsonNode row:Arrays.asList(a,b)){decimal(row,"targetQty","10");decimal(row,"taskReportedQty","5");decimal(row,"taskProgressPercent","50");assertTrue(row.get("quantityError").isNull());}
        assertEquals(3,result.path("deptWorkHoursList").size());assertFalse(result.toString().contains("workHours"));assertFalse(result.has("totalWorkHours"));
    }
    @Test void visibleContributionsDoNotExposeOtherPeopleButTaskTotalIsComplete() {
        visible=Collections.singletonList(all.get(0));taskRows=Collections.singletonList(taskRows.get(0));
        JsonNode result=json(service.getWorkHours());assertEquals(1,result.path("userWorkHoursList").size());
        JsonNode row=result.path("userWorkHoursList").get(0);assertEquals("101",row.path("userId").asText());
        decimal(row,"groupReportedQty","3");decimal(row,"taskReportedQty","5");decimal(row,"taskProgressPercent","50");
        verify(reports).selectEffectiveForQuantity(Collections.singletonList(10L),false);
    }
    @Test void invalidTargetIsExplicitAndDoesNotInventZero() {
        taskRows.get(0).setTargetQty(null);JsonNode row=json(service.getWorkHours()).path("userWorkHoursList").get(0);
        assertTrue(row.path("quantityError").asText().contains("目标"));assertTrue(row.path("targetQty").isNull());assertTrue(row.path("taskReportedQty").isNull());assertTrue(row.path("taskProgressPercent").isNull());
    }
    @Test void missingHistoricalQuantityDoesNotBecomeZero() {
        all.get(1).setCompletedQty(null);JsonNode row=json(service.getWorkHours()).path("projectWorkHoursList").get(0);
        assertTrue(row.path("quantityError").asText().contains("数量"));assertTrue(row.path("taskReportedQty").isNull());assertTrue(row.path("taskProgressPercent").isNull());
    }
    @Test void identicalProcessNamesAcrossProjectsRemainTwoTasks() {
        all.get(2).setCompletedQty(new BigDecimal("100"));JsonNode result=json(service.getCapacityStats());
        assertEquals(2,result.path("processList").size());assertEquals(2,result.path("taskCount").asInt());assertEquals(1,result.path("finishedTaskCount").asInt());
        JsonNode second=find(result.path("processList"),"processTaskId","11","projectId","2");decimal(second,"taskProgressPercent","100");assertEquals(0,second.path("finishedTaskCount").asInt());
        assertFalse(result.has("targetQty"));assertFalse(result.has("taskProgressPercent"));assertFalse(result.has("workHours"));
    }
    @Test void highPrecisionQuantitiesAndIdsStayExact() {
        long id=9007199254740993L;taskRows=Collections.singletonList(task(id,1,"0.0003","in_progress"));all=Collections.singletonList(report(1,id,1,101,201,"0.0001"));visible=all;
        JsonNode row=json(service.getWorkHours()).path("projectWorkHoursList").get(0);
        assertTrue(row.path("processTaskId").isTextual());assertEquals(Long.toString(id),row.path("processTaskId").asText());decimal(row,"taskProgressPercent","33.3333");decimal(row,"groupReportedQty","0.0001");
    }
    @Test void emptyReportsHaveNoFabricatedQuantityTotals() {
        visible=Collections.emptyList();all=visible;taskRows=Collections.emptyList();JsonNode result=json(service.getWorkHours());
        assertEquals(0,result.path("reportCount").asInt());assertEquals(0,result.path("projectWorkHoursList").size());assertFalse(result.has("totalWorkHours"));assertFalse(result.has("totalQuantity"));
    }
    @Test void mismatchedTaskProjectFailsExplicitly() {
        all.get(0).setProjectId(99L);assertTrue(assertThrows(ServiceException.class,()->service.getWorkHours()).getMessage().contains("数量统计"));
    }
    @Test void missingTaskFactFailsRatherThanDroppingHistoricalGroup() {
        taskRows=Collections.emptyList();assertTrue(assertThrows(ServiceException.class,()->service.getWorkHours()).getMessage().contains("工序"));
    }
    @Test void infrastructureFailureBecomesChineseBusinessFailure() {
        when(reports.selectListForDashboardWorkHours("normal")).thenThrow(new IllegalStateException("raw sql"));
        ServiceException e=assertThrows(ServiceException.class,()->service.getWorkHours());assertTrue(e.getMessage().contains("数量统计"));assertFalse(e.getMessage().contains("raw sql"));
    }
    @Test @SuppressWarnings({"rawtypes", "unchecked"})
    void authorizedProjectionIsTenantScopedAndDoesNotReadAssigneeDetails() {
        Object previous=DataPermissionContextHolder.get();
        doAnswer(call->{
            AbstractWrapper query=call.getArgument(0);
            assertTrue(query.getSqlSegment().contains("tenant_id"));
            assertTrue(query.getSqlSegment().contains("id IN"));
            assertTrue(query.getParamNameValuePairs().containsValue(1L));
            assertTrue(query.getParamNameValuePairs().containsValue(10L));
            assertTrue(query.getSqlSelect().contains("target_qty"));
            assertFalse(query.getSqlSelect().contains("owner_user_id"));
            assertFalse(query.getSqlSegment().contains("FOR UPDATE"));
            assertFalse(DataPermissionContextHolder.get().enable());
            return Collections.singletonList(taskRows.get(0));
        }).when(tasks).selectList(any(Wrapper.class));
        assertEquals(1,tasks.selectQuantityFactsByAuthorizedReportTaskIds(Collections.singletonList(10L)).size());
        assertSame(previous,DataPermissionContextHolder.get());
    }
    @Test @SuppressWarnings({"rawtypes", "unchecked"})
    void projectionFailureRestoresPermissionContext() {
        Object previous=DataPermissionContextHolder.get();
        doThrow(new IllegalStateException("database failure")).when(tasks).selectList(any(Wrapper.class));
        assertThrows(IllegalStateException.class,()->tasks.selectQuantityFactsByAuthorizedReportTaskIds(Collections.singletonList(10L)));
        assertSame(previous,DataPermissionContextHolder.get());
    }
    private JsonNode json(Object value){return new ObjectMapper().valueToTree(value);}
    private JsonNode find(JsonNode rows,String key,String value,String key2,String value2){for(JsonNode row:rows)if(value.equals(row.path(key).asText())&&value2.equals(row.path(key2).asText()))return row;fail("缺少真实分组/工序行 "+key+"="+value);return null;}
    private void decimal(JsonNode row,String key,String expected){assertTrue(row.path(key).isTextual(),key+"必须精确字符串");assertEquals(0,new BigDecimal(expected).compareTo(new BigDecimal(row.get(key).asText())));}
    private ProjectProcessTaskDO task(long id,long project,String target,String status){ProjectProcessTaskDO t=ProjectProcessTaskDO.builder().id(id).projectId(project).processCode("WELD").processName("焊接").targetQty(new BigDecimal(target)).status(status).sortNo((int)(id%100)).ownerUserId(102L).build();t.setTenantId(1L);return t;}
    private ProjectWorkReportDO report(long id,long task,long project,long user,long dept,String qty){ProjectWorkReportDO r=ProjectWorkReportDO.builder().id(id).processTaskId(task).projectId(project).reportUserId(user).reportDeptId(dept).completedQty(new BigDecimal(qty)).workHours(new BigDecimal("999")).status("normal").build();r.setTenantId(1L);return r;}
}
