#!/usr/bin/env python3
"""Read the curated CI allowlist and emit GitHub Actions outputs."""

from __future__ import annotations

import json
import os
import pathlib
import sys


def parse_allowlist(text: str) -> dict[str, list[str]]:
    result: dict[str, list[str]] = {
        "unit_modules": [],
        "java25_modules": [],
        "integration_modules": [],
    }
    current: str | None = None
    for raw in text.splitlines():
        line = raw.split("#", 1)[0].rstrip()
        if not line.strip():
            continue
        if line.endswith(":") and not line.startswith(" "):
            key = line[:-1].strip()
            current = key if key in result else None
            continue
        if current and line.strip() == "[]":
            result[current] = []
            current = None
            continue
        if current and line.lstrip().startswith("- "):
            value = line.lstrip()[2:].strip().strip("'\"")
            if value:
                result[current].append(value)
    return result


def main() -> int:
    path = pathlib.Path(".github/ci-modules.yml")
    data = parse_allowlist(path.read_text(encoding="utf-8"))
    key = sys.argv[1] if len(sys.argv) > 1 else "unit_modules"
    modules = data[key]
    output = os.environ.get("GITHUB_OUTPUT")
    payload = {
        "modules": json.dumps(modules),
        "has_modules": "true" if modules else "false",
        "count": str(len(modules)),
    }
    if output:
        with open(output, "a", encoding="utf-8") as handle:
            for name, value in payload.items():
                handle.write(f"{name}={value}\n")
    else:
        json.dump({"key": key, **payload, "parsed": data}, sys.stdout, indent=2)
        sys.stdout.write("\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
