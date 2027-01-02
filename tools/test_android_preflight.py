import os
import pathlib
import platform
import subprocess
import tempfile
import unittest

SCRIPT = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/assets/scripts/clydevibe-android.sh"


class AndroidPreflightTest(unittest.TestCase):
    def test_project_and_sdk_presence_without_execution(self):
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            project = root / "project"
            sdk = root / "sdk"
            (project / "app").mkdir(parents=True)
            (project / "settings.gradle").touch()
            (project / "app/build.gradle").write_text(
                "android {\n    compileSdk = 34\n    buildToolsVersion = '34.0.0'\n}\n")
            wrapper = project / "gradlew"
            wrapper.write_text("#!/bin/sh\nexit 99\n")
            wrapper.chmod(0o755)
            jar = sdk / "platforms/android-34/android.jar"
            jar.parent.mkdir(parents=True)
            jar.touch()
            aapt = sdk / "build-tools/34.0.0/aapt2"
            aapt.parent.mkdir(parents=True)
            machine = {"aarch64": 183, "arm64": 183, "x86_64": 62, "amd64": 62}.get(platform.machine())
            if machine is None:
                self.skipTest("Unsupported host architecture")
            header = bytearray(20)
            header[:6] = b"\x7fELF\x02\x01"
            header[18] = machine
            aapt.write_bytes(header)
            aapt.chmod(0o755)
            java = root / "java"
            java.write_text("#!/bin/sh\nexit 99\n")
            java.chmod(0o755)
            env = {**os.environ, "ANDROID_HOME": str(sdk), "PATH": str(root) + os.pathsep + os.environ["PATH"]}
            result = subprocess.run(["/bin/sh", str(SCRIPT), "preflight", str(project)],
                                    env=env, capture_output=True, text=True)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            self.assertIn("Checking literal SDK declarations: compileSdk 34; build-tools 34.0.0", result.stdout)
            self.assertIn("Android 34 platform", result.stdout)
            self.assertIn("matching aapt2 ELF architecture", result.stdout)
            header[18] = 62 if machine == 183 else 183
            aapt.write_bytes(header)
            result = subprocess.run(["/bin/sh", str(SCRIPT), "preflight", str(project)],
                                    env=env, capture_output=True, text=True)
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("[blocked]", result.stdout)

    def test_dynamic_sdk_values_are_unknown_and_incomplete(self):
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            project = root / "project"
            (project / "app").mkdir(parents=True)
            (project / "settings.gradle").touch()
            build = project / "app/build.gradle.kts"
            build.write_text("android {\n    compileSdk = libs.versions.android.get().toInt()\n"
                             "    buildToolsVersion = providers.gradleProperty(\"bt\").get()\n}\n")
            env = {**os.environ, "ANDROID_HOME": str(root / "sdk")}
            result = subprocess.run(["/bin/sh", str(SCRIPT), "preflight", str(project)],
                                    env=env, capture_output=True, text=True)
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("[unknown] unsupported or dynamic compileSdk declaration", result.stdout)
            self.assertIn("[unknown] unsupported or dynamic buildToolsVersion declaration", result.stdout)
            self.assertNotIn("[present] matching aapt2 ELF architecture", result.stdout)

    def test_absent_declarations_label_baseline_and_remain_incomplete(self):
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            project = root / "project"
            (project / "app").mkdir(parents=True)
            (project / "settings.gradle").touch()
            (project / "app/build.gradle").write_text("plugins { id 'com.android.application' }\n")
            env = {**os.environ, "ANDROID_HOME": str(root / "sdk")}
            result = subprocess.run(["/bin/sh", str(SCRIPT), "preflight", str(project)],
                                    env=env, capture_output=True, text=True)
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("[unknown] compileSdk declaration absent; checking legacy baseline only", result.stdout)
            self.assertIn("[unknown] buildToolsVersion declaration absent; checking legacy baseline only", result.stdout)
            self.assertIn("Checking known SDK packages only (fallback is not the effective selection): compileSdk 35; build-tools 35.0.0", result.stdout)

    def test_local_properties_and_multiline_strings_are_not_effective_evidence(self):
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            project = root / "project"
            (project / "app").mkdir(parents=True)
            (project / "settings.gradle").touch()
            (project / "local.properties").write_text("sdk.dir=/private/alternate-sdk\n")
            (project / "app/build.gradle").write_text('def ignored = """\ncompileSdk = 34\nbuildToolsVersion = "34.0.0"\n"""\n')
            env = {**os.environ, "ANDROID_HOME": str(root / "sdk")}
            result = subprocess.run(["/bin/sh", str(SCRIPT), "preflight", str(project)],
                                    env=env, capture_output=True, text=True)
            self.assertNotEqual(result.returncode, 0)
            self.assertIn("local.properties may override", result.stdout)
            self.assertNotIn("/private/alternate-sdk", result.stdout)
            self.assertIn("unsupported or dynamic compileSdk", result.stdout)

    def test_missing_project_fails(self):
        with tempfile.TemporaryDirectory() as directory:
            result = subprocess.run(["/bin/sh", str(SCRIPT), "preflight", directory + "/missing"],
                                    capture_output=True, text=True)
            self.assertNotEqual(result.returncode, 0)


if __name__ == "__main__":
    unittest.main()
