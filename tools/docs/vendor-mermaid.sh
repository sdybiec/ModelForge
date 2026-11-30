#!/usr/bin/env bash
# Puts Mermaid into docs/assets/vendor/mermaid/, so the docs site serves it itself. Material for MkDocs loads
# Mermaid from unpkg.com only when the page has none: mkdocs.yml lists this copy in extra_javascript.
#
# To upgrade: set VERSION and INTEGRITY (from `npm view mermaid@<version> dist.integrity`), run this from the
# repository root, and commit what changed under docs/assets/vendor/mermaid/.
set -euo pipefail

VERSION=11.17.2
INTEGRITY=sha512-V6K3C8EBdEsPFZXSKMJe6ppQOENxuHARr9GvHX4hh47lAbhMRD9qf4oEK7LoaRQxULMa80/qt5gHO73aCleBBg==

dest=docs/assets/vendor/mermaid
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

curl -fsSL "https://registry.npmjs.org/mermaid/-/mermaid-$VERSION.tgz" -o "$work/mermaid.tgz"
actual="sha512-$(openssl dgst -sha512 -binary "$work/mermaid.tgz" | base64 -w0)"
if [ "$actual" != "$INTEGRITY" ]; then
  echo "mermaid-$VERSION.tgz does not match its pinned integrity:" >&2
  echo "  expected $INTEGRITY" >&2
  echo "  got      $actual" >&2
  exit 1
fi
tar -xzf "$work/mermaid.tgz" -C "$work" package/dist/mermaid.min.js package/LICENSE

rm -rf "$dest" && mkdir -p "$dest"
cp "$work/package/dist/mermaid.min.js" "$dest/mermaid.min.js"
cp "$work/package/LICENSE" "$dest/LICENSE"
echo "$VERSION" > "$dest/VERSION"
echo "Mermaid $VERSION in $dest ($(wc -c < "$dest/mermaid.min.js") bytes)"
