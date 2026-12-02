#!/usr/bin/env python3
import subprocess
import sys
from pathlib import Path

root = Path(__file__).resolve().parent
if __name__ == "__main__":
    subprocess.run(["gradle", "--no-daemon", "assembleDebug"], cwd=root, check=True)
    print("APK: build/outputs/apk/debug/")
