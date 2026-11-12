package cn.iocoder.yudao.module.project.service.stockcost;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.ProjectStockCostAdjustmentDO;
import cn.iocoder.yudao.module.project.dal.mysql.stockcost.ProjectStockCostAdjustmentProcessMapper;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectStockCostDraftDeleteTest {
    private final ProjectStockCostAdjustmentApplicationService service=new ProjectStockCostAdjustmentApplicationService();
    private final ProjectStockCostAdjustmentProcessMapper mapper=mock(ProjectStockCostAdjustmentProcessMapper.class);
    private final ProjectStockCostAdjustmentProcessGate gate=mock(ProjectStockCostAdjustmentProcessGate.class);
    @BeforeEach void setup(){TenantContextHolder.setTenantId(1L);ReflectionTestUtils.setField(service,"mapper",mapper);ReflectionTestUtils.setField(service,"gate",gate);}
    @AfterEach void clear(){TenantContextHolder.clear();}
    private ProjectStockCostAdjustmentDO draft(){ProjectStockCostAdjustmentDO a=new ProjectStockCostAdjustmentDO();a.setId(2L);a.setStatus("draft");a.setDeleted(false);return a;}
    @Test void deletesOnlyLockedDraftAndAuditsBeforeAfter(){
        ProjectStockCostAdjustmentDO a=draft();when(mapper.lock(1L,2L)).thenReturn(a);when(mapper.deleteDraft(1L,2L,"3")).thenReturn(1);
        service.deleteDraft(2L,3L);
        org.mockito.InOrder order=inOrder(gate,mapper);
        order.verify(gate).permit(3L,"update");order.verify(mapper).lock(1L,2L);order.verify(mapper).deleteDraft(1L,2L,"3");
        order.verify(gate).audit(eq(a),eq(3L),eq("stock_cost_delete"),eq("删除成本调整草稿"),argThat(m->Boolean.FALSE.equals(m.get("deleted"))),argThat(m->Boolean.TRUE.equals(m.get("deleted"))),isNull());
        assertTrue(a.getDeleted());
    }
    @Test void submittedRejectedAndPostedCannotBeDeleted(){
        for(String state:new String[]{"warehouse_pending","finance_pending","rejected","posted"}){
            ProjectStockCostAdjustmentDO a=draft();a.setStatus(state);when(mapper.lock(1L,2L)).thenReturn(a);
            assertTrue(assertThrows(ServiceException.class,()->service.deleteDraft(2L,3L)).getMessage().contains("仅未提交"));
        }
        verify(mapper,never()).deleteDraft(anyLong(),anyLong(),anyString());
    }
    @Test void processBindingOrSubmitTimeAlsoPreventsDeletion(){
        ProjectStockCostAdjustmentDO a=draft();a.setProcessInstanceId("instance");when(mapper.lock(1L,2L)).thenReturn(a);
        assertThrows(ServiceException.class,()->service.deleteDraft(2L,3L));
        a.setProcessInstanceId(null);a.setSubmitTime(LocalDateTime.now());assertThrows(ServiceException.class,()->service.deleteDraft(2L,3L));
        verify(mapper,never()).deleteDraft(anyLong(),anyLong(),anyString());
    }
    @Test void absentOrOtherTenantAndRepeatedDeletionFail(){
        assertTrue(assertThrows(ServiceException.class,()->service.deleteDraft(2L,3L)).getMessage().contains("不存在"));
        verify(mapper).lock(1L,2L);verify(mapper,never()).deleteDraft(anyLong(),anyLong(),anyString());
    }
    @Test void realUpdatePermissionIsRequiredBeforeReading(){
        ProjectStockCostAdjustmentProcessGate realGate=new ProjectStockCostAdjustmentProcessGate();
        PermissionApi permission=mock(PermissionApi.class);ReflectionTestUtils.setField(realGate,"permissionApi",permission);ReflectionTestUtils.setField(service,"gate",realGate);
        assertTrue(assertThrows(ServiceException.class,()->service.deleteDraft(2L,3L)).getMessage().contains("修改草稿权限"));
        verify(permission).hasAnyPermissions(3L,"project:stock-cost-adjustment:update");verifyNoInteractions(mapper);
    }
    @Test void failedConditionalWriteDoesNotAuditSuccess(){
        when(mapper.lock(1L,2L)).thenReturn(draft());
        assertTrue(assertThrows(ServiceException.class,()->service.deleteDraft(2L,3L)).getMessage().contains("删除失败"));
        verify(gate,never()).audit(any(),any(),any(),any(),any(),any(),any());
    }
    @Test void auditFailureIsPropagatedForTransactionRollback(){
        when(mapper.lock(1L,2L)).thenReturn(draft());when(mapper.deleteDraft(1L,2L,"3")).thenReturn(1);
        doThrow(new ServiceException(400,"库存成本调整流程失败：操作历史保存失败")).when(gate).audit(any(),any(),any(),any(),any(),any(),any());
        assertTrue(assertThrows(ServiceException.class,()->service.deleteDraft(2L,3L)).getMessage().contains("操作历史保存失败"));
    }
    @Test void actualDeleteSqlEnforcesTenantAndFreshState() throws Exception {
        Class.forName("org.h2.Driver");
        try(java.sql.Connection db=java.sql.DriverManager.getConnection("jdbc:h2:mem:deleteDraft;MODE=MySQL","sa","");java.sql.Statement statement=db.createStatement()) {
            statement.execute("CREATE TABLE project_stock_cost_adjustment(id BIGINT,tenant_id BIGINT,deleted INT,status VARCHAR(30),process_instance_id VARCHAR(60),submit_time TIMESTAMP,updater VARCHAR(60),update_time TIMESTAMP)");
            statement.execute("INSERT INTO project_stock_cost_adjustment(id,tenant_id,deleted,status) VALUES(2,1,0,'draft')");
            String sql=String.join(" ",ProjectStockCostAdjustmentProcessMapper.class.getMethod("deleteDraft",Long.class,Long.class,String.class).getAnnotation(org.apache.ibatis.annotations.Update.class).value());
            assertEquals(0,executeDelete(db,sql,9L));
            statement.execute("UPDATE project_stock_cost_adjustment SET status='warehouse_pending'");
            assertEquals(0,executeDelete(db,sql,1L));
            statement.execute("UPDATE project_stock_cost_adjustment SET status='draft',process_instance_id='submitted'");
            assertEquals(0,executeDelete(db,sql,1L));
            statement.execute("UPDATE project_stock_cost_adjustment SET process_instance_id=NULL,submit_time=NOW()");
            assertEquals(0,executeDelete(db,sql,1L));
            statement.execute("UPDATE project_stock_cost_adjustment SET submit_time=NULL");
            assertEquals(1,executeDelete(db,sql,1L));assertEquals(0,executeDelete(db,sql,1L));
            try(java.sql.ResultSet row=statement.executeQuery("SELECT deleted,updater FROM project_stock_cost_adjustment")){assertTrue(row.next());assertEquals(1,row.getInt(1));assertEquals("3",row.getString(2));}
        }
    }
    private int executeDelete(java.sql.Connection db,String sql,Long tenant) throws Exception {
        java.util.Map<String,Object> params=new java.util.HashMap<>();params.put("tenant",tenant);params.put("id",2L);params.put("actor","3");
        org.apache.ibatis.mapping.BoundSql bound=new org.apache.ibatis.scripting.xmltags.XMLLanguageDriver().createSqlSource(new org.apache.ibatis.session.Configuration(),sql,java.util.Map.class).getBoundSql(params);
        try(java.sql.PreparedStatement statement=db.prepareStatement(bound.getSql())) {
            for(int i=0;i<bound.getParameterMappings().size();i++)statement.setObject(i+1,params.get(bound.getParameterMappings().get(i).getProperty()));
            return statement.executeUpdate();
        }
    }
}
