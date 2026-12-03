"""Run: python -m unittest discover -s tests -p backend_test.py -v"""
import json
from pathlib import Path
import tempfile
import threading
import unittest
import urllib.error
import urllib.request

from backend.server import ApiError, SentinelaServer, Store, digest, password_matches


class BackendTests(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.now = 1800000000.0
        self.store = Store(Path(self.directory.name) / "test.sqlite3", lambda: self.now)
        self.secrets = self.store.initialize("owner", "a very long private password")
        self.token, self.csrf = self.store.login("owner", "a very long private password", "test")

    def tearDown(self):
        self.store.db.close()
        self.directory.cleanup()

    def assert_api_error(self, status, function, *args, **kwargs):
        with self.assertRaises(ApiError) as context:
            function(*args, **kwargs)
        self.assertEqual(status, context.exception.status)

    def sync(self, **values):
        return self.store.sync(self.secrets["device_token"], {"state":"PROTEGIDO", "battery":78, "connectivity":"wifi", **values})

    def test_credentials_hashed_and_not_exported(self):
        self.assertTrue(password_matches("a very long private password", self.store.config("password")))
        report = json.dumps(self.store.export())
        for secret in [self.secrets["device_token"], self.secrets["recovery_codes"][0], self.store.config("password"), self.token, self.csrf]:
            self.assertNotIn(secret, report)
        self.assertEqual(digest(self.secrets["device_token"]), self.store.config("device_token"))

    def test_bad_login_and_unicode_username_rejected(self):
        self.assert_api_error(401, self.store.login, "owner", "wrong", "bad")
        self.assert_api_error(401, self.store.login, "usuário", "a very long private password", "unicode")

    def test_login_rate_limit_persisted(self):
        for _ in range(5):
            self.assert_api_error(401, self.store.login, "owner", "wrong", "attacker")
        self.assert_api_error(429, self.store.login, "owner", "wrong", "attacker")
        self.now += 301
        self.store.login("owner", "a very long private password", "attacker")

    def test_csrf_and_session_expiration(self):
        self.assert_api_error(403, self.store.session, self.token, "forged")
        self.now += 3601
        self.assert_api_error(401, self.store.session, self.token)

    def test_device_cannot_use_owner_session(self):
        self.assert_api_error(401, self.store.sync, self.token, {})
        self.assert_api_error(401, self.store.session, self.secrets["device_token"])

    def test_command_receipt_execution_and_idempotency(self):
        command = self.store.command("BLOQUEAR")
        self.assertEqual("pending", command["status"])
        self.assertEqual(command["id"], self.sync()["commands"][0]["id"])
        ack = {"id":command["id"], "status":"received"}
        self.sync(acks=[ack])
        self.sync(acks=[ack])
        self.sync(acks=[{**ack, "status":"executed", "detail":"Tela bloqueada"}])
        self.sync(acks=[{**ack, "status":"executed"}])
        self.assertEqual([], self.sync()["commands"])
        self.assertEqual("executed", self.store.status()["commands"][0]["status"])

    def test_cannot_ack_execution_before_receipt(self):
        command = self.store.command("STATUS")
        self.assert_api_error(409, self.sync, acks=[{"id":command["id"], "status":"executed"}])
        self.assertEqual("pending", self.store.status()["commands"][0]["status"])

    def test_failed_requires_receipt(self):
        command = self.store.command("ESCANDALO")
        self.sync(acks=[{"id":command["id"], "status":"received"}])
        self.sync(acks=[{"id":command["id"], "status":"failed", "detail":"Permissão indisponível"}])
        self.assertEqual("failed", self.store.status()["commands"][0]["status"])

    def test_expired_command_never_delivered_or_executed(self):
        command = self.store.command("ROUBADO", 15)
        self.now += 16
        self.assertEqual([], self.sync()["commands"])
        response = self.sync(acks=[{"id":command["id"], "status":"received"}])
        self.assertEqual([{"id":command["id"], "status":"expired"}], response["rejected_acks"])
        self.assertEqual("expired", self.store.status()["commands"][0]["status"])

    def test_late_result_does_not_poison_outbox_or_confirm_execution(self):
        old = self.store.command("ROUBADO", 15)
        self.sync(acks=[{"id":old["id"], "status":"received"}])
        self.now += 16
        new = self.store.command("STATUS", 120)
        response = self.sync(acks=[{"id":old["id"], "status":"executed", "detail":"Chegou tarde"}])
        self.assertEqual([{"id":old["id"], "status":"expired"}], response["rejected_acks"])
        self.assertEqual(new["id"], response["commands"][0]["id"])
        self.assertEqual("expired", next(c for c in self.store.status()["commands"] if c["id"] == old["id"])["status"])

    def test_received_command_also_expires(self):
        command = self.store.command("ROUBADO", 15)
        self.sync(acks=[{"id":command["id"], "status":"received"}])
        self.now += 16
        self.assertEqual([], self.sync()["commands"])

    def test_invalid_commands_ttl_and_bounded_queue(self):
        self.assert_api_error(400, self.store.command, "FORMATAR")
        self.assert_api_error(400, self.store.command, "STATUS", 3600)
        for _ in range(20):
            self.store.command("STATUS")
        self.assert_api_error(429, self.store.command, "STATUS")

    def test_master_needs_two_steps_and_single_use_factor(self):
        self.assert_api_error(403, self.store.command, "VINGANCA")
        prepared = self.store.prepare_master(self.token, "a very long private password", "test-master")
        self.assert_api_error(403, self.store.confirm_master, self.token, prepared["challenge"], "bad", "CONFIRMO VINGANCA", "master-confirm")
        code = self.secrets["recovery_codes"][0]
        result = self.store.confirm_master(self.token, prepared["challenge"], code, "CONFIRMO VINGANCA", "master-confirm")
        command = self.sync()["commands"][0]
        self.assertEqual(result["id"], command["id"])
        self.assertTrue(command["owner_confirmed"])
        self.assert_api_error(403, self.store.confirm_master, self.token, prepared["challenge"], code, "CONFIRMO VINGANCA", "master-confirm")

    def test_master_challenge_expires_and_is_bound_to_session(self):
        prepared = self.store.prepare_master(self.token, "a very long private password", "master")
        other, _ = self.store.login("owner", "a very long private password", "other")
        self.assert_api_error(403, self.store.confirm_master, other, prepared["challenge"], self.secrets["recovery_codes"][0], "CONFIRMO VINGANCA", "confirm")
        self.now += 121
        self.assert_api_error(403, self.store.confirm_master, self.token, prepared["challenge"], self.secrets["recovery_codes"][0], "CONFIRMO VINGANCA", "confirm")

    def test_recovery_consumes_code_and_revokes_sessions(self):
        code = self.secrets["recovery_codes"][0]
        self.store.recover("owner", code, "another very long password", "recovery")
        self.assert_api_error(401, self.store.session, self.token)
        self.assert_api_error(401, self.store.recover, "owner", code, "new extremely long password", "recovery")
        self.store.login("owner", "another very long password", "new-login")

    def test_telemetry_validation_last_known_location_and_history(self):
        loc = {"latitude":-23.5,"longitude":-46.6,"accuracy":12.0,"timestamp":self.now-500}
        self.sync(location=loc)
        self.now += 20
        self.sync(location=None)
        report = self.store.status()
        self.assertEqual(loc, report["telemetry"]["location"])
        self.assertEqual(self.now, report["last_seen"])
        self.assertEqual(loc["timestamp"], report["telemetry"]["location"]["timestamp"])
        self.assert_api_error(400, self.sync, location={**loc,"latitude":float("nan")})
        self.assert_api_error(400, self.sync, location={**loc,"timestamp":self.now+9999})
        self.assert_api_error(400, self.sync, battery=-1)

    def test_ack_only_does_not_reset_telemetry(self):
        self.sync()
        self.store.sync(self.secrets["device_token"], {"acks":[]})
        data = self.store.status()["telemetry"]
        self.assertEqual("PROTEGIDO", data["state"])
        self.assertEqual(78, data["battery"])
        self.assertEqual("wifi", data["connectivity"])

    def test_invalid_unicode_rejected_without_database_error(self):
        self.assert_api_error(400, self.sync, connectivity="\ud800")

    def test_event_retry_deduplicated_and_batch_atomic(self):
        event = {"id":"one", "kind":"ble_lost", "detail":"timeout", "timestamp":self.now}
        self.sync(events=[event])
        self.sync(events=[event])
        self.assertEqual(1, sum(e["kind"]=="device:ble_lost" for e in self.store.status()["events"]))
        self.assert_api_error(400, self.sync, events=[{**event,"id":"two"}, {"kind":[]}])
        self.assertFalse(any(e["id"]=="device:two" for e in self.store.status()["events"]))

    def test_contacts_validation_and_forbidden_master_permission(self):
        self.assert_api_error(400, self.store.save_contact, {"name":"Amigo", "phone":"119999", "permissions":["STATUS"]})
        self.assert_api_error(400, self.store.save_contact, {"name":"Amigo", "phone":"+5511999999999", "permissions":["VINGANCA"]})
        result = self.store.save_contact({"name":"Amigo", "phone":"+5511999999999", "permissions":["STATUS"]})
        self.assertEqual(result["id"], self.store.status()["contacts"][0]["id"])


class HttpTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.directory = tempfile.TemporaryDirectory()
        cls.store = Store(Path(cls.directory.name)/"http.sqlite3")
        cls.secrets = cls.store.initialize("owner", "a very long private password")
        cls.server = SentinelaServer(("127.0.0.1", 0), cls.store, Path(__file__).resolve().parents[1]/"web")
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()
        cls.base = f"http://127.0.0.1:{cls.server.server_address[1]}"

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()
        cls.thread.join()
        cls.store.db.close()
        cls.directory.cleanup()

    def request(self, path, body=None, headers=None):
        headers = dict(headers or {})
        raw = None if body is None else json.dumps(body).encode()
        if body is not None:
            headers["Content-Type"]="application/json"
        request = urllib.request.Request(self.base+path, raw, headers)
        try:
            response = urllib.request.urlopen(request)
        except urllib.error.HTTPError as response:
            return response.code, response.headers, response.read()
        with response:
            return response.status, response.headers, response.read()

    def test_http_full_roundtrip_and_csrf(self):
        code, headers, body = self.request("/api/login", {"username":"owner","password":"a very long private password"})
        self.assertEqual(200, code)
        self.assertIn("HttpOnly",headers["Set-Cookie"])
        self.assertIn("SameSite=Strict",headers["Set-Cookie"])
        auth={"Cookie":headers["Set-Cookie"].split(";",1)[0], "X-CSRF-Token":json.loads(body)["csrf"]}
        self.assertEqual(403,self.request("/api/commands",{"command":"STATUS"},{"Cookie":auth["Cookie"]})[0])
        code, _, body = self.request("/api/commands",{"command":"STATUS"},auth)
        self.assertEqual(201,code)
        identifier=json.loads(body)["id"]
        device={"Authorization":"Bearer "+self.secrets["device_token"]}
        code, _, body=self.request("/api/device/sync",{"state":"PROTEGIDO","battery":50,"connectivity":"wifi"},device)
        self.assertEqual(200,code)
        self.assertEqual(identifier,json.loads(body)["commands"][0]["id"])
        code, _, body=self.request("/api/device/sync",{"acks":[{"id":identifier,"status":"received"}]},device)
        self.assertEqual(200,code)
        self.assertEqual("received",json.loads(body)["commands"][0]["status"])
        code, _, body=self.request("/api/device/sync",{"acks":[{"id":identifier,"status":"executed","detail":"Estado real consultado"}]},device)
        self.assertEqual(200,code)
        self.assertEqual([],json.loads(body)["commands"])
        code, _, body=self.request("/api/status",headers=auth)
        self.assertEqual(200,code)
        self.assertEqual("executed",next(c for c in json.loads(body)["commands"] if c["id"]==identifier)["status"])
        self.assertEqual(401,self.request("/api/commands",{"command":"ROUBADO"},device)[0])
        self.assertEqual(200,self.request("/api/logout",{},auth)[0])
        self.assertEqual(401,self.request("/api/status",headers=auth)[0])

    def test_host_origin_and_unauthenticated_reads_rejected(self):
        self.assertEqual(403,self.request("/",headers={"Host":"evil.invalid"})[0])
        self.assertEqual(403,self.request("/api/login",{"username":"owner","password":"a very long private password"},{"Origin":"https://evil.invalid"})[0])
        self.assertEqual(401,self.request("/api/status")[0])
        self.assertEqual(401,self.request("/api/report")[0])
        self.assertEqual(401,self.request("/api/device/sync",{})[0])

    def test_static_allowlist_security_headers(self):
        code, headers, body=self.request("/")
        self.assertEqual(200,code)
        self.assertIn(b"SENTINELA",body)
        self.assertEqual("DENY",headers["X-Frame-Options"])
        self.assertEqual("no-store",headers["Cache-Control"])
        self.assertIn("frame-ancestors 'none'",headers["Content-Security-Policy"])
        self.assertEqual(404,self.request("/../backend/server.py")[0])
        self.assertEqual(200,self.request("/app.js")[0])
        self.assertEqual(200,self.request("/style.css")[0])


if __name__ == "__main__":
    unittest.main()
