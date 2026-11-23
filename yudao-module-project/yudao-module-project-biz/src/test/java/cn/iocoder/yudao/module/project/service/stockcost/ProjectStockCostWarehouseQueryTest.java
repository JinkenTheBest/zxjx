package cn.iocoder.yudao.module.project.service.stockcost;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.ProjectStockCostAdjustmentPageReqVO;
import cn.iocoder.yudao.module.project.dal.mysql.stockcost.ProjectStockCostAdjustmentQueryMapper;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.apache.ibatis.scripting.xmltags.XMLLanguageDriver;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.sql.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 执行真实Mapper动态SQL，验证仓内分页/精确批次均在数据库筛选。 */
class ProjectStockCostWarehouseQueryTest {
    Connection db;
    @BeforeEach void setup() throws Exception {
        Class.forName("org.h2.Driver");db=DriverManager.getConnection("jdbc:h2:mem:warehouseCost"+UUID.randomUUID()+";MODE=MySQL","sa","");
        execute("CREATE TABLE project_stock_batch(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,source_type VARCHAR(60),source_document_id BIGINT,source_id BIGINT,warehouse_id BIGINT,warehouse_code VARCHAR(30),warehouse_name VARCHAR(30),material_id BIGINT,material_code VARCHAR(30),material_name VARCHAR(30),spec_model VARCHAR(30),unit VARCHAR(10),purchase_plan_item_id BIGINT,inbound_qty DECIMAL(18,4),original_unit_price DECIMAL(24,8),effective_unit_price DECIMAL(24,8),price_version INT,remaining_qty DECIMAL(18,4))");
        execute("CREATE TABLE project_purchase_inbound(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,status VARCHAR(30),inbound_no VARCHAR(50))");
        execute("CREATE TABLE project_purchase_inbound_item(id BIGINT,tenant_id BIGINT,deleted INT DEFAULT 0,inbound_id BIGINT,warehouse_id BIGINT,material_id BIGINT,plan_item_id BIGINT,qty DECIMAL(18,4))");
        source(7,166,4,"confirmed","project_purchase_inbound",0);source(8,166,5,"confirmed","project_purchase_inbound",0);
        source(9,167,4,"confirmed","project_purchase_inbound",0);source(10,166,4,"draft","project_purchase_inbound",0);
        source(12,166,4,"confirmed","stock_initialization",0);source(13,166,4,"confirmed","project_purchase_inbound",1);source(14,166,4,"confirmed","project_purchase_inbound",0);
        execute("ALTER TABLE project_stock_batch ADD effective_gross_unit_price DECIMAL(24,8)");
        execute("ALTER TABLE project_stock_batch ADD effective_tax_rate DECIMAL(11,8)");
        execute("ALTER TABLE project_stock_batch ADD effective_net_unit_price DECIMAL(24,8)");
        execute("CREATE TABLE project_stock_cost_adjustment(id BIGINT,tenant_id BIGINT,deleted INT,warehouse_id BIGINT,batch_id BIGINT,adjustment_no VARCHAR(40),source_document_no VARCHAR(40),material_name VARCHAR(40),status VARCHAR(40))");
        execute("INSERT INTO project_stock_cost_adjustment VALUES(1,166,0,4,7,'调价1','入库7','轴承','draft'),(2,166,0,4,7,'调价2','入库7','轴承','posted'),(3,166,0,5,8,'调价3','入库8','轴承','posted'),(4,167,0,4,7,'调价4','入库7','轴承','posted'),(5,166,1,4,7,'调价5','入库7','轴承','posted')");
    }
    @AfterEach void close() throws Exception { if(db!=null)db.close();TenantContextHolder.clear(); }
    void execute(String sql) throws Exception {try(Statement s=db.createStatement()){s.execute(sql);}}
    void source(int id,int tenant,int warehouse,String status,String type,int deleted)throws Exception {
        execute("INSERT INTO project_purchase_inbound VALUES("+(id+100)+","+tenant+",0,'"+status+"','入库"+id+"')");
        execute("INSERT INTO project_purchase_inbound_item VALUES("+(id+200)+","+tenant+",0,"+(id+100)+","+warehouse+",11,"+(id+300)+",10)");
        execute("INSERT INTO project_stock_batch VALUES("+id+","+tenant+","+deleted+",'"+type+"',"+(id+100)+","+(id+200)+","+warehouse+",'库"+warehouse+"','仓库"+warehouse+"',11,'物料11','轴承','型号','个',"+(id+300)+",10,20,30,1,5)");
    }
    ProjectStockCostAdjustmentPageReqVO query(String warehouse,String batch){ProjectStockCostAdjustmentPageReqVO q=new ProjectStockCostAdjustmentPageReqVO();q.setPageNo(1);q.setPageSize(10);q.setWarehouseId(warehouse);q.setBatchId(batch);return q;}
    List<Long> sql(String method,long tenant,ProjectStockCostAdjustmentPageReqVO q,long offset,int limit,String column)throws Exception {
        java.lang.reflect.Method m=Arrays.stream(ProjectStockCostAdjustmentQueryMapper.class.getMethods()).filter(value->value.getName().equals(method)).findFirst().get();
        Map<String,Object> params=new HashMap<>();params.put("tenant",tenant);params.put("q",q);params.put("offset",offset);params.put("limit",limit);
        BoundSql bound=new XMLLanguageDriver().createSqlSource(new Configuration(),String.join(" ",m.getAnnotation(Select.class).value()),Map.class).getBoundSql(params);
        try(PreparedStatement statement=db.prepareStatement(bound.getSql())){
            for(int i=0;i<bound.getParameterMappings().size();i++)statement.setObject(i+1,SystemMetaObject.forObject(params).getValue(bound.getParameterMappings().get(i).getProperty()));
            try(ResultSet rows=statement.executeQuery()){List<Long> values=new ArrayList<>();while(rows.next())values.add(column==null?rows.getLong(1):rows.getLong(column));return values;}
        }
    }
    @Test void directBatchSourceIsExactAndCannotLeakOtherWarehouseOrTenant()throws Exception {
        assertEquals(Arrays.asList(7L),sql("sources",166,query("4","7"),0,1,"batch_id"));assertEquals(Arrays.asList(1L),sql("sourceCount",166,query("4","7"),0,1,null));
        assertTrue(sql("sources",166,query("5","7"),0,1,"batch_id").isEmpty());assertTrue(sql("sources",167,query("4","7"),0,1,"batch_id").isEmpty());
    }
    @Test void warehouseSourceSearchAndPaginationShareCountAndExcludeIneligibleBatches()throws Exception {
        ProjectStockCostAdjustmentPageReqVO q=query("4",null);q.setMaterialName("轴承");
        assertEquals(Arrays.asList(2L),sql("sourceCount",166,q,0,1,null));assertEquals(Arrays.asList(14L),sql("sources",166,q,0,1,"batch_id"));assertEquals(Arrays.asList(7L),sql("sources",166,q,1,1,"batch_id"));
        q.setSourceDocumentNo("入库7");assertEquals(Arrays.asList(7L),sql("sources",166,q,0,10,"batch_id"));q.setMaterialName("无此物料");assertEquals(Arrays.asList(0L),sql("sourceCount",166,q,0,10,null));
    }
    @Test void warehouseRecordsRetainDraftAndPostedButNeverIncludeOtherScope()throws Exception {
        ProjectStockCostAdjustmentPageReqVO q=query("4",null);assertEquals(Arrays.asList(2L,1L),sql("page",166,q,0,10,"id"));assertEquals(Arrays.asList(2L),sql("count",166,q,0,10,null));
        q.setStatus("posted");assertEquals(Arrays.asList(2L),sql("page",166,q,0,10,"id"));assertEquals(Arrays.asList(1L),sql("count",166,q,0,10,null));
        q.setBatchId("8");assertTrue(sql("page",166,q,0,10,"id").isEmpty());assertEquals(Arrays.asList(0L),sql("count",166,q,0,10,null));
    }
    @Test void invalidBatchIdIsRejectedBeforeQueryAndDoesNotGrantCreatePermission(){
        ProjectStockCostAdjustmentQueryService service=new ProjectStockCostAdjustmentQueryService();PermissionApi permission=mock(PermissionApi.class);ProjectStockCostAdjustmentQueryMapper mapper=mock(ProjectStockCostAdjustmentQueryMapper.class);
        ReflectionTestUtils.setField(service,"permissionApi",permission);ReflectionTestUtils.setField(service,"mapper",mapper);TenantContextHolder.setTenantId(166L);
        when(permission.hasAnyPermissions(8L,"project:stock-cost-adjustment:create")).thenReturn(true);
        for(String id:new String[]{"0","-1","abc","9223372036854775808"})assertThrows(ServiceException.class,()->service.sources(query("4",id),8L));
        when(permission.hasAnyPermissions(8L,"project:stock-cost-adjustment:create")).thenReturn(false);assertThrows(ServiceException.class,()->service.sources(query("4","7"),8L));verifyNoInteractions(mapper);
    }
}
