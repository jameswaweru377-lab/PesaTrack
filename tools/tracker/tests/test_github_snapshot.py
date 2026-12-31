"""GitHub adapter contracts against invented REST responses, with no network."""

import json
from email.message import Message
from io import BytesIO
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from urllib.error import HTTPError
from urllib.parse import parse_qs, urlparse

from tools.tracker.github_snapshot import (_open_json, fetch_snapshot,
                                           load_snapshot, save_snapshot)
from tools.tracker.reconcile import reconcile


class FakeGitHub:
    def __init__(self):
        self.requested = []

    def __call__(self, url, headers, timeout):
        self.requested.append((url, headers.copy(), timeout))
        parsed = urlparse(url)
        path = parsed.path
        query = parse_qs(parsed.query)
        page = int(query.get("page", ["1"])[0])
        if path.endswith("/commits/main"):
            return {"sha": "b" * 40}
        if path.endswith("/issues"):
            return ([{"number": 123, "title": "Invented issue", "state": "open",
                      "body": "Chat owner: CHAT-STATEMENTS", "labels": []}]
                    if page == 1 else [])
        if path.endswith("/pulls"):
            return ([{"number": 201, "state": "open", "body": "Tracks #123\nChat owner: CHAT-STATEMENTS",
                      "head": {"sha": "a" * 40}, "base": {"sha": "b" * 40, "ref": "main"},
                      "merged_at": None, "merge_commit_sha": None}]
                    if page == 1 else [])
        if path.endswith("/pulls/201/files"):
            return [{"filename": "app/src/Invented.kt", "status": "modified"}]
        if path.endswith("/actions/runs"):
            self.assert_url_head_sha(query)
            return {"workflow_runs": [{"name": "Android CI", "head_sha": "a" * 40,
                                       "status": "completed", "conclusion": "success"}]}
        raise AssertionError(f"Unexpected REST path: {path}")

    @staticmethod
    def assert_url_head_sha(query):
        assert query.get("head_sha") == ["a" * 40]


class GitHubSnapshotTest(unittest.TestCase):
    def test_http_403_reports_safe_endpoint_and_rate_limit_headers(self):
        headers = Message()
        headers["X-GitHub-Request-Id"] = "REQ-123"
        headers["X-RateLimit-Remaining"] = "0"
        headers["X-RateLimit-Reset"] = "1793532841"
        headers["Retry-After"] = "60"
        headers["X-Accepted-GitHub-Permissions"] = "issues=read"
        url = "https://api.github.com/repos/test-org/test-repo/issues?token=private"
        failure = HTTPError(url, 403, "Forbidden", headers, BytesIO(b"private response"))

        with patch("tools.tracker.github_snapshot.request.urlopen", side_effect=failure):
            with self.assertRaisesRegex(RuntimeError, "HTTP 403") as caught:
                _open_json(url, {"Authorization": "Bearer private"}, 10)

        message = str(caught.exception)
        self.assertIn("/repos/test-org/test-repo/issues", message)
        self.assertIn("request_id=REQ-123", message)
        self.assertIn("remaining=0", message)
        self.assertIn("retry_after=60", message)
        self.assertIn("accepted_permissions=issues=read", message)
        self.assertNotIn("token=private", message)
        self.assertNotIn("Bearer private", message)
        self.assertNotIn("private response", message)

    def test_snapshot_cache_round_trips_and_is_bound_to_repository(self):
        snapshot = {"repository": "test-org/test-repo", "main_sha": "b" * 40,
                    "issues": [], "prs": [], "checks": [],
                    "historical_window_limited": False, "truncated": False,
                    "checked_at": "2026-11-01T12:00:00Z"}
        with TemporaryDirectory() as directory:
            path = Path(directory) / "snapshot.json"
            save_snapshot(path, snapshot)
            self.assertEqual(snapshot, load_snapshot(path, "test-org/test-repo"))
            with self.assertRaisesRegex(RuntimeError, "does not match"):
                load_snapshot(path, "another-org/another-repo")

    def test_snapshot_cache_refuses_incomplete_or_malformed_data(self):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "snapshot.json"
            path.write_text(json.dumps({"repository": "test-org/test-repo",
                                        "issues": []}), encoding="utf-8")
            with self.assertRaisesRegex(RuntimeError, "invalid"):
                load_snapshot(path, "test-org/test-repo")
            path.write_text("not json", encoding="utf-8")
            with self.assertRaisesRegex(RuntimeError, "unavailable or invalid"):
                load_snapshot(path, "test-org/test-repo")

    def test_fetches_current_main_issue_pr_paths_and_current_head_checks(self):
        fake = FakeGitHub()
        result = fetch_snapshot("invented-token", "test-org/test-repo", opener=fake)
        self.assertEqual("b" * 40, result["main_sha"])
        self.assertEqual([123], [i["number"] for i in result["issues"]])
        self.assertEqual(["app/src/Invented.kt"], result["prs"][0]["files"])
        self.assertEqual([{"filename": "app/src/Invented.kt", "status": "modified"}],
                         result["prs"][0]["file_changes"])
        self.assertEqual("main", result["prs"][0]["base_ref"])
        self.assertEqual("success", result["checks"][0]["conclusion"])
        self.assertTrue(all(url.startswith("https://api.github.com/repos/test-org/test-repo/")
                            for url, _, _ in fake.requested))
        self.assertTrue(all(h["Authorization"] == "Bearer invented-token" for _, h, _ in fake.requested))
        self.assertTrue(all(timeout <= 12 for _, _, timeout in fake.requested))

    def test_pr_opt_in_label_is_normalized_without_assuming_automerge_approval(self):
        class Labeled(FakeGitHub):
            def __call__(self, url, headers, timeout):
                result = super().__call__(url, headers, timeout)
                if urlparse(url).path.endswith("/pulls"):
                    result[0]["labels"] = [{"name": "pesatrack-safe-automerge"}]
                return result

        result = fetch_snapshot("", "test-org/test-repo", opener=Labeled())
        self.assertEqual(["pesatrack-safe-automerge"], result["prs"][0]["labels"])

    def test_open_prs_are_fetched_independently_of_large_closed_pr_history(self):
        class Historic(FakeGitHub):
            def __call__(self, url, headers, timeout):
                parsed = urlparse(url)
                if parsed.path.endswith("/pulls"):
                    state = parse_qs(parsed.query).get("state", ["all"])[0]
                    if state == "open":
                        return [{"number": 301, "state": "open", "body": "Unlinked change",
                                 "head": {"sha": "a" * 40}, "base": {"sha": "b" * 40}}]
                    if state == "closed":
                        return []
                    return [{"number": n, "state": "closed", "body": "Historical",
                             "head": {"sha": "a" * 40}, "base": {"sha": "b" * 40}}
                            for n in range(100)]
                if parsed.path.endswith("/pulls/301/files"):
                    return [{"filename": "app/src/Separate.kt"}]
                return super().__call__(url, headers, timeout)

        result = fetch_snapshot("", "test-org/test-repo", opener=Historic(), max_pages=2)
        self.assertIn(301, [pull["number"] for pull in result["prs"]])

    def test_http_pagination_is_bounded_and_does_not_fetch_every_old_pr_file(self):
        class ManyPages(FakeGitHub):
            def __call__(self, url, headers, timeout):
                parsed = urlparse(url)
                if parsed.path.endswith("/issues"):
                    self.requested.append((url, headers, timeout))
                    return [{"number": n + 1, "title": "Synthetic", "state": "open",
                             "body": "Chat owner: Unclaimed"} for n in range(100)]
                if parsed.path.endswith("/pulls"):
                    self.requested.append((url, headers, timeout))
                    return []
                return super().__call__(url, headers, timeout)

        fake = ManyPages()
        result = fetch_snapshot("", "test-org/test-repo", opener=fake, max_pages=2)
        self.assertEqual(200, len(result["issues"]))
        self.assertEqual(2, sum("/issues?" in url for url, _, _ in fake.requested))
        self.assertFalse(any("Authorization" in headers for _, headers, _ in fake.requested))

    def test_capped_closed_pr_history_is_flagged_for_guarded_project_updates(self):
        class ClosedHistory(FakeGitHub):
            def __call__(self, url, headers, timeout):
                parsed = urlparse(url)
                if parsed.path.endswith("/pulls"):
                    state = parse_qs(parsed.query).get("state", [""])[0]
                    if state == "open":
                        return []
                    if state == "closed":
                        # No reciprocal Issue PR line and no Tracks line in
                        # recent history: an older merged PR may be missing.
                        return [{"number": number, "state": "closed",
                                 "body": "Historical unlinked change"}
                                for number in range(100)]
                return super().__call__(url, headers, timeout)

        snapshot = fetch_snapshot("invented", "test-org/test-repo",
                                  opener=ClosedHistory(), max_pages=1)
        self.assertTrue(snapshot["historical_window_limited"])
        self.assertFalse(snapshot["truncated"])
        self.assertFalse(reconcile(snapshot)["incomplete"])
        self.assertEqual("Claimed", reconcile(snapshot)["tasks"][0]["status"])

    def test_uncapped_closed_pr_history_remains_complete(self):
        class ShortHistory(FakeGitHub):
            def __call__(self, url, headers, timeout):
                parsed = urlparse(url)
                if parsed.path.endswith("/pulls"):
                    state = parse_qs(parsed.query).get("state", [""])[0]
                    if state == "closed":
                        return [{"number": number, "state": "closed",
                                 "body": "Unlinked history"}
                                for number in range(99)]
                return super().__call__(url, headers, timeout)

        snapshot = fetch_snapshot("invented", "test-org/test-repo",
                                  opener=ShortHistory(), max_pages=1)
        self.assertFalse(snapshot["historical_window_limited"])
        self.assertFalse(snapshot["truncated"])
        self.assertFalse(reconcile(snapshot)["incomplete"])

    def test_long_closed_history_is_trimmed_without_blocking_or_dropping_open_prs(self):
        def pull(number, state, closed_at=None):
            return {"number": number, "state": state, "body": "Tracks #123",
                    "closed_at": closed_at, "head": {"sha": "a" * 40},
                    "base": {"sha": "b" * 40}}

        class Busy(FakeGitHub):
            def __call__(self, url, headers, timeout):
                parsed = urlparse(url)
                if parsed.path.endswith("/issues"):
                    return [{"number": 123, "title": "Invented", "state": "open",
                             "body": "PR: #1000"}]
                if parsed.path.endswith("/pulls"):
                    if parse_qs(parsed.query)["state"] == ["open"]:
                        return [pull(n, "open") for n in range(1, 71)]
                    # Oldest close first: trimming must go by close time, not API order.
                    return ([pull(1000, "closed", "2026-01-01T00:00:00Z")]
                            + [pull(n, "closed", f"2026-11-01T00:00:{n - 2000:02d}Z")
                               for n in range(2000, 2050)])
                if parsed.path.endswith("/files"):
                    return []
                return super().__call__(url, headers, timeout)

        snapshot = fetch_snapshot("invented", "test-org/test-repo", opener=Busy())
        numbers = {p["number"] for p in snapshot["prs"]}
        self.assertEqual(set(range(1, 71)) | {1000} | set(range(2010, 2050)), numbers)
        self.assertTrue(snapshot["historical_window_limited"])
        self.assertFalse(snapshot["truncated"])

    def test_open_pr_list_reaching_the_page_cap_still_fails_closed(self):
        class TooManyOpen(FakeGitHub):
            def __call__(self, url, headers, timeout):
                parsed = urlparse(url)
                if parsed.path.endswith("/pulls"):
                    if parse_qs(parsed.query)["state"] == ["closed"]:
                        return []
                    return [{"number": n, "state": "open", "body": ""} for n in range(100)]
                return super().__call__(url, headers, timeout)

        snapshot = fetch_snapshot("", "test-org/test-repo", opener=TooManyOpen(), max_pages=1)
        self.assertTrue(snapshot["truncated"])

    def test_invalid_repository_does_not_become_http_request(self):
        for repository in ("", "https://evil.com/org/repo", "../../etc/passwd", "one-name"):
            with self.subTest(repository=repository):
                with self.assertRaises(ValueError):
                    fetch_snapshot("secret", repository, opener=FakeGitHub())

    def test_workflow_run_from_different_sha_cannot_claim_ci_passed(self):
        class Stale(FakeGitHub):
            def __call__(self, url, headers, timeout):
                data = super().__call__(url, headers, timeout)
                if urlparse(url).path.endswith("/actions/runs"):
                    data["workflow_runs"][0]["head_sha"] = "z" * 40
                return data

        result = fetch_snapshot("invented", "test-org/test-repo", opener=Stale())
        self.assertEqual([], result["checks"])

    def test_existing_issue_pr_link_includes_historical_merged_pr_without_tracks_line(self):
        class Historical(FakeGitHub):
            def __call__(self, url, headers, timeout):
                path = urlparse(url).path
                if path.endswith("/issues"):
                    self.requested.append((url, headers.copy(), timeout))
                    return [{"number": 123, "title": "Historic", "state": "open",
                             "body": "Source: R4\nPR: #478", "labels": [{"name": "pesatrack-tracker"}]}]
                if path.endswith("/pulls"):
                    self.requested.append((url, headers.copy(), timeout))
                    return [{"number": 478, "state": "closed", "body": "Old proposal",
                             "head": {"sha": "a" * 40}, "base": {"sha": "b" * 40},
                             "merged_at": "2026-10-31T09:00:00Z", "merge_commit_sha": "c" * 40}]
                if path.endswith("/pulls/478/files"):
                    self.requested.append((url, headers.copy(), timeout))
                    return [{"filename": "app/src/Invented.kt"}]
                return super().__call__(url, headers, timeout)

        snapshot = fetch_snapshot("invented", "test-org/test-repo", opener=Historical())
        self.assertEqual([478], [p["number"] for p in snapshot["prs"]])

    def test_explicit_historical_pr_outside_recent_pages_is_fetched_by_number(self):
        class OldPull(FakeGitHub):
            def __call__(self, url, headers, timeout):
                path = urlparse(url).path
                if path.endswith("/issues"):
                    self.requested.append((url, headers.copy(), timeout))
                    return [{"number": 123, "title": "Historic", "state": "open",
                             "body": "PR: #478"}]
                if path.endswith("/pulls"):
                    self.requested.append((url, headers.copy(), timeout))
                    return []
                if path.endswith("/pulls/478"):
                    self.requested.append((url, headers.copy(), timeout))
                    return {"number": 478, "state": "closed", "body": "Old approved work",
                            "head": {"sha": "a" * 40}, "base": {"sha": "b" * 40},
                            "merged_at": "2026-10-30T09:00:00Z", "merge_commit_sha": "c" * 40}
                if path.endswith("/pulls/478/files"):
                    self.requested.append((url, headers.copy(), timeout))
                    return [{"filename": "app/src/Old.kt"}]
                return super().__call__(url, headers, timeout)

        snapshot = fetch_snapshot("invented", "test-org/test-repo", opener=OldPull())
        self.assertEqual([478], [p["number"] for p in snapshot["prs"]])
        self.assertEqual("2026-10-30T09:00:00Z", snapshot["prs"][0]["merged_at"])


if __name__ == "__main__":
    unittest.main()
