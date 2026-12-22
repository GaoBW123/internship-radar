#!/usr/bin/env python3
"""Local webhook receiver for baseline/reliability tests."""

import argparse
import json
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


def create_handler(log_path, fail_prefixes):
    lock = threading.Lock()

    class Handler(BaseHTTPRequestHandler):
        def _handle(self):
            length = int(self.headers.get("Content-Length", "0"))
            body = self.rfile.read(length).decode("utf-8", errors="replace")
            record = {
                "time": time.strftime("%Y-%m-%dT%H:%M:%S"),
                "method": self.command,
                "path": self.path,
                "bodyLength": len(body),
                "bodyPrefix": body[:80],
            }
            with lock:
                with open(log_path, "a", encoding="utf-8") as handle:
                    handle.write(json.dumps(record, ensure_ascii=False) + "\n")
            failed = any(self.path.startswith(prefix) for prefix in fail_prefixes)
            payload = {"ok": not failed}
            data = json.dumps(payload).encode("utf-8")
            self.send_response(500 if failed else 200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        do_GET = _handle
        do_POST = _handle

        def log_message(self, fmt, *args):
            pass

    return Handler


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, default=19101)
    parser.add_argument("--log", default="mock-webhook.log")
    parser.add_argument("--fail-prefix", action="append", default=["/fail"])
    args = parser.parse_args()
    server = ThreadingHTTPServer(("127.0.0.1", args.port), create_handler(args.log, args.fail_prefix))
    server.serve_forever()


if __name__ == "__main__":
    main()
