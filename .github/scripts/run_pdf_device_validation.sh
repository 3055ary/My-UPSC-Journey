#!/usr/bin/env bash
set -u

# The emulator action keeps this script's device alive while the test and artifact copy run.
set +e
./gradlew connectedDebugAndroidTest --no-daemon
TEST_STATUS=$?

PACKAGE="com.aistudio.myupscjourney.vxqrmt"
REMOTE_DIR="/data/local/tmp/pdf_device_validation"
adb shell rm -rf "$REMOTE_DIR"
adb shell run-as "$PACKAGE" cp -r "/data/user/0/$PACKAGE/files/pdf_device_validation" "$REMOTE_DIR" >/dev/null 2>&1
DEVICE_REPORT_ROOT="/data/user/0/$PACKAGE/files/pdf_device_validation"
if adb shell test -d "$REMOTE_DIR"; then
  if ! adb pull "$REMOTE_DIR" pdf_device_validation; then
    echo "::warning::adb pull failed; reading device reports through run-as"
  fi
fi

# run-as can read the app-private reports even when adb pull cannot copy them.
# Print text evidence directly so CI annotations retain the complete failure details.
adb shell run-as "$PACKAGE" id 2>&1 | sed 's/^/::warning::Run-as identity: /'
adb shell run-as "$PACKAGE" ls -ld "$DEVICE_REPORT_ROOT" 2>&1 | sed 's/^/::warning::Device report directory: /'
DEVICE_FILE_LIST=$(adb shell run-as "$PACKAGE" find "$DEVICE_REPORT_ROOT" -type f 2>&1)
DEVICE_FIND_STATUS=$?
DEVICE_FILE_LIST=$(printf '%s' "$DEVICE_FILE_LIST" | tr -d '\r')
echo "::warning::Device find status: $DEVICE_FIND_STATUS"
printf '%s\n' "$DEVICE_FILE_LIST" | sed 's/^/::warning::Device file: /'
while IFS= read -r remote_report; do
  case "$remote_report" in
    *.json|*.txt|*.xml)
      echo "::warning::Device report: $remote_report"
      adb shell run-as "$PACKAGE" cat "$remote_report" 2>/dev/null | sed 's/^/::warning::/' | head -n 120
      ;;
  esac
done <<< "$DEVICE_FILE_LIST"

if [ -d pdf_device_validation ]; then
  find pdf_device_validation -type f -print | sed 's/^/::warning::Pulled file: /'
else
  echo "::warning::No local pdf_device_validation directory was produced"
fi

# Keep the PYQ comparison visible even when the PDF tests pass; artifact downloads
# are not available in every CI environment.
if [ -f pdf_device_validation/pyq/report.json ]; then
  PYQ_REPORT=$(python3 -c 'import json, sys; print(json.dumps(json.load(open(sys.argv[1])), separators=(",", ":")))' pdf_device_validation/pyq/report.json 2>/dev/null)
  if [ -n "$PYQ_REPORT" ]; then
    echo "::warning::PYQ database comparison: $PYQ_REPORT"
  else
    echo "::warning::PYQ database comparison: pdf_device_validation/pyq/report.json"
  fi
fi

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
