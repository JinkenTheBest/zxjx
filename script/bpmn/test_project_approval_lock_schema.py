import re
import unittest
from pathlib import Path


REPO_ROOT = Path(__file__).resolve().parents[2]
MIGRATION_SQL = REPO_ROOT / "db" / "project_approval_lock_index_migration_20260717.sql"
FRESH_SCHEMA_SQLS = (REPO_ROOT / "db" / "schema.sql",)
EXPECTED_INDEXES = {
    "project_cost_apply": "idx_cost_apply_process",
    "project_material_requisition": "idx_requisition_process",
}


class ProjectApprovalLockSchemaTest(unittest.TestCase):

    def test_fresh_schemas_define_non_unique_process_tenant_indexes(self):
        for schema_path in FRESH_SCHEMA_SQLS:
            sql = schema_path.read_text(encoding="utf-8")
            for table_name, index_name in EXPECTED_INDEXES.items():
                with self.subTest(schema=schema_path.name, table=table_name):
                    table_match = re.search(
                        rf"CREATE TABLE IF NOT EXISTS\s+`?{table_name}`?\s*\((.*?)\)\s*ENGINE=InnoDB",
                        sql,
                        re.IGNORECASE | re.DOTALL,
                    )
                    self.assertIsNotNone(table_match, f"{schema_path.name} is missing {table_name}")

                    table_sql = table_match.group(1)
                    self.assertRegex(
                        table_sql,
                        re.compile(
                            rf"^\s*KEY\s+`?{index_name}`?\s*\(\s*`?process_instance_id`?\s*,\s*`?tenant_id`?\s*\)",
                            re.IGNORECASE | re.MULTILINE,
                        ),
                    )
                    self.assertNotRegex(
                        table_sql,
                        re.compile(
                            rf"^\s*UNIQUE\s+KEY\s+`?{index_name}`?\b",
                            re.IGNORECASE | re.MULTILINE,
                        ),
                    )

    def test_migration_is_dynamic_idempotent_and_validates_exact_index_shape(self):
        self.assertTrue(MIGRATION_SQL.is_file(), f"missing migration: {MIGRATION_SQL.name}")
        sql = MIGRATION_SQL.read_text(encoding="utf-8")

        self.assertNotRegex(
            sql,
            re.compile(r"CREATE\s+(?:UNIQUE\s+)?INDEX\s+IF\s+NOT\s+EXISTS", re.IGNORECASE),
        )
        self.assertGreaterEqual(len(re.findall(r"\bPREPARE\s+\w+\s+FROM\b", sql, re.IGNORECASE)), 2)
        self.assertGreaterEqual(len(re.findall(r"\bEXECUTE\s+\w+\b", sql, re.IGNORECASE)), 2)
        self.assertGreaterEqual(len(re.findall(r"\bNON_UNIQUE\b", sql, re.IGNORECASE)), 2)
        self.assertGreaterEqual(len(re.findall(r"\bSUB_PART\b", sql, re.IGNORECASE)), 2)
        self.assertGreaterEqual(len(re.findall(r"\bEXPRESSION\b", sql, re.IGNORECASE)), 2)
        self.assertGreaterEqual(len(re.findall(r"\bIS_VISIBLE\b", sql, re.IGNORECASE)), 2)
        self.assertGreaterEqual(len(re.findall(r"SIGNAL\s+SQLSTATE\s+'45000'", sql, re.IGNORECASE)), 2)
        self.assertEqual(
            2,
            len(re.findall(r"IF\s+v_index_part_count\s*=\s*0\s+THEN", sql, re.IGNORECASE)),
            "each missing-index branch must be driven by the actual key-part count",
        )
        self.assertRegex(
            sql,
            re.compile(
                r"DECLARE\s+EXIT\s+HANDLER\s+FOR\s+SQLEXCEPTION.*?"
                r"DEALLOCATE\s+PREPARE\s+approval_lock_index_stmt.*?RESIGNAL",
                re.IGNORECASE | re.DOTALL,
            ),
        )

        for table_name, index_name in EXPECTED_INDEXES.items():
            with self.subTest(table=table_name):
                statistics_query = re.search(
                    rf"FROM\s+`?information_schema`?\s*\.\s*`?STATISTICS`?"
                    rf"(?:(?!;).)*`?TABLE_SCHEMA`?\s*=\s*DATABASE\(\)"
                    rf"(?:(?!;).)*`?TABLE_NAME`?\s*=\s*'{table_name}'"
                    rf"(?:(?!;).)*`?INDEX_NAME`?\s*=\s*'{index_name}'",
                    sql,
                    re.IGNORECASE | re.DOTALL,
                )
                self.assertIsNotNone(
                    statistics_query,
                    f"migration must inspect information_schema.statistics for {index_name}",
                )

                dynamic_ddl = re.search(
                    rf"ALTER\s+TABLE\s+`?{table_name}`?\s+ADD\s+KEY\s+`?{index_name}`?"
                    rf"\s*\(\s*`?process_instance_id`?\s*,\s*`?tenant_id`?\s*\)",
                    sql,
                    re.IGNORECASE,
                )
                self.assertIsNotNone(dynamic_ddl, f"migration is missing dynamic DDL for {index_name}")
                self.assertLess(statistics_query.start(), dynamic_ddl.start())

                shape_error = re.search(
                    rf"v_index_part_count\s*<>\s*2"
                    rf"(?:(?!SIGNAL).)*v_index_prefix_part_count\s*<>\s*0"
                    rf"(?:(?!SIGNAL).)*v_index_expression_part_count\s*<>\s*0"
                    rf"(?:(?!SIGNAL).)*v_index_visible_part_count\s*<>\s*2"
                    rf"(?:(?!SIGNAL).)*SIGNAL\s+SQLSTATE\s+'45000'"
                    rf"(?:(?!;).)*{index_name}",
                    sql,
                    re.IGNORECASE | re.DOTALL,
                )
                self.assertIsNotNone(
                    shape_error,
                    f"migration must reject non-exact key parts for {index_name}",
                )

        self.assertGreaterEqual(sql.count("process_instance_id,tenant_id"), 2)


if __name__ == "__main__":
    unittest.main()
