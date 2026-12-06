#!/usr/bin/env python3
"""A stand-in for Raindrop's REST API, for testing the release build on an emulator in CI.

Serves the real-shaped answers in app/src/test/resources/raindrop/ (the same files the unit
tests decode), so no Raindrop account or token is needed. Any bearer token works except
"bad-token", which gets a 401 like a revoked token would, and "empty-token", which is a new
account with no collections, bookmarks, tags or stats.

Usage: mock_raindrop.py <port> [request-log]
"""
import base64
import json
import os
import re
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORT = int(sys.argv[1])
LOG = open(sys.argv[2], "a") if len(sys.argv) > 2 else sys.stdout
HERE = os.path.dirname(os.path.abspath(__file__))
FIXTURES = os.path.join(HERE, "..", "app", "src", "test", "resources", "raindrop")

# A 1x1 PNG, for covers.
PNG = base64.b64decode(
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8DwHwAFBQIAX8jx0gAAAABJRU5ErkJggg=="
)

ROUTES = [
    (r"/rest/v1/user", "user"),
    (r"/rest/v1/user/stats", "user_stats"),
    (r"/rest/v1/collections", "collections"),
    (r"/rest/v1/collections/childrens", "collections_childrens"),
    (r"/rest/v1/raindrops/-?\d+", "raindrops"),
    (r"/rest/v1/raindrop/\d+", "raindrop"),
    (r"/rest/v1/raindrop", "raindrop"),
    (r"/rest/v1/tags(/-?\d+)?", "tags"),
]


def fixture(name):
    with open(os.path.join(FIXTURES, name + ".json")) as f:
        return json.load(f)


class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        LOG.write("%s %s\n" % (self.command, self.path))
        LOG.flush()

    def send(self, code, body, kind="application/json"):
        data = body if isinstance(body, bytes) else json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Type", kind)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("X-RateLimit-Remaining", "119")
        self.end_headers()
        self.wfile.write(data)

    def route(self):
        path = self.path.split("?")[0]
        if path == "/cover.png":
            return self.send(200, PNG, "image/png")
        if self.headers.get("Authorization", "") == "Bearer bad-token":
            return self.send(401, {"result": False, "error": "Unauthorized", "errorMessage": "Invalid token"})
        if not self.headers.get("Authorization", "").startswith("Bearer "):
            return self.send(401, {"result": False, "error": "Unauthorized"})
        empty = self.headers.get("Authorization", "") == "Bearer empty-token"
        for pattern, name in ROUTES:
            if re.fullmatch(pattern, path):
                if self.command == "DELETE":
                    return self.send(200, {"result": True})
                body = fixture(name)
                if empty and name != "user" and "items" in body:
                    body = {"result": True, "items": [], "count": 0}
                # The second page and later of a list are short, like the real API's last page.
                if name == "raindrops" and not re.search(r"[?&]page=0(&|$)", self.path):
                    body = dict(body, items=body["items"][:5])
                return self.send(200, body)
        return self.send(404, {"result": False, "error": "not found"})

    do_GET = do_POST = do_PUT = do_DELETE = route


ThreadingHTTPServer(("0.0.0.0", PORT), Handler).serve_forever()
