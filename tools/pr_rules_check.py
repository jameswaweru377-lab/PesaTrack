#!/usr/bin/env python3
"""Enforce the [CI] rules of docs/ENGINEERING_RULES.md on a pull request.

Usage (CI):  python3 tools/pr_rules_check.py --base <sha> --head <sha> --body-file <file> [--author <login>]
Usage (local): python3 tools/pr_rules_check.py --base origin/main --head HEAD --body-file pr.md

Only lines a PR adds are checked, so existing code does not block new work.
A line may opt out of one rule with a same-line comment:  // rules-allow: <rule-id> <reason>
"""
import argparse
import re
import subprocess
import sys
from dataclasses import dataclass

REQUIRED_SECTIONS = (
    "Tracks #",
    "Chat owner:",
    "Money impact:",
    "Security impact:",
    "CI evidence:",
    "Device acceptance:",
)
BOT_AUTHORS = {"dependabot[bot]", "github-actions[bot]"}
MAIN = "app/src/main/"
KOTLIN_MAIN = re.compile(r"^app/src/main/.*\.(kt|java)$")
TESTS = re.compile(r"^(app/src/(test|androidTest)/|tools/test_)")

# (rule id, path prefix the rule applies to, pattern on an added line, message)
LINE_RULES = (
    ("money-floating-point", MAIN,
     re.compile(r"(?i)\b\w*(amount|balance|minor|money|fee|total|price|cost)\w*\s*:\s*(Double|Float)\b"),
     "Money is Long minor units with CheckedMoney (rule 2.1)."),
    ("money-divide-by-100", MAIN,
     re.compile(r"(?i)/\s*100(\.0|L)\b|(minor|amount|balance)\w*\)?\s*/\s*100\b"),
     "Do not convert minor units by dividing; use KesMoneyFormat (rules 2.1-2.2)."),
    ("money-raw-format", MAIN,
     re.compile(r'"-?KE?Sh?s?\.? "\s*\+|"KES\s*%|getCurrencyInstance\('),
     "Display money with KesMoneyFormat only (rule 2.2)."),
    ("money-raw-input", MAIN + "java/com/kedevjimmy/pesatrack/ui/",
     re.compile(r"\.toBigDecimal(OrNull)?\(\)"),
     "Read typed amounts with KesMoneyInput (rule 2.3)."),
    ("raw-error-message", MAIN + "java/com/kedevjimmy/pesatrack/ui/",
     re.compile(r"\b(e|it|ex|err|error|failure|throwable|exception|t)\.(message|localizedMessage)\b"),
     "Show errors through UserFacingError, never e.message (rule 4.1)."),
    ("device-time-zone", MAIN + "java/com/kedevjimmy/pesatrack/data/",
     re.compile(r"TimeZone\.getDefault\(\)|ZoneId\.systemDefault\(\)|Calendar\.getInstance\(\s*\)"),
     "Ledger dates use LedgerClock.zone (rule 3.1)."),
    ("device-time-zone", MAIN + "java/com/kedevjimmy/pesatrack/domain/",
     re.compile(r"TimeZone\.getDefault\(\)|ZoneId\.systemDefault\(\)|Calendar\.getInstance\(\s*\)"),
     "Ledger dates use LedgerClock.zone (rule 3.1)."),
    ("new-permission", "app/src/main/AndroidManifest.xml",
     re.compile(r"<uses-permission\b"),
     "New permissions need the owner's written approval (rule 4.2)."),
)
ALLOW = re.compile(r"rules-allow:\s*([a-z0-9-]+)")


@dataclass
class Violation:
    rule: str
    where: str
    message: str

    def __str__(self) -> str:
        return f"[{self.rule}] {self.where}: {self.message}"


def git(*args: str) -> str:
    return subprocess.run(["git", *args], check=True, capture_output=True, text=True).stdout


def changed_files(base: str, head: str) -> list:
    return [f for f in git("diff", "--name-only", f"{base}...{head}").splitlines() if f]


def added_lines(base: str, head: str) -> dict:
    """Map file -> list of (line number, text) for lines the PR adds."""
    out, current, line_no = {}, None, 0
    for raw in git("diff", "--unified=0", "--no-color", f"{base}...{head}").splitlines():
        if raw.startswith("+++ "):
            current = raw[6:] if raw.startswith("+++ b/") else None
            continue
        hunk = re.match(r"@@ -\d+(?:,\d+)? \+(\d+)", raw)
        if hunk:
            line_no = int(hunk.group(1))
            continue
        if current and raw.startswith("+") and not raw.startswith("+++"):
            out.setdefault(current, []).append((line_no, raw[1:]))
            line_no += 1
    return out


def is_comment(text: str) -> bool:
    stripped = text.strip()
    return stripped.startswith(("//", "*", "/*", "#", "<!--"))


def check_lines(added: dict) -> list:
    found = []
    for path, lines in added.items():
        for number, text in lines:
            if is_comment(text):
                continue
            allowed = set(ALLOW.findall(text))
            for rule, prefix, pattern, message in LINE_RULES:
                if not path.startswith(prefix) or rule in allowed:
                    continue
                if rule == "raw-error-message" and "UserFacingError" in text:
                    continue
                if pattern.search(text):
                    found.append(Violation(rule, f"{path}:{number}", message))
    return found


def check_body(body: str) -> list:
    found = []
    for section in REQUIRED_SECTIONS:
        match = re.search(re.escape(section) + r"[ \t]*([^\n]*)", body)
        if not match:
            found.append(Violation("pr-body", "PR description", f"Missing section '{section}' (rule 8.1)."))
        elif section != "Tracks #" and not re.sub(r"<!--.*?-->", "", match.group(1)).strip():
            found.append(Violation("pr-body", "PR description", f"Section '{section}' is empty; write 'None' if it does not apply (rule 8.1)."))
    if re.search(r"Tracks #\s*\d+", body) is None:
        found.append(Violation("pr-body", "PR description", "Link the tracking issue as 'Tracks #<number>' (rule 1.1)."))
    return found


def check_files(files: list, added: dict, body: str) -> list:
    found = []
    main_code = [f for f in files if KOTLIN_MAIN.match(f)]
    if main_code:
        if not any(TESTS.match(f) for f in files) and "No-test reason:" not in body:
            found.append(Violation("tests-required", "PR", "App code changed without a test change; add tests or a 'No-test reason:' (rule 7.1)."))
        if "CURRENT_STATE.md" not in files:
            found.append(Violation("current-state", "PR", "App code changed without a dated CURRENT_STATE.md entry (rule 8.2)."))
    db = "app/src/main/java/com/kedevjimmy/pesatrack/data/local/PesaTrackDatabase.kt"
    if any(re.search(r"DATABASE_VERSION\s*=\s*\d+", t) for _, t in added.get(db, [])):
        compat = "app/src/main/java/com/kedevjimmy/pesatrack/security/PayrollBackupValidation.kt"
        if compat not in files:
            found.append(Violation("schema-backup", db, "DATABASE_VERSION changed without a BackupSchemaCompatibility entry (rule 5.1)."))
    return found


def run(base: str, head: str, body: str, author: str = "") -> list:
    files = changed_files(base, head)
    added = added_lines(base, head)
    found = check_lines(added) + check_files(files, added, body)
    if author not in BOT_AUTHORS:
        found += check_body(body)
    return found


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--base", required=True)
    parser.add_argument("--head", required=True)
    parser.add_argument("--body-file", required=True)
    parser.add_argument("--author", default="")
    args = parser.parse_args()
    with open(args.body_file, encoding="utf-8") as handle:
        body = handle.read()
    found = run(args.base, args.head, body, args.author)
    if not found:
        print("PR rules: all automatic checks passed (docs/ENGINEERING_RULES.md).")
        return 0
    print(f"PR rules: {len(found)} problem(s). See docs/ENGINEERING_RULES.md.\n")
    for violation in found:
        print(f"  {violation}")
    return 1


if __name__ == "__main__":
    sys.exit(main())
