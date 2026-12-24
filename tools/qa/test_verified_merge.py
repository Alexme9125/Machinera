"""Exercise main's opt-in fast path without a token or network access."""

from contextlib import redirect_stdout
from io import StringIO
import os
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

import verified_merge as policy


class MergePolicyTest(unittest.TestCase):
    def setUp(self):
        self.repo = "owner/Machinera"
        self.base, self.head, self.merge, self.tested, self.tree = (s * 40 for s in "abcde")
        repo = {"full_name": self.repo}
        self.pr = {
            "number": 8,
            "merged_at": "2026-12-18T08:38:33Z",
            "merge_commit_sha": self.merge,
            "head": {"sha": self.head, "repo": repo},
            "base": {"ref": "main", "repo": repo},
        }
        self.run = {
            "id": 35,
            "event": "pull_request",
            "status": "completed",
            "conclusion": "success",
            "path": ".github/workflows/build.yml",
            "head_repository": repo,
            "head_sha": self.head,
            "updated_at": "2026-12-18T08:37:05Z",
        }
        self.job = {"name": f"Compare JARs for PR #8 at {self.tested}", "conclusion": "success"}
        self.commit = {"tree": {"sha": self.tree}, "parents": [{"sha": self.base}, {"sha": self.head}]}
        self.responses = {
            f"commits/{self.merge}/pulls": [self.pr],
            f"actions/workflows/build.yml/runs?event=pull_request&head_sha={self.head}&per_page=1": {
                "workflow_runs": [self.run]
            },
            "actions/runs/35/jobs?per_page=100": {"jobs": [self.job]},
            f"git/commits/{self.tested}": self.commit,
        }

    def evaluate(self, *, diff=0, parents=None):
        parents = parents or [self.base, self.head]
        with patch.object(
            subprocess, "check_output", return_value=" ".join([self.tree, *parents])
        ), patch.object(subprocess, "run", return_value=subprocess.CompletedProcess([], diff)):
            return policy.verified(self.merge, self.base, self.repo, self.responses.__getitem__)

    def test_successful_full_pr_on_identical_merge(self):
        self.assertTrue(self.evaluate())

    def test_direct_push_changed_base_changed_ci_or_git_error(self):
        self.assertFalse(self.evaluate(parents=[self.base]))
        self.assertFalse(self.evaluate(parents=[self.head, self.base]))
        self.assertFalse(self.evaluate(diff=1))
        self.assertFalse(self.evaluate(diff=128))

    def test_unverified_or_incomplete_pr(self):
        for record, field, value in (
            (self.pr, "merged_at", None),
            (self.pr, "merge_commit_sha", self.tested),
            (self.pr["head"], "repo", {"full_name": "fork/Machinera"}),
            (self.pr["base"], "ref", "Legacy"),
            (self.run, "head_sha", self.base),
            (self.run, "event", "push"),
            (self.run, "path", ".github/workflows/other.yml"),
            (self.run, "status", "in_progress"),
            (self.run, "conclusion", "failure"),
            (self.run, "updated_at", "2026-12-18T08:39:00Z"),
            (self.job, "name", "old build"),
            (self.job, "conclusion", "skipped"),
            (self.job, "name", f"Compare JARs for PR #9 at {self.tested}"),
            (self.commit["tree"], "sha", self.head),
            (self.commit["parents"][0], "sha", self.head),
        ):
            with self.subTest(field=field, value=value), patch.dict(record, {field: value}):
                self.assertFalse(self.evaluate())

    def test_unavailable_evidence_and_non_main_events_run_all_suites(self):
        with TemporaryDirectory() as path:
            for event, ref in (
                ("push", "refs/heads/main"),
                ("pull_request", "refs/pull/8/merge"),
                ("push", "refs/tags/v4.1.0"),
                ("workflow_dispatch", "refs/heads/main"),
            ):
                output = Path(path) / event
                output.write_text("")
                env = dict(
                    GITHUB_EVENT_NAME=event,
                    GITHUB_REF=ref,
                    GITHUB_OUTPUT=str(output),
                    GITHUB_SHA=self.merge,
                    BEFORE=self.base,
                    GITHUB_REPOSITORY=self.repo,
                )
                with patch.dict(os.environ, env), patch.object(
                    policy, "verified", side_effect=subprocess.TimeoutExpired("gh", 12)
                ) as check:
                    # Simulated timeouts must not emit a real Actions warning.
                    with redirect_stdout(StringIO()):
                        policy.main()
                    self.assertEqual(check.called, event == "push" and ref == "refs/heads/main")
                    self.assertEqual(output.read_text(), "verified=false\n")
