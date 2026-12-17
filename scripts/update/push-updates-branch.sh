#!/usr/bin/env bash
# Install a generated update payload into the matching directory on the launcher branch.
set -euo pipefail
SRC="$(cd "${1:?usage: push-updates-branch.sh <dir made by publish-update.py> [updates|updates-test]}" && pwd)"
CHANNEL="${2:-updates}"
case "${CHANNEL}" in updates|updates-test) ;; *) echo "channel must be updates or updates-test"; exit 1 ;; esac
test -f "${SRC}/manifest.json" || { echo "no manifest in ${SRC}"; exit 1; }
test -f "${SRC}/manifest.json.sig" || echo "note: manifest is unsigned; run Actions -> Sign update after pushing"
REPO="$(git rev-parse --show-toplevel)"
BRANCH="$(git -C "${REPO}" branch --show-current)"
test "${BRANCH}" = "development/ongoing-improvements" || {
  echo "run this script from development/ongoing-improvements (current: ${BRANCH})"; exit 1;
}
DEST="${REPO}/${CHANNEL}"
mkdir -p "${DEST}"
find "${DEST}" -mindepth 1 -maxdepth 1 ! -name README.md -exec rm -rf -- {} +
cp -a "${SRC}/." "${DEST}/"
SERIAL="$(python3 -c "import json;print(json.load(open('${DEST}/manifest.json'))['serial'])")"
git -C "${REPO}" add -A -- "${CHANNEL}"
if git -C "${REPO}" diff --cached --quiet; then
  echo "no changes to publish"; exit 0
fi
git -C "${REPO}" commit -m "update: ${CHANNEL} manifest serial ${SERIAL}"
git -C "${REPO}" push origin "HEAD:refs/heads/development/ongoing-improvements"
echo "${CHANNEL}/ on development/ongoing-improvements now contains serial ${SERIAL}"
