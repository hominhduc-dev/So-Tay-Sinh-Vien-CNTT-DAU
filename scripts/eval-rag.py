#!/usr/bin/env python3
"""Evaluate public RAG replies against the repository's synthetic PDF using TCP."""
import argparse
import getpass
import json
import os
from pathlib import Path
import socket
import struct
import time
import uuid


def request(sock, action, data, token=None):
    rid = str(uuid.uuid4())
    body = json.dumps(dict(id=rid, action=action, token=token, data=data),
                      ensure_ascii=False).encode("utf-8")
    sock.sendall(struct.pack(">I", len(body)) + body)

    def read(size):
        buf = bytearray()
        while len(buf) < size:
            part = sock.recv(size - len(buf))
            if not part:
                raise EOFError("Máy chủ đã ngắt kết nối")
            buf.extend(part)
        return buf

    size = struct.unpack(">I", read(4))[0]
    if not 0 < size <= 32 * 1024 * 1024:
        raise ValueError("Khung TCP trả về không hợp lệ")
    frame = json.loads(read(size))
    if frame.get("id") != rid:
        raise ValueError("Lệch ID của phản hồi")
    if not frame.get("ok"):
        raise RuntimeError(str(frame.get("error", {}).get("code", "REQUEST_FAILED")))
    return frame["data"]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=9090)
    parser.add_argument("--login", default="SV001")
    parser.add_argument("--cases", type=Path, default=Path(__file__).resolve().parents[1] / "docs/eval/rag-demo.json")
    parser.add_argument("--document-id", type=uuid.UUID, help="Yêu cầu trùng cả ID PDF, không chỉ số trang.")
    args = parser.parse_args()
    cases = json.loads(args.cases.read_text(encoding="utf-8"))
    password = os.environ.get("RAG_EVAL_PASSWORD") or getpass.getpass("Mật khẩu tài khoản demo: ")
    passed = answered = grounded = abstentions = 0
    samples = []
    with socket.create_connection((args.host, args.port), timeout=60) as sock:
        token = request(sock, "auth.login", {"login": args.login, "password": password})["token"]
        for case in cases:
            started = time.monotonic()
            try:
                out = request(sock, "rag.ask", {"question": case["question"]}, token)
            except RuntimeError as exc:
                print("LỖI", exc, case["question"])
                continue
            samples.append(round((time.monotonic() - started) * 1000))
            citations = out["citations"]
            page = case["page"]
            if page is None:
                ok = out["status"] == "NO_EVIDENCE" and not citations
                abstentions += ok
            else:
                answered += out["status"] == "ANSWERED"
                ok = out["status"] == "ANSWERED" and any(
                    c.get("page") == page and c.get("excerpt") and
                    (args.document_id is None or c.get("documentId") == str(args.document_id))
                    for c in citations)
                grounded += ok
            passed += ok
            print("PASS" if ok else "FAIL", out["status"], [c["page"] for c in citations], case["question"])
    print(json.dumps(dict(passed=passed, total=len(cases), answered=answered,
                          expected_page_hit=grounded, correct_abstentions=abstentions,
                          median_ms=__import__("statistics").median(samples) if samples else None),
                     ensure_ascii=False))
    return 0 if passed == len(cases) else 1


if __name__ == "__main__":
    raise SystemExit(main())
