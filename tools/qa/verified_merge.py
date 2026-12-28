"""Allow a shorter main build only for the exact tree already tested by a PR."""

import json
import os
from pathlib import Path
import re
import subprocess


def api(path):
    return json.loads(
        subprocess.check_output(
            ["gh", "api", f"repos/{os.environ['GITHUB_REPOSITORY']}/{path}"],
            text=True,
            timeout=12,
        )
    )


def verified(sha, before, repository, request=api):
    # A single ordinary merge must advance main from the tested base.
    tree, *parents = subprocess.check_output(
        ["git", "show", "-s", "--format=%T %P", sha], text=True
    ).split()
    if len(parents) != 2 or parents[0] != before:
        return False
    if subprocess.run(
        [
            "git",
            "diff",
            "--quiet",
            "--no-renames",
            before,
            sha,
            "--",
            ".github/workflows",
            ".github/actions",
            "tools/qa/verified_merge.py",
            "gradle/wrapper",
            "gradle.properties",
            "gradle/modrinth.tsv",
            "gradle/verification-metadata.xml",
            ":(glob)**/*.lockfile",
        ]
    ).returncode:
        return False

    head = parents[1]
    prs = [
        pr
        for pr in request(f"commits/{sha}/pulls")
        if pr["merge_commit_sha"] == sha
        and pr["merged_at"]
        and pr["base"]["ref"] == "main"
        and pr["base"]["repo"]["full_name"] == repository
        and pr["head"]["sha"] == head
        and pr["head"]["repo"]["full_name"] == repository
    ]
    if len(prs) != 1:
        return False
    pr = prs[0]
    runs = request(f"actions/workflows/build.yml/runs?event=pull_request&head_sha={head}&per_page=1")
    if not runs["workflow_runs"]:
        return False
    run = runs["workflow_runs"][0]
    if (
        run["event"] != "pull_request"
        or run["status"] != "completed"
        or run["conclusion"] != "success"
        or run["updated_at"] > pr["merged_at"]
        or run["path"] != ".github/workflows/build.yml"
        or run["head_sha"] != head
        or run["head_repository"]["full_name"] != repository
    ):
        return False

    # Actions reports the head SHA, not the synthetic merge that checkout tested.
    # The full workflow records github.sha in the final package comparison job.
    jobs = request(f"actions/runs/{run['id']}/jobs?per_page=100")["jobs"]
    for job in jobs:
        match = re.fullmatch(rf"Compare JARs for PR #{pr['number']} at ([0-9a-f]{{40}})", job["name"])
        if match and job["conclusion"] == "success":
            tested = request(f"git/commits/{match[1]}")
            if tested["tree"]["sha"] == tree and [p["sha"] for p in tested["parents"]] == parents:
                print(f"PR #{pr['number']} passed run {run['id']} on tree {tree}")
                return True
    return False


def main():
    eligible = False
    if os.environ["GITHUB_EVENT_NAME"] == "push" and os.environ["GITHUB_REF"] == "refs/heads/main":
        try:
            eligible = verified(
                os.environ["GITHUB_SHA"], os.environ["BEFORE"], os.environ["GITHUB_REPOSITORY"]
            )
        except (KeyError, TypeError, ValueError, OSError, subprocess.SubprocessError) as error:
            print(f"::warning::Could not confirm prior checks ({type(error).__name__})")
    if not eligible:
        print("Running the full test matrix")
    with Path(os.environ["GITHUB_OUTPUT"]).open("a", encoding="utf-8") as out:
        print(f"verified={str(eligible).lower()}", file=out)


if __name__ == "__main__":
    main()
