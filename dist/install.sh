#!/bin/sh
# RBI Archive installer for macOS and Linux.
#   curl -fsSL https://edx-x11.github.io/Project-Files/install.sh | sh
# Installs the latest rbi.jar (checked against its SHA-256) and the rbi launcher into ~/.rbi/bin.
# Set RBI_INSTALL to use another folder. Re-run any time; `rbi update` does the same from inside rbi.
set -eu

REPO="Edx-X11/Project-Files"
DEST="${RBI_INSTALL:-$HOME/.rbi/bin}"
BASE="${RBI_DOWNLOAD_BASE:-https://github.com/$REPO/releases/latest/download}"

say() { printf '\033[38;2;224;164;88m%s\033[0m\n' "$*"; }
fail() { printf '\033[38;2;200;65;75m%s\033[0m\n' "$*" >&2; exit 1; }

command -v curl >/dev/null 2>&1 || fail "This installer needs curl."
if command -v sha256sum >/dev/null 2>&1; then SHA="sha256sum"
elif command -v shasum >/dev/null 2>&1; then SHA="shasum -a 256"
else fail "This installer needs sha256sum or shasum."; fi

say "RBINDUSTRIES  ·  installing RBI Archive into $DEST"
mkdir -p "$DEST"
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT INT TERM

curl -fsSL "$BASE/rbi.jar" -o "$TMP/rbi.jar"
curl -fsSL "$BASE/rbi.jar.sha256" -o "$TMP/rbi.jar.sha256"
curl -fsSL "$BASE/rbi" -o "$TMP/rbi"

EXPECTED=$(cut -d' ' -f1 < "$TMP/rbi.jar.sha256")
ACTUAL=$($SHA "$TMP/rbi.jar" | cut -d' ' -f1)
[ "$EXPECTED" = "$ACTUAL" ] || fail "Checksum mismatch: the download was damaged or changed. Nothing was installed."

mv -f "$TMP/rbi.jar" "$DEST/rbi.jar"
mv -f "$TMP/rbi" "$DEST/rbi"
chmod +x "$DEST/rbi"

say "Installed. Checksum OK."
if ! command -v java >/dev/null 2>&1; then
  echo "Next: install Java 21 or newer (https://adoptium.net/), then run: rbi help"
fi
case ":$PATH:" in
  *":$DEST:"*) echo "Run: rbi help" ;;
  *) echo "Add rbi to your PATH (then open a new terminal):"
     echo "  echo 'export PATH=\"$DEST:\$PATH\"' >> ~/.bashrc   # or ~/.zshrc"
     echo "Or run it directly: $DEST/rbi help" ;;
esac
