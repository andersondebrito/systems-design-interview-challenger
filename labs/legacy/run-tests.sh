#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
java -version 2>&1
java --add-modules jdk.httpserver Labs.java
python3 --version
python3 sql_labs.py
python3 ai_labs.py
