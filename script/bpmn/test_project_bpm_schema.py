import re
import unittest
from pathlib import Path


REPO_ROOT = Path(__file__).resolve().parents[2]
SCHEMA_SQL = REPO_ROOT / "db" / "schema.sql"


class ProjectBpmSchemaTest(unittest.TestCase):

    def test_process_definition_info_table_matches_runtime_data_object(self):
        sql = SCHEMA_SQL.read_text(encoding="utf-8")
        match = re.search(
            r"CREATE TABLE IF NOT EXISTS bpm_process_definition_info\s*\((.*?)\)\s*ENGINE=InnoDB",
            sql,
            re.IGNORECASE | re.DOTALL,
        )
        self.assertIsNotNone(match, "authoritative schema is missing bpm_process_definition_info")

        table_sql = match.group(1).lower()
        required_columns = {
            "id",
            "process_definition_id",
            "model_id",
            "model_type",
            "category",
            "icon",
            "description",
            "form_type",
            "form_id",
            "form_conf",
            "form_fields",
            "form_custom_create_path",
            "form_custom_view_path",
            "simple_model",
            "visible",
            "sort",
            "start_user_ids",
            "start_dept_ids",
            "manager_user_ids",
            "allow_cancel_running_process",
            "allow_withdraw_task",
            "process_id_rule",
            "auto_approval_type",
            "title_setting",
            "summary_setting",
            "process_before_trigger_setting",
            "process_after_trigger_setting",
            "task_before_trigger_setting",
            "task_after_trigger_setting",
            "print_template_setting",
            "creator",
            "create_time",
            "updater",
            "update_time",
            "deleted",
            "tenant_id",
        }
        actual_columns = set(re.findall(r"^\s*([a-z][a-z0-9_]*)\s+", table_sql, re.MULTILINE))
        actual_columns.difference_update({"primary", "unique", "key"})
        self.assertEqual(required_columns, actual_columns)
        self.assertRegex(table_sql, r"unique\s+key\s+\w+\s*\(process_definition_id,\s*tenant_id\)")
        self.assertRegex(table_sql, r"key\s+\w+\s*\(model_id,\s*tenant_id\)")
        self.assertRegex(table_sql, r"tenant_id\s+bigint\s+not\s+null\s+default\s+0")


if __name__ == "__main__":
    unittest.main()
