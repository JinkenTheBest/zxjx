package cn.iocoder.yudao.module.project.service.customer;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.ProjectCustomerPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.ProjectCustomerSaveReqVO;
import cn.iocoder.yudao.module.project.dal.mysql.customer.ProjectCustomerMapper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import javax.annotation.Resource;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/** 只在精确命名的 PH2-004 宿主专用库验证，不连接业务库。 */
@Import({ProjectCustomerServiceImpl.class, ProjectCustomerMySqlIT.TenantConfiguration.class})
@MapperScan(basePackageClasses = ProjectCustomerMapper.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13317/ph2_004_customer?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"
})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = "DELETE FROM project_customer WHERE tenant_id IN (990401,990402)",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectCustomerMySqlIT extends BaseDbUnitTest {
    private static final long TENANT = 990401L;
    @Resource private ProjectCustomerService service;
    @Resource private SqlSessionFactory sqlSessionFactory;
    private JdbcTemplate jdbc;

    @BeforeEach void setup() {
        jdbc = new JdbcTemplate(sqlSessionFactory.getConfiguration().getEnvironment().getDataSource());
        assertEquals("ph2_004_customer", jdbc.queryForObject("SELECT DATABASE()", String.class));
        TenantContextHolder.setTenantId(TENANT);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void duplicateCreateAndRenameAreRejectedWithoutChangingExistingCustomer() {
        Long first = service.createCustomer(request(null, "客户甲", LocalDate.of(2026, 8, 1)));
        Long second = service.createCustomer(request(null, "客户乙", LocalDate.of(2026, 8, 2)));
        assertThrows(ServiceException.class, () -> service.createCustomer(request(null, "客户甲", LocalDate.now())));
        assertThrows(ServiceException.class, () -> service.updateCustomer(request(second, "客户甲", LocalDate.now())));
        assertEquals("客户甲", service.getCustomer(first).getCustomerName());
        assertEquals("客户乙", service.getCustomer(second).getCustomerName());
        assertEquals(2L, service.getCustomerPage(new ProjectCustomerPageReqVO()).getTotal());
    }

    @Test void businessDateCanChangeWithoutChangingSystemCreationTime() {
        Long id = service.createCustomer(request(null, "日期客户", LocalDate.of(2020, 1, 1)));
        LocalDateTime created = service.getCustomer(id).getCreateTime();
        service.updateCustomer(request(id, "日期客户", LocalDate.of(2021, 2, 3)));
        assertEquals(LocalDate.of(2021, 2, 3), service.getCustomer(id).getCustomerDate());
        assertEquals(created, service.getCustomer(id).getCreateTime());
        assertNotEquals(LocalDate.of(2020, 1, 1), created.toLocalDate());
    }

    @Test void tenantMayReuseNameButCannotReadOrUpdateOtherTenantCustomer() {
        Long first = service.createCustomer(request(null, "同名客户", LocalDate.now()));
        TenantContextHolder.setTenantId(TENANT + 1);
        Long second = service.createCustomer(request(null, "同名客户", LocalDate.now()));
        assertNotEquals(first, second);
        assertThrows(ServiceException.class, () -> service.getCustomer(first));
        assertThrows(ServiceException.class, () -> service.updateCustomer(request(first, "越权改名", LocalDate.now())));
        assertEquals(1L, service.getCustomerPage(new ProjectCustomerPageReqVO()).getTotal());
        assertEquals(1, service.getCustomerSimpleList().size());
        assertEquals(second, service.getCustomerSimpleList().get(0).getId());
        TenantContextHolder.setTenantId(TENANT);
        assertEquals("同名客户", service.getCustomer(first).getCustomerName());
    }

    @Test void concurrentDuplicateOnlyCreatesOneCustomer() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> create = () -> {
            TenantContextHolder.setTenantId(TENANT);
            try {
                assertTrue(start.await(10, TimeUnit.SECONDS));
                service.createCustomer(request(null, "并发客户", LocalDate.now()));
                return true;
            } catch (ServiceException e) {
                assertTrue(e.getMessage().contains("客户") && e.getMessage().contains("名称"));
                return false;
            } finally { TenantContextHolder.clear(); }
        };
        try {
            Future<Boolean> first = executor.submit(create);
            Future<Boolean> second = executor.submit(create);
            start.countDown();
            assertNotEquals(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
        } finally { executor.shutdownNow(); }
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM project_customer WHERE tenant_id=?", Integer.class, TENANT));
    }

    private ProjectCustomerSaveReqVO request(Long id, String name, LocalDate date) {
        ProjectCustomerSaveReqVO request = new ProjectCustomerSaveReqVO();
        request.setId(id);
        request.setCustomerName(name);
        request.setCustomerDate(date);
        return request;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TenantConfiguration {
        @Bean static BeanFactoryPostProcessor tenantBeforeSession() {
            return factory -> factory.getBeanDefinition("sqlSessionFactory").setDependsOn("customerTenantInterceptor");
        }
        @Bean TenantLineInnerInterceptor customerTenantInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor tenant = new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, tenant, 0);
            return tenant;
        }
    }
}
