#!/usr/bin/env bash
set -euo pipefail
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
if command -v javac >/dev/null; then compiler=(javac); else compiler=(java -m jdk.compiler/com.sun.tools.javac.Main); fi
"${compiler[@]}" -d "$out" shared/src/main/java/com/vanlinux/katalog/{Csv,Isbn}.java tests/{CsvTest,IsbnTest}.java
java -cp "$out" CsvTest
java -cp "$out" IsbnTest
