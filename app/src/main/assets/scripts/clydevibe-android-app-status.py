#!/usr/bin/env python3
"""Bounded, read-only ADB package and primary-process observations. Never print raw ADB output."""
import os
import re
import selectors
import signal
import subprocess
import sys
import time

SERIAL = re.compile(r"[A-Za-z0-9._:-]{1,128}\Z")
PACKAGE = re.compile(r"[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+\Z")
LIMIT = 16384


def run(args, timeout=8):
    proc = subprocess.Popen(args, stdout=subprocess.PIPE, stderr=subprocess.PIPE, start_new_session=True)
    out, err = bytearray(), bytearray()
    deadline = time.monotonic() + timeout
    try:
        with selectors.DefaultSelector() as selector:
            selector.register(proc.stdout, selectors.EVENT_READ, out)
            selector.register(proc.stderr, selectors.EVENT_READ, err)
            while selector.get_map():
                remaining = deadline - time.monotonic()
                if remaining <= 0:
                    raise ValueError("timeout")
                ready = selector.select(remaining)
                if not ready:
                    raise ValueError("timeout")
                for key, _ in ready:
                    chunk = os.read(key.fileobj.fileno(), 4096)
                    if not chunk:
                        selector.unregister(key.fileobj)
                    else:
                        key.data.extend(chunk)
                        if len(out) + len(err) > LIMIT:
                            raise ValueError("output limit")
        return proc.wait(timeout=max(0.01, deadline - time.monotonic())), bytes(out), bytes(err)
    finally:
        # The leader may have exited while descendants still hold our pipes.
        try:
            os.killpg(proc.pid, signal.SIGKILL)
        except ProcessLookupError:
            pass
        if proc.poll() is None:
            proc.wait()
        proc.stdout.close()
        proc.stderr.close()


def authorized(adb, serial):
    code, out, err = run([adb, "devices"])
    if code or err:
        raise ValueError("device query")
    lines = out.decode("utf-8", "strict").splitlines()
    matches = [line.split() for line in lines if line.split() and line.split()[0] == serial]
    return len(matches) == 1 and len(matches[0]) == 2 and matches[0][1] == "device"


def observe(adb, serial, package):
    if not SERIAL.fullmatch(serial) or serial.startswith("-") or len(package) > 255 or not PACKAGE.fullmatch(package):
        raise ValueError("invalid target")
    if not authorized(adb, serial):
        return "unknown", "unknown", "device not authorized or online"
    installation = process = "unknown"
    issue = False
    try:
        code, out, err = run([adb, "-s", serial, "shell", "pm", "path", "--user", "0", package])
        lines = out.decode("utf-8", "strict").strip().splitlines()
        if code == 0 and not err and (not lines or all(line.startswith("package:/") for line in lines)):
            installation = "present" if lines else "absent"
        else:
            issue = True
    except (OSError, ValueError, subprocess.SubprocessError):
        issue = True
    try:
        code, out, err = run([adb, "-s", serial, "shell", "pidof", package])
        value = out.strip()
        if not err and code == 0 and value and all(part.isdigit() for part in value.split()):
            process = "present"
        elif not err and code == 1 and not value:
            process = "absent"
        else:
            issue = True
    except (OSError, ValueError, subprocess.SubprocessError):
        issue = True
    if not authorized(adb, serial):
        return "unknown", "unknown", "device changed or disconnected"
    return installation, process, "query error" if issue else "observed"


def main():
    if len(sys.argv) != 4:
        print("Usage: android-app-status ADB SERIAL PACKAGE", file=sys.stderr)
        return 2
    adb, serial, package = sys.argv[1:]
    try:
        install, process, outcome = observe(adb, serial, package)
    except (OSError, ValueError, subprocess.SubprocessError):
        install, process, outcome = "unknown", "unknown", "query error"
    print("Android app status · pinned serial: " + (serial if SERIAL.fullmatch(serial) and not serial.startswith("-") else "invalid"))
    print("Package: " + (package if len(package) <= 255 and PACKAGE.fullmatch(package) else "invalid"))
    print("Installed (Android user 0): " + install)
    print("Primary process: " + process)
    print("Evidence: " + outcome)
    print("Process presence does not establish foreground state, launch success or app health. No logcat collected.")
    return 0 if outcome == "observed" else 3


if __name__ == "__main__":
    sys.exit(main())
