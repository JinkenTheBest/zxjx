import json
import subprocess
import threading
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlparse


REPO_ROOT = Path(__file__).resolve().parents[2]
DEPLOY_SCRIPT = REPO_ROOT / "script" / "bpmn" / "deploy-project-processes.ps1"


class YudaoStubHandler(BaseHTTPRequestHandler):
    role_ids = {
        "project_prod_admin": 101,
        "project_purchase": 102,
        "project_finance": 103,
    }
    models = {}
    definitions = {}
    requests = []

    def log_message(self, *_args):
        return

    def do_GET(self):
        self._record()
        parsed = urlparse(self.path)
        path = parsed.path.removeprefix("/admin-api")
        query = parse_qs(parsed.query)
        if path == "/system/user/profile/get":
            return self._success({"id": 7})
        if path == "/system/role/page":
            code = query.get("code", [""])[0]
            role_id = self.role_ids.get(code)
            roles = [] if role_id is None else [{"id": role_id, "code": code, "status": 0}]
            return self._success({"list": roles, "total": len(roles)})
        if path == "/bpm/model/list":
            return self._success(list(self.models.values()))
        if path == "/bpm/process-definition/get":
            key = query.get("key", [""])[0]
            return self._success(self.definitions.get(key))
        return self._not_found(path)

    def do_POST(self):
        self._record()
        parsed = urlparse(self.path)
        path = parsed.path.removeprefix("/admin-api")
        query = parse_qs(parsed.query)
        if path == "/bpm/model/create":
            body = self._json_body()
            model_id = f"model-{body['key']}"
            self.models[body["key"]] = {**body, "id": model_id}
            return self._success(model_id)
        if path == "/bpm/model/deploy":
            model_id = query.get("id", [""])[0]
            model = next((item for item in self.models.values() if item["id"] == model_id), None)
            if model is None:
                return self._failure(404, f"model not found: {model_id}")
            previous = self.definitions.get(model["key"])
            version = 1 if previous is None else previous["version"] + 1
            self.definitions[model["key"]] = {
                "id": f"{model['key']}:1:stub",
                "key": model["key"],
                "version": version,
            }
            return self._success(True)
        return self._not_found(path)

    def do_PUT(self):
        self._record()
        path = urlparse(self.path).path.removeprefix("/admin-api")
        if path == "/bpm/model/update":
            body = self._json_body()
            self.models[body["key"]] = body
            return self._success(True)
        return self._not_found(path)

    def _record(self):
        self.requests.append({
            "method": self.command,
            "path": self.path,
            "authorization": self.headers.get("Authorization"),
            "tenant_id": self.headers.get("tenant-id"),
        })

    def _json_body(self):
        length = int(self.headers.get("Content-Length", "0"))
        return json.loads(self.rfile.read(length).decode("utf-8"))

    def _success(self, data):
        self._write(200, {"code": 0, "data": data, "msg": ""})

    def _failure(self, code, message):
        self._write(200, {"code": code, "data": None, "msg": message})

    def _not_found(self, path):
        self._write(404, {"code": 404, "data": None, "msg": f"unhandled path: {path}"})

    def _write(self, status, payload):
        content = json.dumps(payload).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(content)))
        self.end_headers()
        self.wfile.write(content)


class DeployProjectProcessesTest(unittest.TestCase):

    def setUp(self):
        YudaoStubHandler.role_ids = {
            "project_prod_admin": 101,
            "project_purchase": 102,
            "project_finance": 103,
        }
        YudaoStubHandler.models = {}
        YudaoStubHandler.definitions = {}
        YudaoStubHandler.requests = []
        self.server = ThreadingHTTPServer(("127.0.0.1", 0), YudaoStubHandler)
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        self.base_url = f"http://127.0.0.1:{self.server.server_port}/admin-api"

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join(timeout=5)

    def test_deploys_all_models_with_resolved_role_ids_and_verifies_versions(self):
        result = self.run_script()
        update_result = self.run_script()

        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertEqual(0, update_result.returncode, update_result.stdout + update_result.stderr)
        self.assertIn("requested=3 successful=3 failed=0", result.stdout)
        self.assertIn("requested=3 successful=3 failed=0", update_result.stdout)
        self.assertEqual({
            "project_cost_apply",
            "project_material_requisition",
            "project_plan_approval",
        }, set(YudaoStubHandler.models))
        for model in YudaoStubHandler.models.values():
            self.assertNotIn("__PROJECT_ROLE_", model["bpmnXml"])
            self.assertEqual([7], model["managerUserIds"])
            self.assertEqual(10, model["type"])
            self.assertEqual(20, model["formType"])
        self.assertIn('candidateParam="101"', YudaoStubHandler.models["project_cost_apply"]["bpmnXml"])
        self.assertIn('candidateParam="102"',
                      YudaoStubHandler.models["project_material_requisition"]["bpmnXml"])
        self.assertIn('candidateParam="103"', YudaoStubHandler.models["project_cost_apply"]["bpmnXml"])
        self.assertTrue(all(item["authorization"] == "Bearer test-token"
                            for item in YudaoStubHandler.requests))
        self.assertTrue(all(item["tenant_id"] == "1" for item in YudaoStubHandler.requests))
        self.assertEqual(3, sum(1 for item in YudaoStubHandler.requests
                                if item["method"] == "PUT" and "/bpm/model/update" in item["path"]))
        self.assertTrue(all(definition["version"] == 2
                            for definition in YudaoStubHandler.definitions.values()))

    def test_missing_required_role_fails_loudly_without_partial_deployment(self):
        del YudaoStubHandler.role_ids["project_finance"]

        result = self.run_script()

        self.assertNotEqual(0, result.returncode)
        self.assertIn("requested=3 successful=0 failed=3", result.stdout)
        self.assertIn("project_finance", result.stdout)
        self.assertEqual({}, YudaoStubHandler.models)

    def run_script(self):
        return subprocess.run(
            [
                "pwsh", "-NoProfile", "-File", str(DEPLOY_SCRIPT),
                "-BaseUrl", self.base_url,
                "-Token", "test-token",
                "-TenantId", "1",
            ],
            cwd=REPO_ROOT,
            capture_output=True,
            text=True,
            encoding="utf-8",
            timeout=60,
            check=False,
        )


if __name__ == "__main__":
    unittest.main()
