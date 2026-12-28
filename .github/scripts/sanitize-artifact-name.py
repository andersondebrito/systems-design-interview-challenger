#!/usr/bin/env python3
"""Sanitize a GitHub Actions artifact name and write it to GITHUB_OUTPUT.

Artifact names cannot contain: " : < > | * ? \\ /
Carriage return and line feed are also rejected. Each invalid character is
replaced with a hyphen. The original module path is not modified.
"""

from __future__ import annotations

import os
import sys

INVALID_CHARS = frozenset('"\\:<>|*?/\r\n')


def sanitize_artifact_name(raw: str) -> str:
    cleaned = "".join("-" if char in INVALID_CHARS else char for char in raw.strip())
    if not cleaned or cleaned in {".", ".."}:
        raise ValueError(f"artifact name is empty or reserved after sanitization: {raw!r}")
    return cleaned


def write_output(name: str) -> None:
    output = os.environ.get("GITHUB_OUTPUT")
    if output:
        with open(output, "a", encoding="utf-8") as handle:
            handle.write(f"name={name}\n")


def main(argv: list[str]) -> int:
    if len(argv) != 2 or not argv[1].strip():
        sys.stderr.write("usage: sanitize-artifact-name.py <raw-artifact-name>\n")
        return 2
    try:
        name = sanitize_artifact_name(argv[1])
    except ValueError as error:
        sys.stderr.write(f"{error}\n")
        return 1
    write_output(name)
    sys.stdout.write(f"{name}\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
