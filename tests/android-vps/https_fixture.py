"""Loopback-only, throwaway HTTPS implementation of the paired VPS and WebDAV contracts."""
import argparse
import hashlib
import json
import sqlite3
import ssl
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit

PREFIX = "/home/moji/v1"
TOKEN = "fixture-device-token"
DAV_AUTH = "Basic Zml4dHVyZTpwYXNz"
sha = lambda data: hashlib.sha256(data).hexdigest()


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *_):
        pass

    def reply(self, status, body=b"", content_type="application/json", **headers):
        if not isinstance(body, bytes):
            body = json.dumps(body, separators=(",", ":")).encode()
        self.send_response(status)
        self.send_header("Connection", "close")
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        for k, v in headers.items():
            self.send_header(k, v)
        self.end_headers()
        self.wfile.write(body)

    def handle_request(self):
        state = self.server.state
        route = urlsplit(self.path).path
        fault = self.headers.get("X-Fixture-Fault")
        length = int(self.headers.get("Content-Length", 0))
        if length < 0 or length > 129 * 1024 * 1024:
            return self.reply(413)
        payload = self.rfile.read(length)
        if fault == "unavailable":
            return self.reply(503)
        if route.startswith("/dav/"):
            if self.headers.get("Authorization") != DAV_AUTH:
                return self.reply(401)
            name = route.removeprefix("/dav/")
            if not name and self.command == "PROPFIND" and self.headers.get("Depth") == "1":
                items = "".join("<d:response><d:href>/dav/" + n + "</d:href></d:response>" for n in state["dav"])
                xml = ('<d:multistatus xmlns:d="DAV:">' + items + '</d:multistatus>').encode()
                return self.reply(207, xml, "application/xml")
            if not name or "/" in name:
                return self.reply(400)
            if self.command == "PUT":
                if self.headers.get("If-None-Match") != "*" or name in state["dav"]:
                    return self.reply(412)
                state["dav"][name] = payload
                return self.reply(201)
            if self.command == "GET" and name in state["dav"]:
                return self.reply(200, state["dav"][name], "application/octet-stream")
            return self.reply(404)
        if route == PREFIX + "/pair":
            if self.command != "POST" or self.headers.get("Authorization") or json.loads(payload) != {"code": "fixture-code"} or state.get("paired"):
                return self.reply(401)
            state["paired"] = True
            return self.reply(200, {"token": TOKEN})
        if self.headers.get("Authorization") != "Bearer " + TOKEN or not route.startswith(PREFIX + "/"):
            return self.reply(401)
        path = route[len(PREFIX):]
        if path == "/snapshots":
            if self.command == "GET":
                return self.reply(200, {"snapshots": [
                    {"id": k, "size": len(v), "created_at": i + 1}
                    for i, (k, v) in reversed(list(enumerate(state["versions"].items()))) ]})
            if self.command == "POST":
                if self.headers.get("Content-Type") != "application/octet-stream" or len(payload) > 32 * 1024 * 1024:
                    return self.reply(413)
                key = sha(payload)
                if key == state["head"]:
                    return self.reply(200, {"id": key})
                if self.headers.get("X-Snapshot-Parent") != state["head"]:
                    return self.reply(409, {"error": "conflict"})
                state["versions"][key] = payload
                state["head"] = key
                return self.reply(201, {"id": key})
        if path.startswith("/snapshots/") and self.command == "GET":
            value = state["versions"].get(path.removeprefix("/snapshots/"))
            if value is None:
                return self.reply(404)
            if fault == "hash":
                value = bytes([value[0] ^ 1]) + value[1:]
            return self.reply(200, value, "application/octet-stream")
        if path == "/push" and self.command == "PUT":
            obj = json.loads(payload)
            if set(obj) != {"token"} or (obj["token"] is not None and not isinstance(obj["token"], str)):
                return self.reply(400)
            state["push"] = obj["token"]
            return self.reply(204)
        if path == "/reminders" and self.command == "PUT":
            obj = json.loads(payload)
            rev, events = obj["revision"], obj["events"]
            if set(obj) != {"revision", "events"} or len(events) > 256 or any(set(e) != {"id","due_at"} for e in events):
                return self.reply(400)
            if rev < state["rev"] or (rev == state["rev"] and events != state["events"]):
                return self.reply(409, {"revision": state["rev"]})
            state["rev"], state["events"] = rev, events
            return self.reply(200, {"revision": rev})
        if path == "/rss/backup" and self.command == "GET":
            raw = state["rss"]
            return self.reply(200, raw, "application/vnd.sqlite3", **{"X-Content-SHA256": "0"*64 if fault == "hash" else sha(raw)})
        if path == "/rss/restore" and self.command == "POST":
            if self.headers.get("X-Content-SHA256") != sha(payload) or payload != state["rss"]:
                return self.reply(400)
            return self.reply(201, {"staged": True})
        return self.reply(404)

    do_GET = do_POST = do_PUT = do_PROPFIND = handle_request


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("directory", type=Path)
    args = p.parse_args()
    folder = args.directory
    with sqlite3.connect(folder / "feeds.db") as live, sqlite3.connect(folder / "rss.db") as snapshot:
        live.execute("pragma journal_mode=WAL")
        live.execute("create table feeds(title text)")
        live.execute("insert into feeds values ('fixture-only-feed')")
        live.execute("create table content_cache(body blob)")
        live.execute("insert into content_cache values (zeroblob(196608))")
        live.commit()
        live.backup(snapshot)
    server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.load_cert_chain(folder / "cert.pem", folder / "key.pem")
    server.socket = context.wrap_socket(server.socket, server_side=True)
    server.state = {"head": "none", "versions": {}, "dav": {}, "rev": -1, "events": [], "rss": (folder / "rss.db").read_bytes()}
    (folder / "port").write_text(str(server.server_port))
    server.serve_forever()
