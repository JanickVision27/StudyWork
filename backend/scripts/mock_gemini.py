#!/usr/bin/env python3
"""Local mock of the Gemini generateContent endpoint (smoke testing only).

Serves POST /v1beta/models/<model>:generateContent and answers with a valid
Gemini envelope whose text payload matches the kind of prompt StudyWork sent
(explanation / breakdown / study plan). Used by the Step-24 workflow
verification when no real GEMINI_API_KEY or network is available.

Usage:  python3 scripts/mock_gemini.py [port]     (default 9099)
"""
import json
import re
import sys
from http.server import BaseHTTPRequestHandler, HTTPServer

EXPLANATION = {
    "simpleExplanation": "Write a short essay using at least three sources.",
    "mainObjective": "Practice building a supported argument.",
    "importantRequirements": ["At least 3 sources", "1000 words"],
    "expectedDeliverables": ["One essay document"],
    "importantConstraints": ["Chicago citation style"],
    "suggestedApproach": "Outline first (general suggestion).",
    "potentiallyConfusingParts": ["What counts as a source?"],
}

BREAKDOWN = {
    "suggestions": [
        {"title": "Read the provided sources", "description": "Skim key ideas",
         "suggestedPriority": "HIGH", "estimatedHours": 1.5, "suggestedOrder": 1},
        {"title": "Draft the outline", "description": "List arguments",
         "suggestedPriority": "MEDIUM", "estimatedHours": 2, "suggestedOrder": 2},
    ]
}


def plan_payload(prompt: str) -> dict:
    ids = re.findall(r"id=([0-9a-fA-F-]{36})", prompt)
    dates = re.findall(r"\d{4}-\d{2}-\d{2}", prompt)
    if not ids or not dates:
        return {"items": []}
    return {"items": [{
        "taskId": ids[0],
        "scheduledDate": dates[0],
        "allocatedHours": 1,
        "aiReason": "mock deep-work slot",
    }]}


class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        length = int(self.headers.get("Content-Length", 0))
        if not length and self.headers.get("Transfer-Encoding", "").lower() == "chunked":
            body = b""
            while True:
                line = self.rfile.readline().strip()
                size = int(line.split(b";")[0], 16)
                if size == 0:
                    self.rfile.readline()
                    break
                body += self.rfile.read(size)
                self.rfile.readline()
        else:
            body = self.rfile.read(length)
        try:
            data = json.loads(body)
            prompt = data.get("contents", [{}])[0].get("parts", [{}])[0].get("text", "")
        except Exception:
            prompt = ""

        if "Create a study plan" in prompt:
            payload = plan_payload(prompt)
        elif "Break the following assignment" in prompt:
            payload = BREAKDOWN
        else:
            payload = EXPLANATION

        envelope = {"candidates": [{
            "content": {"parts": [{"text": json.dumps(payload)}],
                        "role": "model"},
            "finishReason": "STOP",
        }]}
        raw = json.dumps(envelope).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)

    def log_message(self, fmt, *args):  # quiet
        pass


if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 9099
    print(f"mock gemini listening on :{port}", flush=True)
    HTTPServer(("0.0.0.0", port), Handler).serve_forever()
