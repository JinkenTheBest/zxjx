package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectAcceptanceProgressMapperTest {
    private JdbcTemplate jdbc;
    private ProjectProductInboundItemMapper mapper;
    @BeforeEach void setUp() throws Exception {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:acceptance_progress_" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE TABLE project_product_inbound(id BIGINT PRIMARY KEY,status VARCHAR(20),deleted INT DEFAULT 0,tenant_id BIGINT)");
        jdbc.execute("CREATE TABLE project_product_inbound_item(id BIGINT PRIMARY KEY,inbound_id BIGINT,acceptance_record_id BIGINT,qty DECIMAL(18,4),deleted INT DEFAULT 0,tenant_id BIGINT)");
        MybatisConfiguration config = new MybatisConfiguration(); config.addMapper(ProjectProductInboundItemMapper.class);
        MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineHandler() {
            public Expression getTenantId() { return new LongValue(1L); }
        }));
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setConfiguration(config); factory.setDataSource(source); factory.setPlugins(plugins);
        mapper = new SqlSessionTemplate(factory.getObject()).getMapper(ProjectProductInboundItemMapper.class);
    }
    private void received(long id, long acceptance, String status, String qty, long tenant, int headerDeleted, int itemDeleted) {
        jdbc.update("INSERT INTO project_product_inbound VALUES(?,?,?,?)",id,status,headerDeleted,tenant);
        jdbc.update("INSERT INTO project_product_inbound_item VALUES(?,?,?,?,?,?)",id,id,acceptance,new BigDecimal(qty),itemDeleted,tenant);
    }
    @Test void groupsRoundsSeparatelyAndExcludesDrafts() {
        received(1,10,"confirmed","1",1,0,0); received(2,20,"confirmed","2",1,0,0); received(3,10,"draft","90",1,0,0);
        List<ProjectProductInboundItemDO> rows = mapper.selectConfirmedQtyByAcceptanceRecordIds(Arrays.asList(10L,20L));
        assertEquals(2,rows.size());
        for(ProjectProductInboundItemDO row:rows) assertEquals(0,row.getQty().compareTo(new BigDecimal(row.getAcceptanceRecordId()==10L ? "1":"2")));
    }
    @Test void confirmedReversalSubtractsFromOriginalButDraftReversalDoesNot() {
        received(1,10,"confirmed","5",1,0,0); received(2,10,"confirmed","-2",1,0,0); received(3,10,"draft","-3",1,0,0);
        assertEquals(0,mapper.selectConfirmedQtyByAcceptanceRecordIds(Collections.singleton(10L)).get(0).getQty().compareTo(new BigDecimal("3")));
    }
    @Test void excludesOtherTenantsAndDeletedDocuments() {
        received(1,10,"confirmed","1",1,0,0); received(2,10,"confirmed","50",2,0,0);
        received(3,10,"confirmed","60",1,1,0); received(4,10,"confirmed","70",1,0,1);
        assertEquals(0,mapper.selectConfirmedQtyByAcceptanceRecordIds(Collections.singleton(10L)).get(0).getQty().compareTo(BigDecimal.ONE));
    }
    @Test void emptySelectionDoesNotReadAllBatches() {
        received(1,10,"confirmed","1",1,0,0); assertTrue(mapper.selectConfirmedQtyByAcceptanceRecordIds(Collections.emptySet()).isEmpty());
        assertTrue(mapper.selectConfirmedQtyByAcceptanceRecordIds(Collections.singleton(99L)).isEmpty());
    }
}
