#!/usr/bin/env python3
"""Build this dependency-free Android 10 app with Google's SDK tools and ECJ.

Requires Python 3, Java 17 and keytool. No Gradle or Android Studio is required.
Use --fetch-tools on the first build. Signing material stays in .signing/.
"""
import argparse
import hashlib
import os
from pathlib import Path
import secrets
import shutil
import subprocess
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parent
DOWNLOADS = {
    "build-tools.zip": "https://dl.google.com/android/repository/build-tools_r34-linux.zip",
    "platform.zip": "https://dl.google.com/android/repository/platform-29_r05.zip",
    "ecj.jar": "https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.26.0/ecj-3.26.0.jar",
}

def run(args):
    subprocess.run([str(x) for x in args], check=True, cwd=ROOT)

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tools-dir", type=Path, default=ROOT / ".tools")
    ap.add_argument("--fetch-tools", action="store_true")
    ap.add_argument("--output", type=Path, default=ROOT / "out" / "CallGuard-A15-v1.0-test.apk")
    args = ap.parse_args()
    tools = args.tools_dir.resolve()
    if args.fetch_tools:
        tools.mkdir(parents=True, exist_ok=True)
        for name, url in DOWNLOADS.items():
            path = tools / name
            if not path.exists():
                print("Downloading", name, flush=True)
                with urllib.request.urlopen(url, timeout=120) as response, path.open("wb") as out:
                    shutil.copyfileobj(response, out)
            if name.endswith(".zip"):
                with zipfile.ZipFile(path) as archive:
                    archive.extractall(tools)
    sdk = tools / "android-14"
    android = tools / "android-10" / "android.jar"
    ecj = tools / "ecj.jar"
    for binary in ("aapt2", "zipalign", "dexdump"):
        (sdk / binary).chmod(0o755)
    for path in (android, ecj, sdk / "lib/d8.jar", sdk / "lib/apksigner.jar"):
        if not path.is_file():
            raise SystemExit(f"Missing tool {path}; use --fetch-tools.")
    build = ROOT / "build"
    if build.exists():
        shutil.rmtree(build)
    for part in ("generated", "classes", "dex", "tests"):
        (build / part).mkdir(parents=True, exist_ok=True)
    print("Compiling Android resources", flush=True)
    run([sdk / "aapt2", "compile", "--dir", ROOT / "res", "-o", build / "res.zip"])
    run([sdk / "aapt2", "link", "-o", build / "resources.apk", "-I", android,
         "--manifest", ROOT / "AndroidManifest.xml", "--java", build / "generated",
         "--min-sdk-version", "29", "--target-sdk-version", "29", build / "res.zip"])
    sources = sorted((ROOT / "src").rglob("*.java")) + sorted((build / "generated").rglob("*.java"))
    print("Compiling Java and DEX", flush=True)
    bootclasspath = str(android) + os.pathsep + str(sdk / "core-lambda-stubs.jar")
    compiler = ["java", "-jar", ecj, "-8", "-proc:none", "-bootclasspath", bootclasspath]
    run(compiler + ["-d", build / "classes"] + sources)
    with zipfile.ZipFile(build / "classes.jar", "w", zipfile.ZIP_DEFLATED) as archive:
        for path in sorted((build / "classes").rglob("*.class")):
            archive.write(path, path.relative_to(build / "classes"))
    run(["java", "-cp", sdk / "lib/d8.jar", "com.android.tools.r8.D8", "--release",
         "--min-api", "29", "--lib", android, "--output", build / "dex", build / "classes.jar"])
    print("Checking sensor state/ownership parser", flush=True)
    run(compiler + ["-d", build / "tests", ROOT / "src/com/ayaz/callguard/SensorState.java", ROOT / "tests/SensorStateTest.java"])
    run(["java", "-cp", build / "tests", "SensorStateTest"])
    shutil.copyfile(build / "resources.apk", build / "unsigned.apk")
    with zipfile.ZipFile(build / "unsigned.apk", "a", zipfile.ZIP_STORED) as archive:
        for dex in sorted((build / "dex").glob("*.dex")):
            archive.write(dex, dex.name)
    run([sdk / "zipalign", "-f", "4", build / "unsigned.apk", build / "aligned.apk"])
    signing = ROOT / ".signing"
    signing.mkdir(mode=0o700, exist_ok=True)
    keystore = signing / "callguard.jks"
    password = signing / "password.txt"
    if not keystore.exists():
        password.write_text(secrets.token_urlsafe(32), encoding="utf-8")
        password.chmod(0o600)
        run(["keytool", "-genkeypair", "-keystore", keystore, "-storetype", "PKCS12",
             "-storepass:file", password, "-keypass:file", password, "-alias", "callguard",
             "-keyalg", "RSA", "-keysize", "3072", "-validity", "3650",
             "-dname", "CN=Call Guard Personal Test Build", "-noprompt"])
        keystore.chmod(0o600)
    output = args.output.resolve()
    output.parent.mkdir(parents=True, exist_ok=True)
    signer = ["java", "-jar", sdk / "lib/apksigner.jar"]
    run(signer + ["sign", "--ks", keystore, "--ks-key-alias", "callguard",
                  "--ks-pass", "file:" + str(password), "--v1-signing-enabled", "true",
                  "--v2-signing-enabled", "true", "--v3-signing-enabled", "true",
                  "--out", output, build / "aligned.apk"])
    run(signer + ["verify", "--verbose", "--print-certs", "--min-sdk-version", "29", output])
    run([sdk / "zipalign", "-c", "4", output])
    digest = hashlib.sha256(output.read_bytes()).hexdigest()
    print(f"Built {output.name} ({output.stat().st_size} bytes)\nSHA256 {digest}", flush=True)

if __name__ == "__main__":
    main()
