import os
import pathlib
import subprocess
import sys
import tempfile
import time
import unittest

HELPER = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/assets/scripts/clydevibe-android-app-status.py"


class AndroidAppStatusTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.adb = pathlib.Path(self.temp.name) / "adb"
        self.adb.write_text("""#!/usr/bin/env python3
import os, sys
a = sys.argv[1:]
scenario = os.environ.get("SCENARIO", "present")
if a == ["devices"]:
    print("List of devices attached")
    print("serial1\\t" + ("unauthorized" if scenario == "unauthorized" else "device"))
    print("other\\tdevice")
elif a[:2] != ["-s", "serial1"]:
    sys.exit(9)
elif a[2:] == ["shell", "pm", "path", "--user", "0", "com.example.app"]:
    if scenario == "error":
        print("private diagnostic", file=sys.stderr)
        sys.exit(1)
    if scenario != "absent":
        print("package:/data/app/private/base.apk")
elif a[2:] == ["shell", "pidof", "com.example.app"]:
    if scenario == "absent":
        sys.exit(1)
    print("1234")
else:
    sys.exit(9)
""")
        self.adb.chmod(0o755)

    def query(self, scenario, serial="serial1", package="com.example.app"):
        return subprocess.run([sys.executable, "-I", str(HELPER), str(self.adb), serial, package],
                              capture_output=True, text=True, timeout=15,
                              env={**os.environ, "SCENARIO": scenario})

    def test_present_is_pinned_and_does_not_expose_paths_or_pids(self):
        result = self.query("present")
        self.assertEqual(0, result.returncode)
        self.assertIn("Installed (Android user 0): present", result.stdout)
        self.assertIn("Primary process: present", result.stdout)
        self.assertNotIn("/data/app", result.stdout)
        self.assertNotIn("1234", result.stdout)
        self.assertNotIn("other", result.stdout)

    def test_absent_is_distinct_from_error_and_unauthorized(self):
        absent = self.query("absent")
        self.assertEqual(0, absent.returncode)
        self.assertIn("Installed (Android user 0): absent", absent.stdout)
        self.assertIn("Primary process: absent", absent.stdout)
        error = self.query("error")
        self.assertNotEqual(0, error.returncode)
        self.assertIn("Installed (Android user 0): unknown", error.stdout)
        self.assertNotIn("private diagnostic", error.stdout + error.stderr)
        unauthorized = self.query("unauthorized")
        self.assertNotEqual(0, unauthorized.returncode)
        self.assertIn("Primary process: unknown", unauthorized.stdout)

    def test_rejects_shell_metacharacters_and_missing_serial(self):
        for serial, package in [("", "com.example.app"), ("serial1", "com.example;id"),
                                ("-s", "com.example.app")]:
            result = self.query("present", serial, package)
            self.assertNotEqual(0, result.returncode)
            self.assertIn("Evidence: query error", result.stdout)

    def test_timeout_kills_group_after_leader_exits(self):
        import importlib.util
        spec = importlib.util.spec_from_file_location("android_status", HELPER)
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        child_pid = pathlib.Path(self.temp.name) / "child.pid"
        helper = pathlib.Path(self.temp.name) / "leader.py"
        helper.write_text("#!/bin/sh\nsleep 30 &\necho $! > \"$1\"\nexit 0\n")
        start = time.monotonic()
        with self.assertRaisesRegex(ValueError, "timeout"):
            module.run(["/bin/sh", str(helper), str(child_pid)], timeout=0.2)
        self.assertLess(time.monotonic() - start, 3)
        pid = int(child_pid.read_text())
        for _ in range(30):
            try:
                state = pathlib.Path(f"/proc/{pid}/stat").read_text().split()[2]
            except FileNotFoundError:
                break
            if state == "Z":
                break
            time.sleep(0.02)
        else:
            self.fail("pipe-holding descendant survived cleanup")


if __name__ == "__main__":
    unittest.main()
