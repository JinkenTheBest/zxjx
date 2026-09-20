package cn.iocoder.yudao.module.project.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProjectWorkReportIdempotencyMySqlIT {

    private static final long TENANT_A = 927001L;
    private static final long TENANT_B = 927002L;

    private static String jdbcUrl;
    private static String username;
    private static String password;

    private final List<String> requestIds = new ArrayList<>();

    @BeforeAll
    static void requireIsolatedMySql() throws Exception {
        jdbcUrl = requiredEnvironment("HANDOVER_JDBC_URL");
        username = requiredEnvironment("HANDOVER_DB_USERNAME");
        password = requiredEnvironment("HANDOVER_DB_PASSWORD");
        assertEquals("true", requiredEnvironment("WORK_REPORT_IDEMPOTENCY_ISOLATED_DB"));
        Class.forName("com.mysql.cj.jdbc.Driver");
    }

    @AfterEach
    void deleteInsertedReports() throws SQLException {
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM project_work_report WHERE request_id = ?")) {
            for (String requestId : requestIds) {
                statement.setString(1, requestId);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    @Test
    void repeatableReadDuplicateThenCurrentReadSeesCommittedWinner() throws Exception {
        String requestId = requestId("race");
        try (Connection transactionA = openConnection();
             Connection transactionB = openConnection()) {
            beginRepeatableRead(transactionA);
            beginRepeatableRead(transactionB);
            try {
                assertEquals("REPEATABLE-READ", transactionIsolation(transactionA));
                assertNull(selectId(transactionA, TENANT_A, requestId, false),
                        "transaction A must establish a snapshot before the winner exists");

                long winnerId = insertReport(transactionB, TENANT_A, requestId, "winner");
                transactionB.commit();

                assertNull(selectId(transactionA, TENANT_A, requestId, false),
                        "transaction A's consistent read must keep its original snapshot");
                SQLException duplicate = assertThrows(SQLException.class,
                        () -> insertReport(transactionA, TENANT_A, requestId, "loser"));
                assertEquals("23000", duplicate.getSQLState());
                assertEquals(1062, duplicate.getErrorCode());

                assertEquals(Long.valueOf(winnerId), selectId(transactionA, TENANT_A, requestId, true),
                        "SELECT FOR UPDATE must use a current read and see the committed winner");
            } finally {
                transactionA.rollback();
                transactionB.rollback();
            }
        }
    }

    @Test
    void uniqueRequestIdIsTenantScoped() throws Exception {
        String requestId = requestId("tenant");
        try (Connection connection = openConnection()) {
            beginRepeatableRead(connection);
            try {
                long tenantAWinner = insertReport(connection, TENANT_A, requestId, "tenant-a-winner");
                SQLException duplicate = assertThrows(SQLException.class,
                        () -> insertReport(connection, TENANT_A, requestId, "tenant-a-duplicate"));
                assertEquals("23000", duplicate.getSQLState());
                assertEquals(1062, duplicate.getErrorCode());

                long tenantBWinner = insertReport(connection, TENANT_B, requestId, "tenant-b-winner");
                assertNotEquals(tenantAWinner, tenantBWinner);
                assertEquals(1, countRows(connection, TENANT_A, requestId));
                assertEquals(1, countRows(connection, TENANT_B, requestId));
                connection.commit();
            } finally {
                connection.rollback();
            }
        }
    }

    private static Connection openConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, username, password);
    }

    private static void beginRepeatableRead(Connection connection) throws SQLException {
        connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
        connection.setAutoCommit(false);
    }

    private static String transactionIsolation(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT @@transaction_isolation")) {
            resultSet.next();
            return resultSet.getString(1);
        }
    }

    private static long insertReport(Connection connection, long tenantId, String requestId,
                                     String content) throws SQLException {
        String sql = "INSERT INTO project_work_report (request_id, project_id, process_task_id, "
                + "report_user_id, report_dept_id, report_date, work_hours, progress_percent, "
                + "report_content, tenant_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, requestId);
            statement.setLong(2, 927100L);
            statement.setLong(3, 927200L);
            statement.setLong(4, 927300L);
            statement.setLong(5, 927400L);
            statement.setObject(6, LocalDate.of(2026, 8, 3));
            statement.setBigDecimal(7, new java.math.BigDecimal("1.0000"));
            statement.setBigDecimal(8, new java.math.BigDecimal("10.0000"));
            statement.setString(9, content);
            statement.setLong(10, tenantId);
            assertEquals(1, statement.executeUpdate());
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("MySQL did not return a generated work-report ID");
                }
                return keys.getLong(1);
            }
        }
    }

    private static Long selectId(Connection connection, long tenantId, String requestId,
                                 boolean forUpdate) throws SQLException {
        String sql = "SELECT id FROM project_work_report WHERE tenant_id = ? AND request_id = ?"
                + (forUpdate ? " FOR UPDATE" : "");
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, tenantId);
            statement.setString(2, requestId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? resultSet.getLong(1) : null;
            }
        }
    }

    private static int countRows(Connection connection, long tenantId, String requestId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM project_work_report WHERE tenant_id = ? AND request_id = ?")) {
            statement.setLong(1, tenantId);
            statement.setString(2, requestId);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }

    private String requestId(String scenario) {
        String requestId = "mc27-" + scenario + "-" + UUID.randomUUID().toString().replace("-", "");
        requestIds.add(requestId);
        return requestId;
    }

    private static String requiredEnvironment(String name) {
        String value = System.getenv(name);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException("Missing required environment variable: " + name);
        }
        return value;
    }

}
