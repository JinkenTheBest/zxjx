package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

/** 专属真实MySQL和生产Mapper；不替换数据库行为，不代表A2过账或流程权限验收。 */
@SuppressWarnings({"rawtypes", "unchecked"})
abstract class ProjectStockCostAdjustmentMySqlSupport {
    static final String CONTAINER="ph2-034-stock-cost-mysql-20261029", DATABASE="ph2_034_stock_cost";
    static final Path MIGRATION=Paths.get("db/project_stock_cost_adjustment_migration_20261029.sql");
    static final String PREFIX="cn.iocoder.yudao.module.project.";
    static final String[] TABLES={"project_stock_cost_impact","project_stock_cost_voucher","project_stock_cost_adjustment"};
    static final String[] OLD={"project_stock_batch","project_stock_batch_consumption","project_stock_batch_price_revision","project_stock_ledger","project_purchase_inbound","project_purchase_inbound_item","project_material_requisition","project_cost_ledger","project_company_cost","project_operation_log"};
    JdbcTemplate jdbc; SqlSessionTemplate session;
    @BeforeEach void setup() throws Exception {
        verifyIdentity();
        jdbc=new JdbcTemplate(new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13352/"+DATABASE+"?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai","root",""));
        assertEquals(DATABASE,jdbc.queryForObject("SELECT DATABASE()",String.class));dropNew();TenantContextHolder.setTenantId(1L);
    }
    @AfterEach void clearTenant(){TenantContextHolder.clear();}
    static void verifyIdentity() throws Exception {
        assertEquals("desktop-linux",command(null,"docker","context","show").text.trim());
        assertEquals("npipe:////./pipe/dockerDesktopLinuxEngine",command(null,"docker","--context","desktop-linux","context","inspect","desktop-linux","--format","{{.Endpoints.docker.Host}}").text.trim());
        Result result=command(null,"docker","--context","desktop-linux","inspect",CONTAINER);assertEquals(0,result.exit,result.text);
        JsonNode identity=new ObjectMapper().readTree(result.text).get(0);
        assertEquals("/"+CONTAINER,identity.path("Name").asText());assertTrue(identity.path("State").path("Running").asBoolean());
        assertEquals("PH2-034",identity.path("Config").path("Labels").path("codex.task").asText());assertEquals("stock-cost-adjustment-test",identity.path("Config").path("Labels").path("purpose").asText());
        JsonNode ports=identity.path("HostConfig").path("PortBindings").path("3306/tcp");assertEquals(1,ports.size());assertEquals("127.0.0.1",ports.get(0).path("HostIp").asText());assertEquals("13352",ports.get(0).path("HostPort").asText());
        for(JsonNode mount:identity.path("Mounts"))assertNotEquals("bind",mount.path("Type").asText());
    }
    static final class Result {final int exit;final String text;Result(int e,String t){exit=e;text=t;}}
    static Result command(byte[] input,String... args) throws Exception {
        Process process=new ProcessBuilder(args).redirectErrorStream(true).start();
        if(input!=null)process.getOutputStream().write(input);process.getOutputStream().close();
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] bytes=new byte[4096];int n;
        while((n=process.getInputStream().read(bytes))!=-1)out.write(bytes,0,n);
        assertTrue(process.waitFor(30,TimeUnit.SECONDS),"专库命令超时");return new Result(process.exitValue(),new String(out.toByteArray(),StandardCharsets.UTF_8));
    }
    Result migration() throws Exception {
        assertTrue(Files.exists(MIGRATION),"PH2-034迁移文件尚未实现");
        Result result=command(Files.readAllBytes(MIGRATION),"docker","--context","desktop-linux","exec","-i",CONTAINER,"mysql","--default-character-set=utf8mb4","-uroot","-D",DATABASE);
        System.out.println("PH2-034 migration exit="+result.exit+" "+result.text.trim());return result;
    }
    void migrate() throws Exception {Result r=migration();assertEquals(0,r.exit,r.text);}
    void dropNew(){for(String table:TABLES)jdbc.execute("DROP TABLE IF EXISTS "+table);}
    int tableCount(){return jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME IN ('project_stock_cost_adjustment','project_stock_cost_voucher','project_stock_cost_impact')",Integer.class);}
    void mappers() throws Exception {
        MybatisConfiguration config=new MybatisConfiguration();config.setMapUnderscoreToCamelCase(true);
        GlobalConfig global=new GlobalConfig();global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));global.setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler());
        com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.setGlobalConfig(config,global);
        for(String name:Arrays.asList("Adjustment","Voucher","Impact"))config.addMapper(Class.forName(PREFIX+"dal.mysql.stockcost.ProjectStockCost"+name+"Mapper"));
        MybatisPlusInterceptor plugin=new MybatisPlusInterceptor();plugin.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        MybatisSqlSessionFactoryBean factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(jdbc.getDataSource());factory.setConfiguration(config);factory.setGlobalConfig(global);factory.setPlugins(plugin);session=new SqlSessionTemplate(factory.getObject());
    }
    BaseMapper mapper(String name) throws Exception{return (BaseMapper)session.getMapper(Class.forName(PREFIX+"dal.mysql.stockcost.ProjectStockCost"+name+"Mapper"));}
    Object bean(String name,Object... pairs) throws Exception {
        Object value=Class.forName(PREFIX+"dal.dataobject.stockcost.ProjectStockCost"+name+"DO").newInstance();set(value,"tenantId",TenantContextHolder.getTenantId());set(value,"deleted",false);set(value,"creator","8");set(value,"createTime",LocalDateTime.of(2026,10,29,14,0));
        for(int i=0;i<pairs.length;i+=2)set(value,(String)pairs[i],pairs[i+1]);return value;
    }
    static void set(Object o,String k,Object v){new BeanWrapperImpl(o).setPropertyValue(k,v);}
    static Object get(Object o,String k){return new BeanWrapperImpl(o).getPropertyValue(k);}
    static BigDecimal d(String v){return new BigDecimal(v);}
    static void decimal(String v,Object a){assertNotNull(a);assertEquals(0,d(v).compareTo((BigDecimal)a));}
    Object adjustment(String key) throws Exception {
        return bean("Adjustment","adjustmentNo","CA-"+key,"requestKey",key,"sourceDocumentId",11L,"sourceDocumentNo","IN-11","sourceItemId",12L,"purchasePlanItemId",13L,"batchId",14L,
            "warehouseId",15L,"warehouseCode","WH","warehouseName","原仓名","materialId",16L,"materialCode","M","materialName","原料名","specModel","原规格","unit","件",
            "inboundQty",d("100.1234"),"originalUnitPrice",d("0"),"targetUnitPrice",d("12.12345678"),"reason","真实批次正式调价","status","draft","checkRound",0,"applicantUserId",7L);
    }
    Object voucher(Long id,String type,String q,String p,String a) throws Exception {
        return bean("Voucher","adjustmentId",id,"voucherNo","V-"+id+"-"+type,"voucherType",type,"sourceDocumentId",11L,"sourceDocumentNo","IN-11","sourceItemId",12L,"batchId",14L,
            "quantity",d(q),"unitPrice",d(p),"amount",d(a),"operatorUserId",8L,"operateTime",LocalDateTime.of(2026,10,29,14,0));
    }
    Object impact(Long id,String owner,Long project) throws Exception {
        return bean("Impact","adjustmentId",id,"requisitionId",21L,"requisitionNo","MR-21","ownerType",owner,"projectId",project,"costLedgerId",31L,
            "sourceType",owner.equals("project")?"material_requisition":"MATERIAL_REQUISITION","sourceId",21L,"occurDate",LocalDate.of(2025,12,31),"consumedQty",d("60.1234"),
            "beforeCalculationAmount",d("600.123456789012"),"afterCalculationAmount",d("720.987654321098"),"beforeAmount",d("600.12"),"afterAmount",d("720.99"),"differenceAmount",d("120.87"),"operatorUserId",8L,"operateTime",LocalDateTime.of(2026,10,29,14,0));
    }
    List<?> facts(String kind,Long id) throws Exception {Object m=mapper(kind);return (List<?>)m.getClass().getMethod("selectByAdjustmentId",Long.class,Long.class).invoke(m,TenantContextHolder.getTenantId(),id);}
    Map<String,Object> oldSnapshot(){Map<String,Object> out=new LinkedHashMap<>();for(String t:OLD){out.put(t+" ddl",jdbc.queryForMap("SHOW CREATE TABLE "+t));out.put(t+" rows",jdbc.queryForList("SELECT * FROM "+t+" ORDER BY id"));}return out;}
}
