"""Personal SENTINELA server. Python 3.12+, standard library only."""
from __future__ import annotations

import argparse
import hashlib
import hmac
import http.cookies
import ipaddress
import json
import math
import os
from pathlib import Path
import re
import secrets
import sqlite3
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlsplit

COMMANDS = frozenset({"ROUBADO", "ESCANDALO", "LOCALIZAR", "BLOQUEAR", "STATUS", "SILENCIO", "SOS", "PARAR", "VINGANCA"})
STATES = frozenset({"DESARMADO", "PROTEGIDO", "AFASTAMENTO_SUSPEITO", "CONTAGEM_REGRESSIVA", "ROUBADO", "SOS", "VINGANCA", "RECUPERADO", "SIMULACAO"})
SESSION_SECONDS = 3600
MAX_BODY = 131072


class ApiError(Exception):
    def __init__(self, status: int, message: str):
        self.status, self.message = status, message


def digest(value: str) -> str:
    return hashlib.sha256(value.encode()).hexdigest()


def password_hash(password: str) -> str:
    if len(password) < 14 or len(password) > 256:
        raise ValueError("Use senha com 14 a 256 caracteres.")
    salt = secrets.token_bytes(16)
    key = hashlib.scrypt(password.encode(), salt=salt, n=16384, r=8, p=1)
    return f"scrypt${salt.hex()}${key.hex()}"


def password_matches(password: str, encoded: str) -> bool:
    if not isinstance(password, str) or len(password) > 256:
        return False
    try:
        scheme, salt, expected = encoded.split("$")
        return scheme == "scrypt" and hmac.compare_digest(hashlib.scrypt(password.encode(), salt=bytes.fromhex(salt), n=16384, r=8, p=1).hex(), expected)
    except (ValueError, TypeError):
        return False


def short_text(value, name, limit=256):
    if not isinstance(value, str) or len(value) > limit:
        raise ApiError(400, f"Campo inválido: {name}.")
    try:
        value.encode("utf-8")
    except UnicodeEncodeError:
        raise ApiError(400, f"Texto Unicode inválido: {name}.")
    return value


def finite_number(value, name, low, high):
    if isinstance(value, bool) or not isinstance(value, (int, float)) or not math.isfinite(value) or not low <= value <= high:
        raise ApiError(400, f"Campo inválido: {name}.")
    return value


class Store:
    def __init__(self, path: str | Path, clock=time.time):
        self.path, self.clock = str(path), clock
        self.lock = threading.RLock()
        self.db = sqlite3.connect(self.path, check_same_thread=False)
        self.db.row_factory = sqlite3.Row
        self.db.executescript("""
            PRAGMA journal_mode=WAL;
            PRAGMA foreign_keys=ON;
            CREATE TABLE IF NOT EXISTS config (key TEXT PRIMARY KEY, value TEXT NOT NULL);
            CREATE TABLE IF NOT EXISTS recovery (hash TEXT PRIMARY KEY);
            CREATE TABLE IF NOT EXISTS sessions (hash TEXT PRIMARY KEY, csrf TEXT NOT NULL, expires REAL NOT NULL);
            CREATE TABLE IF NOT EXISTS challenges (hash TEXT PRIMARY KEY, session_hash TEXT NOT NULL, expires REAL NOT NULL);
            CREATE TABLE IF NOT EXISTS commands (id TEXT PRIMARY KEY, command TEXT NOT NULL, status TEXT NOT NULL,
                created_at REAL NOT NULL, expires_at REAL NOT NULL, updated_at REAL NOT NULL,
                owner_confirmed INTEGER NOT NULL DEFAULT 0, detail TEXT NOT NULL DEFAULT '');
            CREATE TABLE IF NOT EXISTS telemetry (id INTEGER PRIMARY KEY CHECK(id=1), payload TEXT NOT NULL, received_at REAL NOT NULL);
            CREATE TABLE IF NOT EXISTS events (id TEXT PRIMARY KEY, timestamp REAL NOT NULL, kind TEXT NOT NULL, detail TEXT NOT NULL);
            CREATE TABLE IF NOT EXISTS contacts (id TEXT PRIMARY KEY, name TEXT NOT NULL, phone TEXT UNIQUE NOT NULL, permissions TEXT NOT NULL);
            CREATE TABLE IF NOT EXISTS limits (key TEXT PRIMARY KEY, start REAL NOT NULL, count INTEGER NOT NULL);
        """)
        self.db.commit()

    def config(self, key):
        row = self.db.execute("SELECT value FROM config WHERE key=?", (key,)).fetchone()
        return row[0] if row else None

    def initialized(self):
        return self.config("password") is not None

    def initialize(self, username, password):
        with self.lock, self.db:
            if self.initialized():
                raise ValueError("Banco já inicializado. Não sobrescrevemos credenciais.")
            if not re.fullmatch(r"[A-Za-z0-9_.-]{3,64}", username):
                raise ValueError("Usuário deve ter 3 a 64 letras, números, ponto, traço ou sublinhado.")
            encoded = password_hash(password)
            device_token = secrets.token_urlsafe(32)
            codes = [secrets.token_hex(10) for _ in range(10)]
            self.db.executemany("INSERT INTO config VALUES (?,?)", [("username", username), ("password", encoded), ("device_token", digest(device_token))])
            self.db.executemany("INSERT INTO recovery VALUES (?)", [(digest(c),) for c in codes])
            return {"device_token": device_token, "recovery_codes": codes}

    def event(self, kind, detail="", event_id=None, timestamp=None):
        self.db.execute("INSERT OR IGNORE INTO events VALUES (?,?,?,?)", (event_id or secrets.token_hex(16), timestamp if timestamp is not None else self.clock(), kind, detail))

    def rate_limit(self, key, maximum=5, window=300):
        now = self.clock()
        with self.lock, self.db:
            row = self.db.execute("SELECT start,count FROM limits WHERE key=?", (key,)).fetchone()
            count = 1 if row is None or now - row["start"] >= window else row["count"] + 1
            start = now if count == 1 else row["start"]
            self.db.execute("INSERT OR REPLACE INTO limits VALUES (?,?,?)", (key, start, count))
        if count > maximum:
            raise ApiError(429, "Muitas tentativas. Aguarde cinco minutos.")

    def create_session(self):
        token, csrf = secrets.token_urlsafe(32), secrets.token_urlsafe(32)
        self.db.execute("DELETE FROM sessions WHERE expires<=?", (self.clock(),))
        self.db.execute("INSERT INTO sessions VALUES (?,?,?)", (digest(token), csrf, self.clock() + SESSION_SECONDS))
        return token, csrf

    def login(self, username, password, ip):
        self.rate_limit("login:" + ip)
        with self.lock, self.db:
            # Always perform password hashing, even when username is incorrect.
            correct = password_matches(password, self.config("password") or "")
            if not correct or not hmac.compare_digest(digest(str(username)), digest(self.config("username") or "")):
                self.event("login_rejected")
                # Commit rejected attempt log; don't expose which field failed.
                self.db.commit()
                raise ApiError(401, "Credenciais inválidas.")
            token, csrf = self.create_session()
            self.event("owner_login")
            return token, csrf

    def session(self, token, csrf=None):
        with self.lock:
            row = self.db.execute("SELECT * FROM sessions WHERE hash=? AND expires>?", (digest(token), self.clock())).fetchone()
            if not row:
                raise ApiError(401, "Sessão expirada. Entre novamente.")
            if csrf is not None and not hmac.compare_digest(row["csrf"], csrf):
                raise ApiError(403, "Proteção CSRF inválida.")
            return row

    def recover(self, username, code, new_password, ip):
        self.rate_limit("recover:" + ip)
        short_text(code, "code", 64)
        # Validate new password before consuming the single-use recovery code.
        try:
            encoded = password_hash(new_password)
        except (ValueError, TypeError):
            raise ApiError(400, "Use nova senha com 14 a 256 caracteres.")
        with self.lock, self.db:
            if username != self.config("username") or not self.db.execute("SELECT 1 FROM recovery WHERE hash=?", (digest(code),)).fetchone():
                raise ApiError(401, "Recuperação recusada.")
            self.db.execute("DELETE FROM recovery WHERE hash=?", (digest(code),))
            self.db.execute("UPDATE config SET value=? WHERE key='password'", (encoded,))
            self.db.execute("DELETE FROM sessions")
            self.db.execute("DELETE FROM challenges")
            self.event("owner_recovered")

    def expire_commands(self):
        self.db.execute("UPDATE commands SET status='expired',updated_at=? WHERE expires_at<=? AND status IN ('pending','received')", (self.clock(), self.clock()))

    def enqueue(self, command, ttl=120, owner_confirmed=False):
        if command not in COMMANDS:
            raise ApiError(400, "Comando inválido.")
        if command == "VINGANCA" and not owner_confirmed:
            raise ApiError(403, "VINGANCA exige confirmação reforçada em duas etapas.")
        finite_number(ttl, "ttl", 15, 300)
        now, identifier = self.clock(), secrets.token_hex(16)
        self.expire_commands()
        pending = self.db.execute("SELECT count(*) FROM commands WHERE status IN ('pending','received')").fetchone()[0]
        if pending >= 20:
            raise ApiError(429, "Fila cheia. Aguarde confirmação ou expiração.")
        self.db.execute("INSERT INTO commands (id,command,status,created_at,expires_at,updated_at,owner_confirmed) VALUES (?,?,'pending',?,?,?,?)", (identifier, command, now, now + ttl, now, int(owner_confirmed)))
        self.event("command_created", f"{identifier}:{command}")
        return {"id": identifier, "status": "pending", "expires_at": now + ttl}

    def command(self, command, ttl=120):
        with self.lock, self.db:
            return self.enqueue(command, ttl)

    def prepare_master(self, session_token, password, ip):
        self.rate_limit("master:" + ip)
        with self.lock, self.db:
            self.session(session_token)
            if not password_matches(password, self.config("password")):
                raise ApiError(401, "Reautenticação recusada.")
            challenge = secrets.token_urlsafe(32)
            self.db.execute("DELETE FROM challenges WHERE session_hash=? OR expires<=?", (digest(session_token), self.clock()))
            self.db.execute("INSERT INTO challenges VALUES (?,?,?)", (digest(challenge), digest(session_token), self.clock() + 120))
            self.event("master_prepared")
            return {"challenge": challenge, "expires_at": self.clock() + 120}

    def confirm_master(self, session_token, challenge, code, confirmation, ip):
        self.rate_limit("master-confirm:" + ip)
        short_text(challenge, "challenge", 128)
        short_text(code, "recovery_code", 64)
        if confirmation != "CONFIRMO VINGANCA":
            raise ApiError(400, "Confirmação explícita obrigatória.")
        with self.lock, self.db:
            self.session(session_token)
            row = self.db.execute("SELECT 1 FROM challenges WHERE hash=? AND session_hash=? AND expires>?", (digest(challenge), digest(session_token), self.clock())).fetchone()
            if not row or not self.db.execute("SELECT 1 FROM recovery WHERE hash=?", (digest(code),)).fetchone():
                raise ApiError(403, "Segundo fator ou desafio inválido.")
            result = self.enqueue("VINGANCA", 60, True)
            self.db.execute("DELETE FROM challenges WHERE hash=?", (digest(challenge),))
            self.db.execute("DELETE FROM recovery WHERE hash=?", (digest(code),))
            self.event("master_confirmed")
            return result

    def authenticate_device(self, token):
        expected = self.config("device_token") or ""
        if not token or not hmac.compare_digest(digest(token), expected):
            raise ApiError(401, "Dispositivo não autorizado.")

    def sync(self, token, data):
        self.authenticate_device(token)
        now = self.clock()
        with self.lock:
            previous = self.db.execute("SELECT payload FROM telemetry WHERE id=1").fetchone()
            last = json.loads(previous["payload"]) if previous else {}
        state = short_text(data.get("state", last.get("state", "DESARMADO")), "state", 32)
        if state not in STATES:
            raise ApiError(400, "Estado inválido.")
        battery = finite_number(data.get("battery", last.get("battery", 0)), "battery", 0, 100)
        connectivity = short_text(data.get("connectivity", last.get("connectivity", "unknown")), "connectivity", 128)
        location = data.get("location")
        if location is not None:
            if not isinstance(location, dict):
                raise ApiError(400, "Localização inválida.")
            location = {"latitude": finite_number(location.get("latitude"), "latitude", -90, 90),
                        "longitude": finite_number(location.get("longitude"), "longitude", -180, 180),
                        "accuracy": finite_number(location.get("accuracy"), "accuracy", 0, 1000000),
                        "timestamp": finite_number(location.get("timestamp"), "timestamp", 0, now + 300)}
        acks, events = data.get("acks", []), data.get("events", [])
        if not isinstance(acks, list) or not isinstance(events, list) or len(acks) > 40 or len(events) > 100:
            raise ApiError(400, "Lote inválido.")
        telemetry = {"state": state, "battery": battery, "connectivity": connectivity, "location": location}
        rejected_acks = []
        with self.lock, self.db:
            if location is None:
                previous = self.db.execute("SELECT payload FROM telemetry WHERE id=1").fetchone()
                if previous:
                    telemetry["location"] = json.loads(previous["payload"]).get("location")
            self.expire_commands()
            for ack in acks:
                if not isinstance(ack, dict):
                    raise ApiError(400, "Confirmação inválida.")
                identifier = short_text(ack.get("id"), "id", 64)
                status = short_text(ack.get("status"), "status", 16)
                detail = short_text(ack.get("detail", ""), "detail", 512)
                if status not in {"received", "executed", "failed"}:
                    raise ApiError(400, "Estado de confirmação inválido.")
                row = self.db.execute("SELECT status FROM commands WHERE id=?", (identifier,)).fetchone()
                if not row:
                    raise ApiError(404, "Comando desconhecido.")
                old = row["status"]
                if old == "expired":
                    # A valid receipt/result can cross the TTL boundary in transit.
                    # Consume it without poisoning the device's persistent outbox;
                    # the authoritative command remains expired, never executed.
                    rejected_acks.append({"id": identifier, "status": "expired"})
                    self.event("command_late_ack", identifier + ":" + status + ":" + detail, "lateack:" + identifier + ":" + status)
                    continue
                if old == status and status in {"received", "executed", "failed"}:
                    continue  # Network retries are idempotent.
                allowed = (old == "pending" and status == "received") or (old == "received" and status in {"executed", "failed"})
                if not allowed:
                    raise ApiError(409, f"Transição de confirmação inválida: {old} → {status}.")
                self.db.execute("UPDATE commands SET status=?,detail=?,updated_at=? WHERE id=?", (status, detail, now, identifier))
                self.event("command_" + status, identifier + ":" + detail)
            for event in events:
                if not isinstance(event, dict):
                    raise ApiError(400, "Evento inválido.")
                kind = short_text(event.get("kind"), "kind", 64)
                detail = short_text(event.get("detail", ""), "detail", 1024)
                identifier = short_text(event.get("id", secrets.token_hex(16)), "id", 80)
                stamp = finite_number(event.get("timestamp", now), "timestamp", 0, now + 300)
                self.event("device:" + kind, detail, "device:" + identifier, stamp)
            if location is not None:
                self.event("location", json.dumps(location), "loc:" + digest(json.dumps(location, sort_keys=True)), location["timestamp"])
            self.db.execute("INSERT OR REPLACE INTO telemetry VALUES (1,?,?)", (json.dumps(telemetry), now))
            rows = self.db.execute("SELECT id,command,expires_at,owner_confirmed,status FROM commands WHERE status IN ('pending','received') ORDER BY created_at,id").fetchall()
            commands = [dict(row, owner_confirmed=bool(row["owner_confirmed"])) for row in rows]
            return {"commands": commands, "rejected_acks": rejected_acks, "server_time": now}

    def status(self):
        with self.lock, self.db:
            self.expire_commands()
            row = self.db.execute("SELECT * FROM telemetry WHERE id=1").fetchone()
            return {"telemetry": json.loads(row["payload"]) if row else None,
                    "last_seen": row["received_at"] if row else None,
                    "commands": [dict(r) for r in self.db.execute("SELECT * FROM commands ORDER BY created_at DESC,id LIMIT 100")],
                    "events": [dict(r) for r in self.db.execute("SELECT * FROM events ORDER BY timestamp DESC,id LIMIT 250")],
                    "contacts": [dict(r, permissions=json.loads(r["permissions"])) for r in self.db.execute("SELECT * FROM contacts ORDER BY name")],
                    "recovery_codes_remaining": self.db.execute("SELECT count(*) FROM recovery").fetchone()[0],
                    "server_time": self.clock()}

    def save_contact(self, data):
        name = short_text(data.get("name"), "name", 80).strip()
        phone = short_text(data.get("phone"), "phone", 20)
        permissions = data.get("permissions", [])
        if not name or not re.fullmatch(r"\+[1-9][0-9]{7,14}", phone) or not isinstance(permissions, list) or not permissions or any(p not in COMMANDS - {"VINGANCA", "PARAR"} for p in permissions):
            raise ApiError(400, "Contato inválido. Use telefone internacional e permissões válidas.")
        identifier = short_text(data.get("id", secrets.token_hex(16)), "id", 64)
        with self.lock, self.db:
            try:
                self.db.execute("INSERT INTO contacts VALUES (?,?,?,?) ON CONFLICT(id) DO UPDATE SET name=excluded.name,phone=excluded.phone,permissions=excluded.permissions", (identifier, name, phone, json.dumps(sorted(set(permissions)))))
            except sqlite3.IntegrityError:
                raise ApiError(409, "Telefone já cadastrado.")
            self.event("contact_saved", identifier)
        return {"id": identifier}

    def export(self):
        with self.lock:
            # No credentials, device tokens, hashes or recovery codes in reports.
            report = self.status()
            report["events"] = [dict(r) for r in self.db.execute("SELECT * FROM events ORDER BY timestamp,id")]
            report["commands"] = [dict(r) for r in self.db.execute("SELECT * FROM commands ORDER BY created_at,id")]
            report["format"] = "sentinela-report-v1"
            report["warning"] = "Registro do aplicativo; não constitui prova pericial nem garantia de integridade do aparelho."
            return report


class SentinelaServer(ThreadingHTTPServer):
    daemon_threads = True

    def __init__(self, address, store, web_root, public_origin=None):
        self.store, self.web_root = store, Path(web_root).resolve()
        self.public_origin = public_origin
        super().__init__(address, Handler)
        port = self.server_address[1]
        self.allowed_hosts = {f"localhost:{port}", f"127.0.0.1:{port}", f"[::1]:{port}"}
        if public_origin:
            self.allowed_hosts.add(urlsplit(public_origin).netloc)


class Handler(BaseHTTPRequestHandler):
    server_version = "Sentinela"
    sys_version = ""

    def log_message(self, *_):
        # HTTP paths and bodies can contain sensitive information; logging is audited in SQLite.
        pass

    def send(self, status, data, content_type="application/json; charset=utf-8", headers=None):
        content = json.dumps(data, ensure_ascii=False, allow_nan=False).encode() if content_type.startswith("application/json") else data
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(content)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Referrer-Policy", "no-referrer")
        self.send_header("X-Frame-Options", "DENY")
        self.send_header("Content-Security-Policy", "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self'; connect-src 'self'; frame-src https://www.openstreetmap.org; frame-ancestors 'none'; form-action 'self'; base-uri 'none'")
        if self.server.public_origin:
            self.send_header("Strict-Transport-Security", "max-age=31536000")
        for key, value in (headers or {}).items():
            self.send_header(key, value)
        self.end_headers()
        self.wfile.write(content)

    def cookie(self, token="", expired=False):
        secure = "; Secure" if self.server.public_origin else ""
        age = 0 if expired else SESSION_SECONDS
        return f"sentinela={token}; Path=/; HttpOnly; SameSite=Strict; Max-Age={age}{secure}"

    def token(self):
        cookie = http.cookies.SimpleCookie()
        try:
            cookie.load(self.headers.get("Cookie", ""))
            return cookie["sentinela"].value if "sentinela" in cookie else ""
        except http.cookies.CookieError:
            return ""

    def owner(self, mutate=False):
        csrf = self.headers.get("X-CSRF-Token", "") if mutate else None
        return self.server.store.session(self.token(), csrf)

    def read_json(self):
        if self.headers.get("Transfer-Encoding") or "application/json" not in self.headers.get("Content-Type", ""):
            raise ApiError(415, "Envie JSON com Content-Length.")
        try:
            size = int(self.headers.get("Content-Length", "0"))
        except ValueError:
            raise ApiError(400, "Tamanho inválido.")
        if size <= 0 or size > MAX_BODY:
            raise ApiError(413, "Corpo excede o limite ou está vazio.")
        try:
            value = json.loads(self.rfile.read(size), parse_constant=lambda _: (_ for _ in ()).throw(ValueError()))
        except (ValueError, UnicodeDecodeError):
            raise ApiError(400, "JSON inválido.")
        if not isinstance(value, dict):
            raise ApiError(400, "Envie um objeto JSON.")
        return value

    def validate_request(self):
        self.connection.settimeout(10)
        if self.headers.get("Host") not in self.server.allowed_hosts:
            raise ApiError(403, "Host não autorizado.")
        origin = self.headers.get("Origin")
        expected = self.server.public_origin or "http://" + self.headers.get("Host", "")
        if origin and origin != expected:
            raise ApiError(403, "Origem não autorizada.")

    def do_GET(self):
        try:
            self.validate_request()
            path = urlsplit(self.path).path
            if path == "/api/session":
                session = self.owner()
                return self.send(200, {"csrf": session["csrf"], "expires_at": session["expires"]})
            if path == "/api/status":
                self.owner()
                return self.send(200, self.server.store.status())
            if path == "/api/report":
                self.owner()
                return self.send(200, self.server.store.export(), headers={"Content-Disposition": 'attachment; filename="sentinela-report.json"'})
            files = {"/": ("index.html", "text/html; charset=utf-8"), "/app.js": ("app.js", "text/javascript; charset=utf-8"), "/style.css": ("style.css", "text/css; charset=utf-8")}
            if path not in files:
                raise ApiError(404, "Não encontrado.")
            name, content_type = files[path]
            return self.send(200, (self.server.web_root / name).read_bytes(), content_type)
        except ApiError as error:
            self.send(error.status, {"error": error.message})
        except (OSError, sqlite3.Error):
            self.send(500, {"error": "Falha interna. Nenhuma execução foi confirmada."})

    def do_POST(self):
        try:
            self.validate_request()
            data, store = self.read_json(), self.server.store
            path, ip = urlsplit(self.path).path, self.client_address[0]
            if path == "/api/login":
                user = short_text(data.get("username"), "username", 64)
                password = short_text(data.get("password"), "password", 256)
                token, csrf = store.login(user, password, ip)
                return self.send(200, {"csrf": csrf}, headers={"Set-Cookie": self.cookie(token)})
            if path == "/api/recover":
                store.recover(short_text(data.get("username"), "username", 64), data.get("code"), short_text(data.get("new_password"), "new_password", 256), ip)
                return self.send(200, {"ok": True}, headers={"Set-Cookie": self.cookie(expired=True)})
            if path == "/api/device/sync":
                auth = self.headers.get("Authorization", "")
                token = auth[7:] if auth.startswith("Bearer ") else ""
                return self.send(200, store.sync(token, data))
            self.owner(mutate=True)
            if path == "/api/logout":
                with store.lock, store.db:
                    store.db.execute("DELETE FROM sessions WHERE hash=?", (digest(self.token()),))
                    store.db.execute("DELETE FROM challenges WHERE session_hash=?", (digest(self.token()),))
                return self.send(200, {"ok": True}, headers={"Set-Cookie": self.cookie(expired=True)})
            if path == "/api/commands":
                return self.send(201, store.command(short_text(data.get("command"), "command", 32), data.get("ttl", 120)))
            if path == "/api/master/prepare":
                return self.send(200, store.prepare_master(self.token(), short_text(data.get("password"), "password", 256), ip))
            if path == "/api/master/confirm":
                return self.send(201, store.confirm_master(self.token(), data.get("challenge"), data.get("recovery_code"), data.get("confirmation"), ip))
            if path == "/api/contacts":
                return self.send(200, store.save_contact(data))
            if path == "/api/contacts/delete":
                identifier = short_text(data.get("id"), "id", 64)
                with store.lock, store.db:
                    store.db.execute("DELETE FROM contacts WHERE id=?", (identifier,))
                    store.event("contact_deleted", identifier)
                return self.send(200, {"ok": True})
            raise ApiError(404, "Não encontrado.")
        except ApiError as error:
            self.send(error.status, {"error": error.message})
        except (OSError, sqlite3.Error):
            self.send(500, {"error": "Falha interna. Nenhuma execução foi confirmada."})


def default_database():
    return Path(os.environ.get("LOCALAPPDATA", Path.home() / ".local" / "share")) / "Sentinela" / "server.sqlite3"


def main():
    parser = argparse.ArgumentParser(description="Backend pessoal SENTINELA")
    parser.add_argument("action", choices=["init", "serve", "rotate-device"])
    parser.add_argument("--db", type=Path, default=default_database())
    parser.add_argument("--username", default="proprietario")
    parser.add_argument("--password-env", default="SENTINELA_PASSWORD")
    parser.add_argument("--bind", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--public-origin", help="Origem HTTPS do proxy confiável, ex. https://sentinela.example.com")
    args = parser.parse_args()
    args.db.parent.mkdir(parents=True, exist_ok=True)
    store = Store(args.db)
    if args.action == "init":
        import getpass
        password = os.environ.get(args.password_env) or getpass.getpass("Senha do proprietário (mínimo 14 caracteres): ")
        result = store.initialize(args.username, password)
        print("Guarde estes segredos fora do repositório e fora do celular. Exibidos somente agora:")
        print(json.dumps(result, indent=2))
    elif args.action == "rotate-device":
        import getpass
        if not password_matches(getpass.getpass("Senha do proprietário: "), store.config("password") or ""):
            parser.error("Credencial inválida.")
        token = secrets.token_urlsafe(32)
        with store.lock, store.db:
            store.db.execute("UPDATE config SET value=? WHERE key='device_token'", (digest(token),))
            store.event("device_token_rotated")
        print("Token anterior revogado. Novo token, configure manualmente no Android:")
        print(token)
    else:
        if not store.initialized():
            parser.error("Execute init antes de serve.")
        try:
            if not ipaddress.ip_address(args.bind).is_loopback:
                parser.error("Servidor aceita apenas loopback. Publique usando proxy HTTPS confiável.")
        except ValueError:
            parser.error("Use endereço IP de loopback explícito.")
        if args.public_origin and (urlsplit(args.public_origin).scheme != "https" or urlsplit(args.public_origin).path or urlsplit(args.public_origin).query or urlsplit(args.public_origin).fragment or not urlsplit(args.public_origin).netloc):
            parser.error("public-origin deve ser uma origem HTTPS sem caminho, query ou fragmento.")
        server = SentinelaServer((args.bind, args.port), store, Path(__file__).parent.parent / "web", args.public_origin)
        print(f"SENTINELA em http://{args.bind}:{server.server_address[1]} (loopback). Ctrl+C para encerrar.")
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
        finally:
            server.server_close()
            store.db.close()


if __name__ == "__main__":
    main()
