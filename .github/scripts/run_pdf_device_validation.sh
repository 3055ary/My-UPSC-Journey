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
if adb shell test -d "$REMOTE_DIR"; then
  adb pull "$REMOTE_DIR" pdf_device_validation >/dev/null 2>&1
fi

# Keep the PYQ comparison visible even when the PDF tests pass; artifact downloads
# are not available in every CI environment.
if [ -f pdf_device_validation/pyq/report.json ]; then
  echo "::notice::PYQ database comparison: pdf_device_validation/pyq/report.json"
  sed 's/^/::notice::/' pdf_device_validation/pyq/report.json | head -n 100
fi

if [ "$TEST_STATUS" -ne 0 ]; then
  echo "Device tests failed with status $TEST_STATUS; collecting readable failure evidence"
  adb devices -l | sed 's/^/::error::Device: /'
  adb shell getprop ro.product.cpu.abi | sed 's/^/::error::Device ABI: /'
  adb shell getprop ro.product.cpu.abilist | sed 's/^/::error::Device ABI list: /'
  if [ -d pdf_device_validation ]; then
    while IFS= read -r report; do
      echo "::error::Device report: $report"
      sed 's/^/::error::/' "$report" | head -n 100
    done < <(find pdf_device_validation -type f \( -name '*failure.txt' -o -name 'report.json' -o -name 'table_report.json' \) -print)
  fi
  if [ -d app/build/outputs/androidTest-results ]; then
    while IFS= read -r result; do
      echo "::error::Android test result: $result"
      grep -E -m 30 'failure|error|Exception|Assertion|expected|but was' "$result" | sed 's/^/::error::/'
    done < <(find app/build/outputs/androidTest-results -type f -name '*.xml' -print | head -n 10)
  fi
fi

exit "$TEST_STATUS"
