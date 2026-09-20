import re
import unittest
from pathlib import Path


REPO_ROOT = Path(__file__).resolve().parents[2]
FLOW_SCRIPT = REPO_ROOT / "script" / "bpmn" / "verify-project-process-flows.ps1"
FIXTURE_SQL = REPO_ROOT / "script" / "bpmn" / "project-process-flow-fixture.sql"
ORCHESTRATOR_SCRIPT = REPO_ROOT / "script" / "bpmn" / "verify-project-processes.ps1"


def powershell_lex(script):
    uncommented = list(script)
    code_mask = list(script)
    quote = None
    here_quote = None
    index = 0

    def blank(chars, start, end):
        for position in range(start, end):
            if chars[position] not in "\r\n":
                chars[position] = " "

    while index < len(script):
        if here_quote is not None:
            terminator = f"{here_quote}@"
            if (index == 0 or script[index - 1] == "\n") and script.startswith(terminator, index):
                blank(code_mask, index, index + 2)
                here_quote = None
                index += 2
            else:
                blank(code_mask, index, index + 1)
                index += 1
            continue

        if quote is not None:
            if quote == '"' and script[index] == "`" and index + 1 < len(script):
                blank(code_mask, index, index + 2)
                index += 2
                continue
            if quote == "'" and script.startswith("''", index):
                blank(code_mask, index, index + 2)
                index += 2
                continue
            current = script[index]
            blank(code_mask, index, index + 1)
            index += 1
            if current == quote:
                quote = None
            continue

        if script.startswith("<#", index):
            depth = 1
            end = index + 2
            while end < len(script) and depth > 0:
                if script.startswith("<#", end):
                    depth += 1
                    end += 2
                elif script.startswith("#>", end):
                    depth -= 1
                    end += 2
                else:
                    end += 1
            if depth != 0:
                raise AssertionError("Unterminated PowerShell block comment")
            blank(uncommented, index, end)
            blank(code_mask, index, end)
            index = end
            continue

        if script[index] == "#":
            end = script.find("\n", index)
            if end == -1:
                end = len(script)
            blank(uncommented, index, end)
            blank(code_mask, index, end)
            index = end
            continue

        if script[index:index + 2] in ("@'", '@"'):
            line_end = script.find("\n", index)
            if line_end == -1:
                line_end = len(script)
            if not script[index + 2:line_end].strip():
                here_quote = script[index + 1]
                blank(code_mask, index, index + 2)
                index += 2
                continue

        if script[index] in ("'", '"'):
            quote = script[index]
            blank(code_mask, index, index + 1)
        index += 1

    if quote is not None or here_quote is not None:
        raise AssertionError("Unterminated PowerShell string")
    return "".join(uncommented), "".join(code_mask)


def powershell_function_block(script, function_name):
    uncommented, code_mask = powershell_lex(script)
    declarations = list(re.finditer(r"(?m)^[ \t]*function[ \t]+([\w-]+)[ \t]*\{", code_mask))
    matches = [match for match in declarations if match.group(1) == function_name]
    if len(matches) != 1:
        raise AssertionError(f"Expected one PowerShell function {function_name}, got {len(matches)}")
    start = matches[0].start()
    end = next((match.start() for match in declarations if match.start() > start), len(script))
    return uncommented[start:end]


def powershell_scenario_block(script):
    uncommented, code_mask = powershell_lex(script)
    declarations = list(re.finditer(r"(?m)^[ \t]*function[ \t]+[\w-]+[ \t]*\{", code_mask))
    search_start = declarations[-1].start() if declarations else 0
    match = re.search(r"(?m)^try[ \t]*\{", code_mask[search_start:])
    if match is None:
        raise AssertionError("Top-level PowerShell try block not found")
    return uncommented[search_start + match.start():]


def powershell_param_block(script):
    uncommented, code_mask = powershell_lex(script)
    match = re.match(r"\s*param[ \t]*\(", code_mask)
    if match is None:
        raise AssertionError("Top-level PowerShell param block not found")
    open_parenthesis = code_mask.find("(", match.start(), match.end())
    depth = 0
    for index in range(open_parenthesis, len(code_mask)):
        if code_mask[index] == "(":
            depth += 1
        elif code_mask[index] == ")":
            depth -= 1
            if depth == 0:
                return uncommented[match.start():index + 1]
    raise AssertionError("Unterminated top-level PowerShell param block")


def powershell_logical_lines(script):
    joined = re.sub(r"`\r?\n[ \t]*", " ", script)
    return [line.strip() for line in joined.splitlines() if line.strip()]


def powershell_named_arguments(command):
    value = r"'(?:''|[^'])*'|\$(?:null|[A-Za-z_]\w*)|-?\d+"
    matches = re.findall(rf"-([A-Za-z][\w]*)[ \t]+({value})", command)
    arguments = {}
    for name, argument in matches:
        if name in arguments:
            raise AssertionError(f"Duplicate PowerShell parameter in command: {name}")
        arguments[name] = argument
    return arguments


def mysql_utf8_hex_literal(value):
    return (
        f"(CONVERT(X'{value.encode('utf-8').hex().upper()}' USING utf8mb4) "
        "COLLATE utf8mb4_unicode_ci)"
    )


class ProjectProcessFlowContractTest(unittest.TestCase):

    def test_flow_script_covers_business_and_bpm_http_paths(self):
        script = FLOW_SCRIPT.read_text(encoding="utf-8")
        required_routes = (
            "/project/plan-approval/create",
            "/project/plan-approval/submit",
            "/project/plan-approval/withdraw",
            "/project/cost-apply/create",
            "/project/cost-apply/submit",
            "/project/material-requisition/create",
            "/project/material-requisition/submit",
            "/project/approval/task/todo-page",
            "/project/approval/task/approve",
            "/project/approval/task/reject",
            "/project/cost-ledger/page",
            "/project/stock-ledger/page",
            "/project/material/get",
        )
        for route in required_routes:
            self.assertIn(route, script)
        for actor in ("bpmleader", "bpmprod", "bpmpurchase", "bpmfinance"):
            self.assertIn(actor, script)
        for outcome in ("approved", "confirmed", "rejected", "withdrawn"):
            self.assertIn(outcome, script)
        self.assertIn("repeated approval", script)
        self.assertIn("successful=5 failed=0", script)

    def test_fixture_has_isolated_role_accounts_and_business_prerequisites(self):
        fixture = FIXTURE_SQL.read_text(encoding="utf-8")
        for user_id, username in (
            (910001, "bpmleader"),
            (910002, "bpmprod"),
            (910003, "bpmpurchase"),
            (910004, "bpmfinance"),
        ):
            self.assertIn(str(user_id), fixture)
            self.assertIn(username, fixture)
        for role in ("project_prod_admin", "project_purchase", "project_finance"):
            self.assertIn(role, fixture)
        self.assertIn("SELECT 910001 AS user_id, 'project_leader' AS role_code", fixture)
        self.assertNotIn("SELECT 910001 AS user_id, 'project_prod_admin' AS role_code", fixture)
        self.assertIn("leader_user_id = 910001", fixture)
        self.assertIn("E2E-BPM-PROJECT", fixture)
        self.assertIn("E2E-BPM-MATERIAL", fixture)

    def test_missing_definition_submission_fails_before_deployment(self):
        flow_script = FLOW_SCRIPT.read_text(encoding="utf-8")
        orchestrator = ORCHESTRATOR_SCRIPT.read_text(encoding="utf-8")
        flow_scenario = powershell_scenario_block(flow_script)
        orchestrator_lines = powershell_logical_lines(powershell_scenario_block(orchestrator))

        self.assertIn("[switch] $VerifyMissingDefinitions", powershell_param_block(flow_script))
        self.assertIn("missing-definitions", flow_scenario)
        self.assertIn("processInstanceId", flow_scenario)
        missing_definition_index = next(
            index for index, line in enumerate(orchestrator_lines)
            if re.match(r"^&[ \t]+pwsh\b.*-File[ \t]+\$flowVerifyScriptPath\b", line)
            and re.search(r"(?:^|[ \t])-VerifyMissingDefinitions(?:[ \t]|$)", line)
        )
        deploy_index = next(
            index for index, line in enumerate(orchestrator_lines)
            if re.match(r"^&[ \t]+pwsh\b.*-File[ \t]+\$deployScriptPath\b", line)
        )
        self.assertLess(missing_definition_index, deploy_index)

    def test_orchestrator_passes_isolated_mysql_to_each_flow_verifier(self):
        orchestrator = ORCHESTRATOR_SCRIPT.read_text(encoding="utf-8")
        lines = powershell_logical_lines(powershell_scenario_block(orchestrator))
        invocations = [
            line for line in lines
            if re.match(r"^&[ \t]+pwsh\b.*-File[ \t]+\$flowVerifyScriptPath\b", line)
        ]

        self.assertEqual(2, len(invocations))
        for invocation in invocations:
            for name, value in (
                ("MySqlContainerName", "$mysqlContainerName"),
                ("MySqlRootPassword", "$rootPassword"),
                ("MySqlDatabaseName", "$databaseName"),
            ):
                self.assertRegex(
                    invocation,
                    rf"(?:^|[ \t])-{name}[ \t]+{re.escape(value)}(?:[ \t]|$)",
                )
        self.assertEqual(
            1,
            sum(
                bool(re.search(r"(?:^|[ \t])-VerifyMissingDefinitions(?:[ \t]|$)", invocation))
                for invocation in invocations
            ),
        )

    def test_flow_script_has_fail_loud_exact_operation_log_sql_contract(self):
        script = FLOW_SCRIPT.read_text(encoding="utf-8")
        param_block = powershell_param_block(script)

        for parameter in (
            "[string] $MySqlContainerName",
            "[string] $MySqlRootPassword",
            "[string] $MySqlDatabaseName",
        ):
            self.assertIn(parameter, param_block)

        query_helper = powershell_function_block(script, "Invoke-MySqlQuery")
        self.assertRegex(
            query_helper,
            re.compile(
                r'docker exec.*MYSQL_PWD=\$MySqlRootPassword.*'
                r'\$MySqlContainerName.*mysql.*\$MySqlDatabaseName',
                re.DOTALL,
            ),
        )
        self.assertIn("$queryExitCode = $LASTEXITCODE", query_helper)
        self.assertIn("if ($queryExitCode -ne 0)", query_helper)
        self.assertIn("throw", query_helper)

        assertion_helper = powershell_function_block(script, "Assert-OperationLog")
        for parameter in ("ExpectedReason", "ExpectedRemark"):
            self.assertRegex(
                assertion_helper,
                re.compile(
                    rf"\[Parameter\(Mandatory = \$true\)\]\s*"
                    rf"\[AllowNull\(\)\]\s*\[AllowEmptyString\(\)\]\s*"
                    rf"\[object\]\s+\${parameter}\b",
                    re.MULTILINE,
                ),
            )
        for sql_contract in (
            "SELECT COUNT(*)",
            "project_operation_log",
            "tenant_id",
            "object_code",
            "biz_id",
            "action_type",
            "operator_user_id",
            "JSON_LENGTH(before_snapshot)",
            "JSON_LENGTH(after_snapshot)",
            "CASE WHEN reason IS NULL THEN 1 ELSE 0 END",
            "CASE WHEN reason IS NULL THEN '-' ELSE CONCAT('X', HEX(CONVERT(reason USING utf8mb4))) END",
            "CASE WHEN remark IS NULL THEN 1 ELSE 0 END",
            "CASE WHEN remark IS NULL THEN '-' ELSE CONCAT('X', HEX(CONVERT(remark USING utf8mb4))) END",
        ):
            self.assertIn(sql_contract, assertion_helper)
        for comparison in (
            "if ($count -ne 1)",
            "if ($actualOperatorUserId -ne $OperatorUserId)",
            "$fields[1] -ne '1'",
            "$fields[2] -ne '1'",
            "if ($actualReasonIsNull -ne $expectedReasonIsNull)",
            "if ($fields[4] -cne $expectedReasonValue)",
            "if ($actualRemarkIsNull -ne $expectedRemarkIsNull)",
            "if ($fields[6] -cne $expectedRemarkValue)",
        ):
            self.assertIn(comparison, assertion_helper)
        self.assertIn('-split "`t", 7', assertion_helper)
        self.assertIn("if ($fields.Count -ne 7)", assertion_helper)
        self.assertNotIn("COALESCE", assertion_helper)
        self.assertNotIn("<NULL>", assertion_helper)

    def test_mysql_literal_uses_utf8_hex_for_edge_cases(self):
        script = FLOW_SCRIPT.read_text(encoding="utf-8")
        literal_helper = powershell_function_block(script, "ConvertTo-MySqlStringLiteral")

        self.assertIn("[System.Text.Encoding]::UTF8.GetBytes($Value)", literal_helper)
        self.assertIn("[Convert]::ToHexString($utf8Bytes)", literal_helper)
        self.assertIn(
            'return "(CONVERT(X\'$hex\' USING utf8mb4) COLLATE utf8mb4_unicode_ci)"',
            literal_helper,
        )
        self.assertNotIn("$Value.Replace", literal_helper)
        for value, expected in (
            ("", "(CONVERT(X'' USING utf8mb4) COLLATE utf8mb4_unicode_ci)"),
            ("\\", "(CONVERT(X'5C' USING utf8mb4) COLLATE utf8mb4_unicode_ci)"),
            ("'", "(CONVERT(X'27' USING utf8mb4) COLLATE utf8mb4_unicode_ci)"),
            ("项目✓", "(CONVERT(X'E9A1B9E79BAEE29C93' USING utf8mb4) "
                    "COLLATE utf8mb4_unicode_ci)"),
        ):
            self.assertEqual(expected, mysql_utf8_hex_literal(value))

    def test_real_flow_scenarios_assert_exact_operation_logs(self):
        script = FLOW_SCRIPT.read_text(encoding="utf-8")
        scenario = powershell_scenario_block(script)
        lines = powershell_logical_lines(scenario)
        calls = [
            powershell_named_arguments(line)
            for line in lines
            if re.match(r"^Assert-OperationLog\b", line)
        ]

        def expected_call(object_code, biz_id, action_type, operator_user_id, reason, remark):
            return {
                "ObjectCode": f"'{object_code}'",
                "BizId": biz_id,
                "ActionType": f"'{action_type}'",
                "OperatorUserId": str(operator_user_id),
                "ExpectedReason": reason,
                "ExpectedRemark": remark,
            }

        expected_calls = (
            expected_call("project_plan_approval", "$approvedPlanId", "plan_submit", 1, "$null", "$null"),
            expected_call("project_plan_approval", "$approvedPlanId", "plan_approve", 910003,
                          "$null", "$planApproveReason"),
            expected_call("project_cost_apply", "$costId", "cost_apply_submit", 1, "$null", "$null"),
            expected_call("project_cost_apply", "$costId", "cost_apply_approve", 910004,
                          "$costApproveReason", "$null"),
            expected_call("project_cost_apply", "$costId", "cost_apply_approve", 910004,
                          "$costApproveReason", "$null"),
            expected_call("project_material_requisition", "$materialRequisitionId",
                          "material_requisition_submit", 1, "$null", "$null"),
            expected_call("project_material_requisition", "$materialRequisitionId",
                          "material_requisition_approve", 910003, "$materialApproveReason", "$null"),
            expected_call("project_material_requisition", "$materialRequisitionId",
                          "material_requisition_approve", 910003, "$materialApproveReason", "$null"),
            expected_call("project_plan_approval", "$rejectedPlanId", "plan_reject", 910003,
                          "$rejectReason", "$null"),
            expected_call("project_plan_approval", "$withdrawnPlanId", "plan_withdraw", 1,
                          "$withdrawReason", "$null"),
        )
        self.assertEqual(expected_calls, tuple(calls))

        new_plan_helper = powershell_function_block(script, "New-PlanAndSubmit")
        self.assertNotRegex(new_plan_helper, r"(?m)^[ \t]*remark[ \t]*=")

        for task_id, action_type, biz_id in (
            ("$costFinalTaskId", "cost_apply_approve", "$costId"),
            ("$materialFinalTaskId", "material_requisition_approve", "$materialRequisitionId"),
        ):
            repeat_index = next(
                index for index, line in enumerate(lines)
                if line == f"Assert-RepeatedApprovalFails -Token "
                f"{'$financeToken' if task_id == '$costFinalTaskId' else '$purchaseToken'} -TaskId {task_id}"
            )
            self.assertTrue(lines[repeat_index + 1].startswith("Assert-OperationLog "))
            repeated_log = powershell_named_arguments(lines[repeat_index + 1])
            self.assertEqual(f"'{action_type}'", repeated_log["ActionType"])
            self.assertEqual(biz_id, repeated_log["BizId"])

        compact = " ".join(lines)
        for assignment in (
            "$planApproveReason = 'approved by plan_purchase'",
            "$costApproveReason = 'approved by cost_finance'",
            "$materialApproveReason = 'approved by material_purchase'",
            "$rejectReason = 'E2E rejection'",
            "$withdrawReason = 'E2E cancellation'",
        ):
            self.assertIn(assignment, compact)
        self.assertIn("[Uri]::EscapeDataString($withdrawReason)", compact)
        for approval_request in (
            "-TaskDefinitionKey 'plan_purchase' -Reason $planApproveReason",
            "-TaskDefinitionKey 'cost_finance' -Reason $costApproveReason",
            "-TaskDefinitionKey 'material_purchase' -Reason $materialApproveReason",
        ):
            self.assertIn(approval_request, compact)

    def test_approval_helper_sends_the_caller_supplied_reason(self):
        script = FLOW_SCRIPT.read_text(encoding="utf-8")
        todo_helper = powershell_function_block(script, "Get-TodoTask")
        approval_helper = powershell_function_block(script, "Approve-Task")

        self.assertNotIn("[string] $Reason", todo_helper)
        self.assertIn("[Parameter(Mandatory = $true)] [string] $Reason", approval_helper)
        self.assertIn("reason = $Reason", approval_helper)


if __name__ == "__main__":
    unittest.main()
