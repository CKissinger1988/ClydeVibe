import hashlib
import os
import pathlib
import shutil
import subprocess
import tempfile
import time
import unittest

SCRIPT = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/assets/scripts/clydevibe-android.sh"


class InstrumentationTest(unittest.TestCase):
    def test_pinned_device_and_bounded_report_history(self):
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            adb = root / "adb"
            adb.write_text("""#!/bin/sh
if [ "$1" = devices ]; then
  status=device
  [ ! -f "$DEVICE_DOWN_FILE" ] || status=offline
  printf 'List of devices attached\\nserial123\\t%s\\n' "$status"
elif [ "$1" = -s ] && [ "$2" = serial123 ] && [ "$3" = shell ] &&
     [ "$4" = am ] && [ "$5" = instrument ] && [ "$6" = -w ] && [ "$7" = -r ] &&
     [ "$8" = example.test/androidx.test.Runner ]; then
  case "${RESULT:-pass}" in
    pass) printf 'secret test output\\nOK (2 tests)\\nINSTRUMENTATION_CODE: -1\\n' ;;
    fail) printf 'secret test output\\nFAILURES!!!\\nINSTRUMENTATION_CODE: -1\\n' ;;
    unknown) printf 'secret test output\\nINSTRUMENTATION_CODE: -1\\n' ;;
    timeout) echo "$$" > "$ADB_PID_FILE"; sleep 30 & echo "$!" > "$ADB_CHILD_PID_FILE"; wait ;;
    disconnect) : > "$DEVICE_DOWN_FILE"; printf 'secret test output\\nOK (2 tests)\\nINSTRUMENTATION_CODE: -1\\n' ;;
    large) head -c 1100000 /dev/zero; printf '\\nOK (2 tests)\\nINSTRUMENTATION_CODE: -1\\n' ;;
  esac
else
  exit 3
fi
""")
            adb.chmod(0o755)
            timeout_bin = shutil.which("timeout")
            self.assertIsNotNone(timeout_bin)
            timeout_shim = root / "timeout"
            timeout_shim.write_text("#!/bin/sh\n[ \"$1\" = 300 ] || exit 125\nshift\n"
                                    f"exec {timeout_bin!r} -k 0.2 0.2 \"$@\"\n")
            timeout_shim.chmod(0o755)
            adb_pid_file = root / "adb.pid"
            adb_child_pid_file = root / "adb-child.pid"
            device_down_file = root / "device-down"
            env = dict(os.environ, HOME=directory, CLYDEVIBE_ADB=str(adb),
                       ADB_PID_FILE=str(adb_pid_file), ADB_CHILD_PID_FILE=str(adb_child_pid_file),
                       DEVICE_DOWN_FILE=str(device_down_file),
                       PATH=directory + os.pathsep + os.environ["PATH"])

            def run(*args, result="pass", extra_env=None):
                return subprocess.run(["sh", str(SCRIPT), "device", *args], cwd=root,
                                      env=dict(env, RESULT=result, **(extra_env or {})),
                                      capture_output=True, text=True, timeout=15)

            component = "example.test/androidx.test.Runner"
            for result, expected in (("pass", "PASSED"), ("fail", "FAILED"),
                                     ("unknown", "UNCONFIRMED"), ("large", "UNCONFIRMED"),
                                     ("disconnect", "UNCONFIRMED")):
                if result == "disconnect":
                    device_down_file.unlink(missing_ok=True)
                response = run("instrument", "serial123", component, result=result)
                self.assertEqual(response.returncode == 0, result == "pass", response.stderr)
                self.assertIn("Instrumentation outcome: " + expected, response.stdout)
                self.assertNotIn("secret test output", response.stdout + response.stderr)
                report_path = next(line.split(": ", 1)[1] for line in response.stdout.splitlines()
                                   if line.startswith("Instrumentation report: "))
                report = pathlib.Path(report_path).read_bytes()
                self.assertIn(("Outcome: " + expected).encode(), report)
                self.assertIn(("Component: " + component).encode(), report)
                expected_target = "UNAVAILABLE" if result == "disconnect" else "CONFIRMED"
                self.assertIn(("Target check: " + expected_target).encode(), report)
                self.assertIn("Instrumentation target check: " + expected_target, response.stdout)
                self.assertNotIn(b"secret test output", report)
                digest = hashlib.sha256(report).hexdigest()
                self.assertIn("Instrumentation report SHA-256: " + digest, response.stdout)

            device_down_file.unlink(missing_ok=True)
            response = run("instrument", "serial123", component, result="timeout")
            self.assertNotEqual(response.returncode, 0)
            self.assertIn("Instrumentation outcome: UNCONFIRMED", response.stdout)
            self.assertIn("Instrumentation target check: CONFIRMED", response.stdout)
            timeout_report = next(line.split(": ", 1)[1] for line in response.stdout.splitlines()
                                  if line.startswith("Instrumentation report: "))
            self.assertIn(b"Outcome: UNCONFIRMED", pathlib.Path(timeout_report).read_bytes())
            for pid_file in (adb_pid_file, adb_child_pid_file):
                self.assertTrue(pid_file.is_file(), f"timeout fixture did not start {pid_file.name}")
                pid = int(pid_file.read_text())
                for _ in range(50):
                    try:
                        state = pathlib.Path(f"/proc/{pid}/stat").read_text().split()[2]
                    except FileNotFoundError:
                        break
                    if state == "Z":
                        break
                    time.sleep(0.02)
                else:
                    self.fail(f"instrumentation timeout left process {pid} running")

            legacy_stamp = "20240101-010203-9"
            legacy_component = component
            legacy_report = root / ".clydevibe/device-tests" / (legacy_stamp + "_serial123_instrument.txt")
            legacy_bytes = ("Format: CV_INSTRUMENT_1\n"
                            f"Timestamp: {legacy_stamp}\nSerial: serial123\nComponent: {legacy_component}\n"
                            "Outcome: PASSED\nReported tests: 3\nADB exit: 0\n").encode()
            legacy_report.write_bytes(legacy_bytes)
            legacy_digest = hashlib.sha256(legacy_bytes).hexdigest()
            history_file = legacy_report.parent / "instrument-history.tsv"
            with history_file.open("a") as history_stream:
                history_stream.write("\t".join((legacy_stamp, "serial123", legacy_component, "PASSED", "3",
                                                 legacy_report.name, legacy_digest)) + "\n")

            history = run("instrument-history")
            self.assertEqual(history.returncode, 0)
            history_rows = history.stdout.splitlines()
            self.assertEqual(len(history_rows), 7)
            self.assertTrue(any(row.split("\t")[0] == legacy_stamp and row.split("\t")[7] == "UNKNOWN"
                                for row in history_rows), history.stdout)
            self.assertNotIn("secret test output", history.stdout)
            self.assertNotEqual(run("instrument", "other", component).returncode, 0)
            self.assertNotEqual(run("instrument", "serial123", "example.test/Runner;id").returncode, 0)
            self.assertEqual(len(run("instrument-history").stdout.splitlines()), 7)
            pathlib.Path(report_path).write_text("altered report")
            self.assertEqual(len(run("instrument-history").stdout.splitlines()), 6)


if __name__ == "__main__":
    unittest.main()
