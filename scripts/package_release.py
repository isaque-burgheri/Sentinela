"""Package tracked source + selected build outputs; never include local data/toolchains."""
from pathlib import Path
import hashlib
import json
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "releases"


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT).decode("utf-8")


def main():
    binaries = [OUT / "sentinela-0.1.0-debug.apk", OUT / "sentinela-0.1.0-personal.apk"]
    binaries += [ROOT / "firmware" / "dist" / name for name in ("firmware.bin", "bootloader.bin", "partitions.bin")]
    for path in binaries:
        if not path.is_file():
            raise SystemExit(f"Build output missing: {path}")
    suites = [ET.parse(p).getroot() for p in (ROOT / "android/app/build/test-results/testDebugUnitTest").glob("TEST-*.xml")]
    if not suites:
        raise SystemExit("Run Android tests before packaging.")
    android_tests = {k: sum(int(s.get(k, "0")) for s in suites) for k in ("tests", "failures", "errors", "skipped")}
    if android_tests["failures"] or android_tests["errors"]:
        raise SystemExit("Android tests failed; package refused.")
    backend = subprocess.run([sys.executable, "-m", "unittest", "discover", "-s", "tests", "-p", "backend_test.py"], cwd=ROOT, text=True, capture_output=True)
    result = re.search(r"Ran (\d+) tests?", backend.stdout+backend.stderr)
    if backend.returncode or not result:
        raise SystemExit("Backend verification failed; run tests/backend_test.py for details.")
    report = {
        "version": "0.1.0-experimental", "date": "2026-12-02",
        "source_reference": git("rev-parse", "HEAD").strip(),
        "android_tests": android_tests,
        "backend_tests": {"passed": int(result.group(1)), "command": "python -m unittest discover -s tests -p backend_test.py", "exit_code": backend.returncode},
        "physical_tests": "NOT_PERFORMED", "public_deployment": "NOT_CONFIGURED",
        "artifacts": [{"path": p.relative_to(ROOT).as_posix(), "bytes": p.stat().st_size, "sha256": hashlib.sha256(p.read_bytes()).hexdigest()} for p in binaries],
    }
    lint_file = ROOT / "android/app/build/reports/lint-results-debug.xml"
    if lint_file.exists():
        issues = ET.parse(lint_file).getroot().findall("issue")
        report["android_lint"] = {"errors": sum(i.get("severity") in ("Error", "Fatal") for i in issues), "warnings": sum(i.get("severity") == "Warning" for i in issues)}
        if report["android_lint"]["errors"]:
            raise SystemExit("Lint errors; package refused.")
    manifest = OUT / "validation.json"
    manifest.write_text(json.dumps(report, indent=2, ensure_ascii=False)+"\n", encoding="utf-8")
    files = {ROOT / name for name in git("ls-files", "-z").split("\0") if name and not name.endswith((".zip", "SHA256SUMS-package.txt"))}
    files.update(binaries)
    files.update((manifest, OUT / "README.md", OUT / "SHA256SUMS-android.txt"))
    for path in files:
        if path.suffix.lower() in {".jks", ".keystore", ".p12", ".pem", ".key", ".sqlite3", ".db"} or path.name in {".env", "credential.xml", "local.properties"}:
            raise SystemExit(f"Private/local file in package selection: {path.name}")
    target = OUT / "SENTINELA-0.1.0-experimental.zip"
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as archive:
        for path in sorted(files):
            archive.write(path, "SENTINELA/"+path.relative_to(ROOT).as_posix())
    with zipfile.ZipFile(target) as archive:
        if archive.testzip() is not None:
            raise SystemExit("Package verification failed.")
    checksum = hashlib.sha256(target.read_bytes()).hexdigest()
    (OUT / "SHA256SUMS-package.txt").write_text(f"{checksum}  {target.name}\n", encoding="ascii")
    print(f"Verified package: {target} ({target.stat().st_size} bytes)")


if __name__ == "__main__":
    main()
