package cn.iocoder.yudao.module.project.integration;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

final class ProjectOutsourcingConcurrencyLockProbe {

    private static final long WAIT_SECONDS = 20L;

    private final AtomicReference<Invocation> armed = new AtomicReference<>();
    private final JdbcTemplate jdbcTemplate;

    private ProjectOutsourcingConcurrencyLockProbe(DataSource dataSource) {
        this.jdbcTemplate = new JdbcTemplate(dataSource);
    }

    void arm(Class<?> mapperType, String methodName, String tableName, Predicate<Object[]> arguments) {
        Invocation invocation = new Invocation(mapperType, methodName, tableName, arguments);
        if (!armed.compareAndSet(null, invocation)) {
            throw new IllegalStateException("concurrency lock probe is already armed");
        }
    }

    Object intercept(ProceedingJoinPoint joinPoint) throws Throwable {
        Invocation invocation = armed.get();
        if (invocation == null || !invocation.matches(joinPoint)) {
            return joinPoint.proceed();
        }
        invocation.entered.countDown();
        await(invocation.entered, "both transactions did not reach the target mapper invocation");
        invocation.proceeding.countDown();
        Object result = joinPoint.proceed();
        int returned = invocation.successfulReturns.incrementAndGet();
        if (returned == 1) {
            invocation.firstSuccessfulReturn.countDown();
            if (!invocation.releaseFirst.await(WAIT_SECONDS, TimeUnit.SECONDS)) {
                throw new AssertionError("timed out while holding the first target database lock");
            }
        }
        return result;
    }

    void awaitSecondInvocationBlocked() {
        Invocation invocation = requireArmed();
        await(invocation.entered, "both transactions did not enter the target mapper invocation");
        await(invocation.proceeding, "both transactions were not ready to execute the target mapper invocation");
        await(invocation.firstSuccessfulReturn,
                "the first target mapper invocation did not return while holding its transaction lock");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (System.nanoTime() < deadline) {
            int returned = invocation.successfulReturns.get();
            if (returned != 1) {
                throw new AssertionError("expected exactly one target mapper invocation to return before release, got "
                        + returned);
            }
            Integer waits = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM performance_schema.data_lock_waits w "
                            + "INNER JOIN performance_schema.data_locks requested "
                            + "ON requested.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID "
                            + "INNER JOIN performance_schema.data_locks blocking "
                            + "ON blocking.ENGINE_LOCK_ID=w.BLOCKING_ENGINE_LOCK_ID "
                            + "WHERE requested.OBJECT_SCHEMA=DATABASE() AND requested.OBJECT_NAME=? "
                            + "AND blocking.OBJECT_SCHEMA=requested.OBJECT_SCHEMA "
                            + "AND blocking.OBJECT_NAME=requested.OBJECT_NAME",
                    Integer.class, invocation.tableName);
            if (waits != null && waits > 0) {
                return;
            }
            sleepForLockObservation();
        }
        throw new AssertionError("no database lock wait observed for table " + invocation.tableName);
    }

    void releaseAndClear() {
        Invocation invocation = armed.getAndSet(null);
        if (invocation != null) {
            invocation.releaseFirst.countDown();
        }
    }

    private Invocation requireArmed() {
        Invocation invocation = armed.get();
        if (invocation == null) {
            throw new IllegalStateException("concurrency lock probe is not armed");
        }
        return invocation;
    }

    private void await(CountDownLatch latch, String message) {
        try {
            if (!latch.await(WAIT_SECONDS, TimeUnit.SECONDS)) {
                throw new AssertionError(message);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(message, interrupted);
        }
    }

    private void sleepForLockObservation() {
        try {
            Thread.sleep(25L);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError("interrupted while observing the target database lock", interrupted);
        }
    }

    private static final class Invocation {
        private final Class<?> mapperType;
        private final String methodName;
        private final String tableName;
        private final Predicate<Object[]> arguments;
        private final CountDownLatch entered = new CountDownLatch(2);
        private final CountDownLatch proceeding = new CountDownLatch(2);
        private final CountDownLatch firstSuccessfulReturn = new CountDownLatch(1);
        private final CountDownLatch releaseFirst = new CountDownLatch(1);
        private final AtomicInteger successfulReturns = new AtomicInteger();

        private Invocation(Class<?> mapperType, String methodName, String tableName,
                           Predicate<Object[]> arguments) {
            this.mapperType = mapperType;
            this.methodName = methodName;
            this.tableName = tableName;
            this.arguments = arguments;
        }

        private boolean matches(ProceedingJoinPoint joinPoint) {
            return mapperType.isInstance(joinPoint.getThis())
                    && methodName.equals(joinPoint.getSignature().getName())
                    && arguments.test(joinPoint.getArgs());
        }
    }

    @Aspect
    static final class MapperAspect {
        private final ProjectOutsourcingConcurrencyLockProbe probe;

        private MapperAspect(ProjectOutsourcingConcurrencyLockProbe probe) {
            this.probe = probe;
        }

        @Around("execution(* cn.iocoder.yudao.module.project.dal.mysql.outsourcing..*(..)) "
                + "|| execution(* com.baomidou.mybatisplus.core.mapper.BaseMapper.*(..))")
        Object observeMapperInvocation(ProceedingJoinPoint joinPoint) throws Throwable {
            return probe.intercept(joinPoint);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableAspectJAutoProxy(proxyTargetClass = false)
    static class Configuration {

        @Bean
        ProjectOutsourcingConcurrencyLockProbe projectOutsourcingConcurrencyLockProbe(DataSource dataSource) {
            return new ProjectOutsourcingConcurrencyLockProbe(dataSource);
        }

        @Bean
        MapperAspect projectOutsourcingConcurrencyMapperAspect(
                ProjectOutsourcingConcurrencyLockProbe probe) {
            return new MapperAspect(probe);
        }
    }
}
