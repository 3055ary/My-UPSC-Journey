#!/usr/bin/env bash
set -u

# The emulator action keeps this script's device alive while the test and artifact copy run.
set +e
# Keep the debug app and its private report files on the emulator after the test task.
# AGP otherwise uninstalls both APKs when connectedDebugAndroidTest finishes.
./gradlew connectedDebugAndroidTest --no-daemon -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
TEST_STATUS=$?

# Check the known applicationId directly. Some emulator images truncate a long
# `pm list packages` response, and an arbitrary first package can be a system RRO.
APP_PACKAGE="com.aistudio.myupscjourney.vxqrmt"
PACKAGE_PATH=$(adb shell pm path "$APP_PACKAGE" 2>&1 | tr -d '\r')
ALL_PACKAGES=$(
  {
    adb shell pm list packages 2>&1
    adb shell cmd package list packages 2>&1
  } | tr -d '\r' | sort -u
)
PACKAGE=""
if printf '%s\n' "$PACKAGE_PATH" | grep -q '^package:'; then
  PACKAGE="$APP_PACKAGE"
fi
if [ -z "$PACKAGE" ]; then
  PACKAGE=$(printf '%s\n' "$ALL_PACKAGES" | sed -n 's/^package://p' | grep -E 'vxqrmt|myupsc|aistudio|com\.example' | grep -v '\.test$' | head -n 1)
fi
if [ -z "$PACKAGE" ]; then
  TEST_PACKAGE=$(printf '%s\n' "$ALL_PACKAGES" | sed -n 's/^package://p' | grep -E 'vxqrmt|myupsc|aistudio|com\.example' | grep '\.test$' | head -n 1)
  if [ -n "$TEST_PACKAGE" ]; then
    PACKAGE="${TEST_PACKAGE%.test}"
  fi
fi
if [ -z "$PACKAGE" ]; then
  PACKAGE="$APP_PACKAGE"
fi
echo "::warning::Known app package path: ${PACKAGE_PATH//$'\n'/; }"
echo "::warning::ADB package count: $(printf '%s\n' "$ALL_PACKAGES" | grep -c '^package:')"
printf '%s\n' "$ALL_PACKAGES" | grep -E 'vxqrmt|myupsc|aistudio|com\.example' | head -n 20 | sed 's/^/::warning::Relevant ADB package: /'
echo "::warning::Using Android package: $PACKAGE"
DEVICE_REPORT_ROOT="/data/user/0/$PACKAGE/files/pdf_device_validation"
rm -rf pdf_device_validation

# Android 10+ restricts run-as writes to the app directory, so copying to
# /data/local/tmp is not reliable. List the app-private files and stream each one
# directly to the runner with adb exec-out instead.
DEVICE_FILE_LIST=$(adb shell run-as "$PACKAGE" find "$DEVICE_REPORT_ROOT" -type f 2>&1)
DEVICE_FIND_STATUS=$?
DEVICE_FILE_LIST=$(printf '%s' "$DEVICE_FILE_LIST" | tr -d '\r')
echo "::warning::Device find status: $DEVICE_FIND_STATUS"
printf '%s\n' "$DEVICE_FILE_LIST" | sed 's/^/::warning::Device file: /'
if [ "$DEVICE_FIND_STATUS" -ne 0 ]; then
  adb shell pm list users 2>&1 | head -n 20 | sed 's/^/::warning::Android users: /'
  adb shell dumpsys package "$PACKAGE" 2>&1 | head -n 30 | sed 's/^/::warning::Package diagnostics: /'
fi
while IFS= read -r remote_report; do
  case "$remote_report" in
    "$DEVICE_REPORT_ROOT"/*)
      relative_path=${remote_report#"$DEVICE_REPORT_ROOT"/}
      destination="pdf_device_validation/$relative_path"
      mkdir -p "$(dirname "$destination")"
      if adb exec-out run-as "$PACKAGE" cat "$remote_report" > "$destination"; then
        echo "::warning::Streamed device file: $relative_path"
      else
        rm -f "$destination"
        echo "::warning::Could not stream device file: $remote_report"
      fi
      ;;
  esac
done <<< "$DEVICE_FILE_LIST"

if [ -d pdf_device_validation ]; then
  find pdf_device_validation -type f -print | sed 's/^/::warning::Pulled file: /'
else
  echo "::warning::No local pdf_device_validation directory was produced"
fi

# Keep the PYQ comparison visible even when the PDF tests pass; artifact downloads
# are not available in every CI environment. Keep the annotation bounded because
# an unbounded-read stack trace can otherwise be very large.
if [ -f pdf_device_validation/pyq/report.json ]; then
  python3 - <<'PY'
import json

path = "pdf_device_validation/pyq/report.json"
try:
    with open(path, encoding="utf-8") as source:
        report = json.load(source)
    error = report.pop("unboundedError", "")
    print("::warning::PYQ database comparison: " + json.dumps(report, separators=(",", ":")))
    if error:
        print("::warning::PYQ unbounded-read error: " + error[:900].replace("\n", " | "))
except Exception as error:
    print(f"::warning::Could not read PYQ report: {error}")
PY
fi

# Keep rendered-PDF evidence in CI annotations even when blob artifact downloads fail.
python3 - <<'PY'
import glob
import json
import os

report_paths = sorted(
    path for path in glob.glob("pdf_device_validation/**/*.json", recursive=True)
    if "/pyq/" not in path
)
keys = (
    "pageCount", "extractedCharacters", "isValid", "summary", "visualAssetCount",
    "blankPages", "sparsePages", "missingNumericMarkers", "errors", "warnings"
)
for path in report_paths:
    try:
        with open(path, encoding="utf-8") as source:
            data = json.load(source)
        summary = {key: data[key] for key in keys if key in data}
        encoded = json.dumps(summary, separators=(",", ":"))[:1800]
        print("::warning::PDF report " + path + " " + encoded)
    except Exception as error:
        print(f"::warning::Could not read PDF report {path}: {error}")

for path in sorted(glob.glob("pdf_device_validation/**/*.png", recursive=True)):
    try:
        with open(path, "rb") as source:
            header = source.read(24)
        if len(header) >= 24 and header[:8] == b"\x89PNG\r\n\x1a\n":
            width = int.from_bytes(header[16:20], "big")
            height = int.from_bytes(header[20:24], "big")
            size = os.path.getsize(path)
            print(f"::warning::Rendered PNG {path} {width}x{height} bytes={size}")
        else:
            print(f"::warning::Invalid PNG header in {path}")
    except Exception as error:
        print(f"::warning::Could not inspect rendered PNG {path}: {error}")
PY

# Report the actual Android suite/test inventory on both passing and failing runs.
python3 - <<'PY'
import glob
import xml.etree.ElementTree as ET

paths = glob.glob("app/build/outputs/androidTest-results/**/*.xml", recursive=True)
if not paths:
    print("::warning::No Android test result XML files were produced")
for path in paths[:20]:
    try:
        root = ET.parse(path).getroot()
    except Exception as error:
        print(f"::warning::Could not parse {path}: {error}")
        continue
    suites = [root] if root.tag == "testsuite" else list(root.iter("testsuite"))
    for suite in suites:
        print("::warning::Android suite " + " ".join(
            f"{key}={suite.attrib.get(key, '')}" for key in ("name", "tests", "failures", "errors", "skipped")
        ))
    for case in root.iter("testcase"):
        print("::warning::Android testcase " + " ".join(
            f"{key}={case.attrib.get(key, '')}" for key in ("classname", "name", "time")
        ))
PY

if [ "$TEST_STATUS" -ne 0 ]; then
  echo "Device tests failed with status $TEST_STATUS; collecting readable failure evidence"
  adb devices -l | sed 's/^/::error::Device: /'
  adb shell getprop ro.product.cpu.abi | sed 's/^/::error::Device ABI: /'
  adb shell getprop ro.product.cpu.abilist | sed 's/^/::error::Device ABI list: /'

  # Android test XML can contain the complete assertion and stack trace even when
  # the Gradle console output is unavailable through the CI log-download API.
  python3 - <<'PY'
import glob
import xml.etree.ElementTree as ET

paths = glob.glob("app/build/outputs/androidTest-results/**/*.xml", recursive=True)
found_failure = False
for path in paths[:10]:
    try:
        root = ET.parse(path).getroot()
    except Exception as error:
        print(f"::error::Could not parse {path}: {error}")
        continue
    for case in root.iter("testcase"):
        for kind in ("failure", "error"):
            for node in case.findall(kind):
                found_failure = True
                name = case.attrib.get("name", case.attrib.get("classname", "unknown"))
                message = node.attrib.get("message", "")
                print(f"::error::{name}: {message}")
                for line in (node.text or "").splitlines()[:35]:
                    print("::error::" + line[:500])
if not found_failure:
    for path in paths[:3]:
        print(f"::error::Android test result: {path}")
        try:
            with open(path, encoding="utf-8", errors="replace") as source:
                for line in source.readlines()[:80]:
                    print("::error::" + line.rstrip()[:500])
        except OSError as error:
            print(f"::error::Could not read {path}: {error}")
PY

  if [ -d pdf_device_validation ]; then
    while IFS= read -r report; do
      echo "::error::Device report: $report"
      sed 's/^/::error::/' "$report" | head -n 100
    done < <(find pdf_device_validation -type f ! -path '*/pyq/*' \( -name '*failure.txt' -o -name 'report.json' -o -name 'table_report.json' \) -print)
  fi
fi

exit "$TEST_STATUS"
