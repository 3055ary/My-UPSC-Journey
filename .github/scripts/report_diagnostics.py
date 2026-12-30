"""Turn a Gradle log (+ JUnit XML) into GitHub check annotations.

The main PR build only surfaces the first ten compile errors, so a long branch review
needs several CI round-trips before it compiles. This script reports every deduplicated
error instead. Used by the temporary branch-diagnostics workflow.
"""
import glob
import sys
import xml.etree.ElementTree as ET


def escape(text: str) -> str:
    return (
        text.replace("%", "%25")
        .replace("\r", "%0D")
        .replace("\n", "%0A")
        .replace(":", "%3A")
    )


def strip_prefix(line: str) -> str:
    marker = "file:///home/runner/work/"
    if marker not in line:
        return line
    tail = line.split(marker, 1)[1]
    parts = tail.split("/", 2)
    return ("e: " + parts[2]) if len(parts) > 2 else line


def main() -> int:
    log_path = sys.argv[1] if len(sys.argv) > 1 else "diag.log"
    try:
        with open(log_path, encoding="utf-8", errors="replace") as handle:
            log = handle.read()
    except OSError as error:
        print("::error::could not read %s: %s" % (log_path, error))
        return 0

    errors = sorted({strip_prefix(l) for l in log.splitlines() if l.startswith("e: ")})
    for line in errors[:80]:
        print("::error::" + escape(line))
    if len(errors) > 80:
        print("::error::...and %d more compile errors (deduped)" % (len(errors) - 80))
    if not errors:
        print("::notice::no compile errors in the gradle log")

    warnings = sorted({strip_prefix(l) for l in log.splitlines() if l.startswith("w: ")})
    for line in warnings[:20]:
        print("::warning::" + escape(line))

    junit = 0
    for path in sorted(glob.glob("app/build/test-results/testDebugUnitTest/TEST-*.xml")):
        try:
            root = ET.parse(path).getroot()
        except Exception:
            continue
        for case in root.findall("testcase"):
            for failure in list(case.findall("failure")) + list(case.findall("error")):
                message = (failure.attrib.get("message") or failure.attrib.get("type") or "").strip()
                message = " | ".join(message.split())[:500]
                print(
                    "::error::JUNIT %s.%s: %s"
                    % (case.attrib.get("classname", ""), case.attrib.get("name", ""), escape(message))
                )
                junit += 1
    if junit == 0:
        print("::notice::no failing junit cases parsed")

    for line in [l for l in log.splitlines() if l.startswith(("FAILURE:", "BUILD FAILED", "Execution failed", "What went wrong"))][:12]:
        print("::error::" + escape(line))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
