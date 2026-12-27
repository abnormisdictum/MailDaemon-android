#!/bin/bash
# The app may talk to the MailDaemon server only. Fails if the APK contains Google Play services, Firebase
# or other outside services, and lists the permissions it asks for.
# R8 renames classes, so their first names are read from its mapping file as well.
set -euo pipefail
apk=$1
mapping=$2
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -n 1)

"$tools/aapt2" dump permissions "$apk"
if "$tools/aapt2" dump xmltree --file AndroidManifest.xml "$apk" | grep -iE 'com\.google\.android\.gms|firebase|c2dm|com\.google\.android\.finsky'; then
  echo "::error::The manifest refers to Google services"
  exit 1
fi

folder=$(mktemp -d)
unzip -q "$apk" 'classes*.dex' -d "$folder"
classes() {
  for dex in "$folder"/classes*.dex; do "$tools/dexdump" "$dex" | sed -n "s/.*Class descriptor *: 'L\(.*\);'/\1/p"; done | tr / .
  sed -n 's/^\([^ #].*\) -> .*:$/\1/p' "$mapping"
}
classes | sort -u > "$folder/classes"
echo "Checked $(wc -l < "$folder/classes") class names."
if grep -E '^(com\.google\.(android\.gms|firebase|android\.play|android\.datatransport|api\.client|mlkit)|io\.sentry|com\.bugsnag)\.' "$folder/classes"; then
  echo "::error::The APK contains outside services"
  exit 1
fi
echo "No Google Play services, Firebase or other outside services in the APK."
