"""Read branch evidence without treating commits as completed features."""
from __future__ import annotations
import argparse
import json
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[1]

def git(*args: str) -> str:
    result = subprocess.run(["git", *args], cwd=REPO_ROOT, capture_output=True, text=True, encoding="utf-8")
    if result.returncode:
        raise RuntimeError(result.stderr.strip() or "Git command failed")
    return result.stdout.strip()

def snapshot(branch: str, status_paths: list[str]) -> dict:
    try:
        head = git("log", "-1", "--format=%h%n%cI%n%s", branch).splitlines()
        result = {"branch": branch, "commit": head[0], "commit_time": head[1],
                  "commit_subject": head[2], "status_document": None,
                  "status_excerpt": None}
        for path in status_paths:
            try:
                text = git("show", f"{branch}:{path}")
            except RuntimeError:
                continue
            result["status_document"] = path
            result["status_excerpt"] = "\n".join(text.splitlines()[:40])
            break
        if result["status_document"] is None:
            result["status_excerpt"] = "No status document published at a recognized path. Work completion is unverified."
        return result
    except RuntimeError as exc:
        return {"branch": branch, "error": str(exc)}

def main() -> None:
    # Windows redirected consoles may default to cp1252 while status notes
    # contain Unicode. Emit UTF-8 rather than failing on a teammate's text.
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--refresh", action="store_true", help="Fetch origin using normal Git authentication.")
    parser.add_argument("--json", action="store_true", help="Print machine-readable snapshot.")
    args = parser.parse_args()
    refresh_error = None
    if args.refresh:
        try:
            git("fetch", "origin")
        except RuntimeError as exc:
            refresh_error = str(exc)
    result = {
        "observed_at_utc": datetime.now(timezone.utc).isoformat(),
        "remote_ref_refresh": ("failed" if refresh_error else "succeeded") if args.refresh else "not requested; refs may be stale",
        "refresh_error": refresh_error,
        "notice": "Commit time/count is not implementation, test or physical-device evidence.",
        "platform": snapshot("origin/team/platform", ["docs/platform/STATUS.md", "docs/build/STATUS.md"]),
        "domain": snapshot("origin/team/domain", ["docs/domain/STATUS.md", "docs/phase-1/STATUS.md"]),
    }
    if args.json:
        print(json.dumps(result, ensure_ascii=False, indent=2))
    else:
        print(result["notice"])
        print("Remote refs:", result["remote_ref_refresh"])
        if refresh_error:
            print("Refresh error:", refresh_error)
        for name in ["platform", "domain"]:
            entry = result[name]
            print(f"\n{name.upper()} — {entry['branch']}")
            if "error" in entry:
                print(entry["error"])
                continue
            print(f"{entry['commit']} | {entry['commit_time']} | {entry['commit_subject']}")
            print(entry["status_excerpt"])
        print("\nCI: https://github.com/parasmani-dev/Emergency-Network/actions")
        print("PRs: https://github.com/parasmani-dev/Emergency-Network/pulls")

if __name__ == "__main__":
    main()
