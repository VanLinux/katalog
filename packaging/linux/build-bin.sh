#!/usr/bin/env bash
set -euo pipefail
[[ $# == 3 ]] || { echo "Uso: $0 versión tar.gz salida.bin" >&2; exit 2; }
version=$1; archive=$2; output=$3
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ && -s "$archive" ]]
sha=$(sha256sum "$archive" | cut -d' ' -f1)
here=$(cd -- "$(dirname -- "$0")" && pwd)
tmp=$(mktemp "${output}.XXXXXX")
trap 'rm -f -- "$tmp"' EXIT
sed -e "s/@VERSION@/$version/g" -e "s/@SHA256@/$sha/g" "$here/installer.sh.in" > "$tmp"
cat "$archive" >> "$tmp"
chmod 755 "$tmp"
mv -T "$tmp" "$output"
bash "$output" --check
