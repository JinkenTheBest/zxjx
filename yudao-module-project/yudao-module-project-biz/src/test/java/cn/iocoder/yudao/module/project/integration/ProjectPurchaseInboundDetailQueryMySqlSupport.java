package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundService;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.plugin.*;
import org.apache.ibatis.session.ResultHandler;
import org.junit.jupiter.api.AfterEach;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** 继承原13342身份守卫、真实权限SQL/方法安全及采购确认批次链；不替身详情查询。 */
abstract class ProjectPurchaseInboundDetailQueryMySqlSupport extends ProjectPurchaseInboundAccessMySqlSupport {
    static final ObjectMapper JSON=new ObjectMapper().registerModule(new JavaTimeModule());
    final ReadTrace reads=new ReadTrace();
    @Override void configureAccess(SqlSessionTemplate session,ProjectPurchaseInboundService target,PermissionCommonApi permissions)throws Exception {
        session.getConfiguration().addInterceptor(reads);super.configureAccess(session,target,permissions);
        jdbc.update("UPDATE project_material SET spec_model='确认规格' WHERE id=20");
        assertTrue(verified);assertEquals(DATABASE,jdbc.queryForObject("SELECT DATABASE()",String.class));
        jdbc.execute("DROP TABLE IF EXISTS project_operation_log");jdbc.execute(tableDdl(read("db/schema.sql"),"project_operation_log"));
        jdbc.update("INSERT INTO project_operation_log(object_code,biz_id,action_type,action_name,tenant_id) VALUES('project_purchase_inbound',999,'existing','原有日志',1)");
    }
    @AfterEach void releaseReader(){reads.release();}
    long create(String owner,long... sourceIds){
        if("PROJECT".equals(owner)){scope("self");jdbc.update("UPDATE project_plan_approval SET applicant_user_id=7 WHERE id=100");}
        return controller.create(request(owner,"PROJECT".equals(owner)?200L:null,11,sourceIds)).getData();
    }
    long posted(String owner){long id=create(owner,"PROJECT".equals(owner)?101:102);controller.confirm(id);return id;}
    JsonNode detail(long id){return JSON.valueToTree(controller.get(id).getData());}
    String snapshotAll(){List<String> tables=new ArrayList<>(TABLES);tables.add("project_operation_log");return JSON.valueToTree(snapshot(tables.toArray(new String[0]))).toString();}
    void readOnly(){assertTrue(reads.sql.stream().noneMatch(sql->sql.contains("for update")||sql.contains("for share")||sql.matches("(?s).*\\|(insert|update|delete|alter|drop|create) .*")),reads.sql.toString());
        assertTrue(reads.sql.stream().noneMatch(sql->sql.contains("project_stock_batch_consumption")||sql.contains("project_stock_batch_price_revision")||sql.contains("project_cost_ledger")||sql.contains("project_company_cost")),"详情不得读取跨项目耗用/调价列表/成本账");}
    void noFacts(){assertTrue(reads.sql.stream().noneMatch(sql->sql.contains("project_stock_batch")),reads.sql.toString());}
    void clearLogin(){TenantContextHolder.clear();SecurityContextHolder.clearContext();}
    @Intercepts({@Signature(type=StatementHandler.class,method="prepare",args={Connection.class,Integer.class}),
            @Signature(type=StatementHandler.class,method="query",args={Statement.class,ResultHandler.class})})
    static class ReadTrace implements Interceptor {
        final List<String> sql=new CopyOnWriteArrayList<>();
        volatile CountDownLatch reached,proceed;
        String table;
        void pause(String table){this.table=table;reached=new CountDownLatch(1);proceed=new CountDownLatch(1);}
        void release(){if(proceed!=null)proceed.countDown();}
        @Override public Object intercept(Invocation invocation)throws Throwable {
            String text=((StatementHandler)invocation.getTarget()).getBoundSql().getSql().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ").trim();
            String thread=Thread.currentThread().getName();sql.add(thread+"|"+text);Object result=invocation.proceed();
            if("query".equals(invocation.getMethod().getName())&&"ph2-029-detail-reader".equals(thread)&&reached!=null&&reached.getCount()>0&&text.contains("from "+table+" ")){
                reached.countDown();assertTrue(proceed.await(15,TimeUnit.SECONDS),"详情只读快照栅栏超时");
            }
            return result;
        }
    }
}
