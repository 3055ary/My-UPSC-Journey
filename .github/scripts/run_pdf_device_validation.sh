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

exit "$TEST_STATUS"
