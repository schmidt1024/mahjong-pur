#!/usr/bin/env bash
# Rebuilds docs/fdroid/repo from the three latest GitHub releases. Run it after publishing a release.
# Needs gh, a JDK, fdroidserver (FDROID points to it) and the repo key with its password file.
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
app=io.github.schmidt1024.mahjongpur
fdroid=${FDROID:-$HOME/.local/share/fdroidserver-venv/bin/fdroid}
export FDROID_REPO_KEYSTORE=${FDROID_REPO_KEYSTORE:-$HOME/keys/mahjongpur-fdroid-repo.jks}
export ANDROID_HOME=${ANDROID_HOME:-$HOME/Android/Sdk}
set -a
. "${FDROID_REPO_ENV:-$HOME/keys/mahjongpur-fdroid-repo.env}"
set +a

# Outside the project, so that nothing but the finished repo can end up on the website.
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/repo" "$work/metadata/$app"
install -m 600 "$root/tools/fdroid/config.yml" "$work/config.yml"
cp "$root/tools/fdroid/$app.yml" "$work/metadata/"
cp -r "$root/fastlane/metadata/android/." "$work/metadata/$app/"
cp "$root/fastlane/metadata/android/en-US/images/icon.png" "$work/icon.png"

# The previous index keeps the dates on which versions were added.
target="$root/docs/fdroid/repo"
if [ -d "$target" ]; then cp -a "$target/." "$work/repo/"; rm -f "$work"/repo/*.apk; fi

cd "$root"
tags=$(gh release list --exclude-drafts --exclude-pre-releases --limit 3 --json tagName --jq '.[].tagName')
for tag in $tags; do gh release download "$tag" --pattern '*.apk' --dir "$work/repo"; done
expected=$(wc -w <<< "$tags")

# F-Droid shows the changelog only for a version listed under Builds.
latest=$(head -n 1 <<< "$tags")
gradle=$(git show "$latest:app/build.gradle.kts")
name=$(sed -nE 's/^ *versionName = "(.+)"$/\1/p' <<< "$gradle")
code=$(sed -nE 's/^ *versionCode = ([0-9]+)$/\1/p' <<< "$gradle")
cat >> "$work/metadata/$app.yml" <<EOF

Builds:
  - versionName: '$name'
    versionCode: $code
    commit: $(git rev-parse "$latest^{commit}")

CurrentVersion: '$name'
CurrentVersionCode: $code
EOF

cd "$work"
"$fdroid" update --pretty
# fdroid only warns about an APK signed with another key and leaves it out of the index.
found=$(python3 -c '
import json, sys
packages = json.load(open("repo/index-v2.json"))["packages"]
print(len(packages.get(sys.argv[1], {}).get("versions", {})))' "$app")
if [ "$found" -ne "$expected" ]; then
  echo "Expected $expected versions in the index, but found $found. Was an APK signed with another key?" >&2
  exit 1
fi

rm -rf repo/status  # names local paths
mkdir -p "$target"
rsync -a --delete repo/ "$target/"
echo "Done: $target"
