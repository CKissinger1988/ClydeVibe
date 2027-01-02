#!/usr/bin/env python3
"""Local Git fixtures; no device, network, or external provider needed."""
import pathlib
import os
import subprocess
import sys
import tempfile
import unittest

HELPER = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/assets/scripts/clydevibe-handoff-snapshot.py"


class SnapshotTests(unittest.TestCase):
    def test_timeout_kills_group_after_leader_exits(self):
        import importlib.util
        import time
        spec = importlib.util.spec_from_file_location("handoff_snapshot", HELPER)
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        child_pid = self.repo / "child.pid"
        helper = self.repo / "leader.py"
        helper.write_text("#!/bin/sh\nsleep 30 &\necho $! > \"$1\"\nexit 0\n")
        start = time.monotonic()
        with self.assertRaisesRegex(ValueError, "snapshot timeout"):
            module.bounded_output(["/bin/sh", str(helper), str(child_pid)], timeout=0.2)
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

    def test_python_path_check_uses_python3(self):
        import json
        import os
        bin_dir = self.repo / "bin"
        bin_dir.mkdir()
        executable = bin_dir / "python3"
        executable.write_text("#!/bin/sh\nexit 0\n")
        executable.chmod(0o755)
        run = subprocess.run([sys.executable, "-I", str(HELPER), "--tool-versions"], cwd=self.repo,
                             env={**os.environ, "PATH": str(bin_dir)}, capture_output=True, check=True)
        self.assertTrue(json.loads(run.stdout.decode().split(" ", 1)[1])["path"]["python"])

    def test_tool_versions_are_bounded_and_do_not_include_paths(self):
        import json
        run = subprocess.run([sys.executable, "-I", str(HELPER), "--tool-versions"],
                             cwd=self.repo, capture_output=True, check=True)
        prefix, payload = run.stdout.decode().strip().split(" ", 1)
        self.assertEqual("CV_TOOL_VERSIONS_2", prefix)
        observation = json.loads(payload)
        versions = observation["versions"]
        self.assertEqual({"python", "git", "node", "go", "cargo", "rustc", "java"}, set(versions))
        self.assertEqual(set(versions), set(observation["path"]))
        self.assertTrue(all(value is None or isinstance(value, bool) for value in observation["path"].values()))
        import re
        self.assertTrue(all(value is None or re.fullmatch(r"[0-9]{1,5}[.][0-9]{1,5}(?:[.][0-9]{1,5})?", value)
                            for value in versions.values()))
        self.assertNotIn(str(self.repo), run.stdout.decode())

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.repo = pathlib.Path(self.temp.name)
        self.git("init", "-q")
        self.git("config", "user.name", "Test")
        self.git("config", "user.email", "test@example.invalid")
        self.git("config", "commit.gpgsign", "false")
        (self.repo / "tracked").write_text("original")
        self.git("add", ".")
        self.git("commit", "-qm", "initial")

    def git(self, *args):
        subprocess.run(["git", *args], cwd=self.repo, check=True, stdout=subprocess.DEVNULL)

    def capture(self):
        run = subprocess.run([sys.executable, "-I", str(HELPER)], cwd=self.repo, capture_output=True, check=True)
        return run.stdout.decode().split()

    def test_clean_and_changed_tracked_data(self):
        first = self.capture()
        self.assertEqual("0", first[3])
        (self.repo / "tracked").write_text("changed")
        second = self.capture()
        self.assertEqual(first[2], second[2])
        self.assertEqual("1", second[3])
        self.assertNotEqual(first[5], second[5])
        (self.repo / "tracked").write_text("another")
        third = self.capture()
        self.assertEqual(second[4], third[4])
        self.assertNotEqual(second[5], third[5])
        self.git("add", "tracked")
        fourth = self.capture()
        self.assertNotEqual(third[6], fourth[6])

    def test_untracked_names_are_hashed_not_disclosed(self):
        (self.repo / "private\nname").write_text("secret fixture")
        captured = self.capture()
        self.assertEqual("1", captured[3])
        self.assertNotIn("private", " ".join(captured))
        self.assertNotIn("secret", " ".join(captured))

    def test_non_repository_unavailable(self):
        with tempfile.TemporaryDirectory() as directory:
            run = subprocess.run([sys.executable, "-I", str(HELPER)], cwd=directory, capture_output=True)
        self.assertNotEqual(0, run.returncode)
        self.assertEqual(b"CV_GIT_SNAPSHOT_UNAVAILABLE\n", run.stdout)


if __name__ == "__main__":
    unittest.main()
