# Running MergeGuard in GitHub Actions

English | [한국어](GITHUB-ACTION.md)

When a pull request is opened, this checks its branch against the branch it will merge into. If a rule breaks only in the merged result, the step fails and a summary comment is left on the PR.

## Files to keep in your repository

| File | Content |
|---|---|
| `mergeguard/adapter.json` | The connection file: the requests sent to the four versions and the addresses the result is read from. Format: [QUICKSTART.en.md](QUICKSTART.en.md), section 3 |
| `mergeguard/rules.json` | The rules that must hold. One `{"requirement": sentence, "rule": {...}}` or an array of them. Format: [QUICKSTART.en.md](QUICKSTART.en.md), section 4 |

On your own computer a person has to approve a rule, on the screen or in a terminal, before it is used for a verdict. CI has nobody to approve, so **a rule file that reached the repository through review counts as approved.** That is why a PR that changes `mergeguard/rules.json` must be read and merged by a person. The run record keeps which commit's rule file was used.

In a PR the check uses **the rule file on the branch being merged into**. If the PR loosens the rule file, that change is not used for the PR's own check, and the summary says "이 PR이 규칙 파일을 바꿨습니다" (this PR changed the rule file). If the target branch has no rule file yet (the PR that first adds rules), the PR's file is used and a warning is left. To use the checked-out file as is, set `rules-from: checkout`.

## Example workflow

```yaml
name: mergeguard
on:
  pull_request:

permissions:
  contents: read
  pull-requests: write      # leaves the result summary as a PR comment. Drop it and set comment: "false" if you do not want comments

jobs:
  check:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
        with:
          fetch-depth: 0          # the full history is needed to find the commit where the branches diverged
      - uses: mergeguard-dev/MergeGuard@main
        with:
          language: en            # English headings in the summary
```

In a PR you do not have to name the branches. The PR's branch and its target branch are checked. For a PR from a fork, `refs/pull/<number>/head` is fetched under the name `pr-<number>` and checked.

Outside a PR (manual runs, schedules), or to look at two other branches, name them yourself.

```yaml
      - uses: mergeguard-dev/MergeGuard@main
        with:
          branch-a: feature/coupon
          branch-b: feature/point
```

## The summary left on the PR

The same content is attached to the run's Summary. When the check runs again on the same PR, the earlier comment is edited instead of adding a new one.

- Title: one of passed, number of rule violations, Git conflict, or could not finish
- For the four versions (before diverging, A, B, merged): the commit, run status, and the project's own test result
- For each violated rule: the subject, the expected value, the actual value, and whether it appeared only in the merged result
- The check output, folded

GitHub gives no write permission to PRs from forks, so no comment is left there. Only a warning is left, and the check result itself is unaffected.

## Inputs

| Name | Default | Meaning |
|---|---|---|
| `branch-a`, `branch-b` | In a PR, the PR's branch and its target branch | The two branches to check. Required outside a PR |
| `project-dir` | `.` | Folder of the repository to check |
| `project-id` | `project` | Project ID |
| `adapter` | `mergeguard/adapter.json` in the repository | Path of the connection file |
| `rules` | `mergeguard/rules.json` in the repository | Path of the rule file |
| `rules-from` | `base` | `base` uses the target branch's rule file in a PR. `checkout` uses the checked-out file |
| `input` | `exampleInput` of the connection file | Path of the input file |
| `fixed` | none | A fixed branch. If given, also checks that the violations are gone |
| `fail-on-violation` | `true` | Fail the step on a violation or a Git conflict |
| `comment` | `true` | In a PR, leave the summary as a comment |
| `language` | `ko` | Language of the summary's title and table headings: `ko` or `en`. Rule names and the check output do not change |
| `label` | none | A name added to the summary title, to tell several checks on one PR apart (give each its own `project-id` too) |
| `version` | Same version as this Action | MergeGuard version to use (for example `0.10.0`). `source` builds from source |
| `token` | `github.token` | Token used to download the release bundle and to comment |
| `port` | `8080` | Port of the MergeGuard server |

## Outputs

| Name | Value |
|---|---|
| `verdict` | `PASS`, `VIOLATION`, `TEXT_CONFLICT`, `ERROR` |
| `exit-code` | Exit code of `mergeguard check`. 0 passed, 1 violation, 2 Git conflict, 3 could not start |
| `run-id` | Run ID of the check |
| `summary-file` | Path of the summary (Markdown) file |
| `installed-from` | `release` (release bundle) or `source` (built from source) |

## Where MergeGuard comes from

The Action downloads the release bundle for the version written in the `VERSION` file of its own repository from GitHub Releases, and compares the sha256.

- The same holds for `@main`. `VERSION` on main is currently 0.11.0 and that release exists, so **the v0.11.0 bundle** is downloaded. So even with `@main`, the MergeGuard that does the checking (server, runner, verdict) is the last release and does not include changes merged to main after it. Only the Action's own steps (`action.yml`, `packaging/action/`) come from main.
- To run the latest source on main, set `version: source`. The Action repository's source is built, which takes a few more minutes.
- With a version such as `version: 0.10.0`, only that version is used and the step fails if it cannot be downloaded.
- If you give no version and the bundle cannot be downloaded, it is built from source. That happens while `VERSION` has been raised but the release does not exist yet, or when another repository uses the Action while the MergeGuard repository is private (that repository's token cannot read the release).

The output `installed-from` tells you which way it was installed.

## A trigger you must not use

Do not use it with `pull_request_target`. The Action fails at once when it sees that trigger. This Action builds and runs the PR's code, and `pull_request_target` runs with a write token and secrets, so code from a fork could use those permissions. Run it with `on: pull_request`. A PR from a fork then gets read permission only: the check runs and just the comment is missing.

## What has been verified

This repository's self-test (`.github/workflows/action-selftest.yml`) runs the following on every PR with the example repository stockroom.

| Test | What it looks at |
|---|---|
| Building the summary | Whether stored run records give the right summary for a violation, a Git conflict, a pass and a missing record (`packaging/action/summary-test.sh`) |
| Checking the example repository (source) | Whether building and installing from the current source and checking two branches gives `VIOLATION` |
| Checking the example repository (release) | Whether installing the most recent release bundle gives the same result |
| The PR path | Whether the PR's branch and target branch are picked when no branches are named, whether the target branch's rules are used instead of rules the PR loosened, and whether exactly one summary comment is left |

"The PR path" runs against a branch created on the example repository's remote with the same name as the PR. So a PR that changes the Action gets one summary comment marked "Action 자체 시험" (Action self-test). That comment is the example repository's result, not a check of that PR.

Not yet verified: calling it from another repository with `uses: mergeguard-dev/MergeGuard@...`, and PRs from forks.

## Things to know

- Each of the four versions is built and run, so expect about four times the target repository's build time.
- The `actions/setup-java` and `actions/setup-node` that the Action uses are pinned by commit ID.
- The MergeGuard repository became public on 2026-12-22. Calling the Action from another repository with `uses:` has not actually been tried yet.
- One check uses one input. Passing with this input does not guarantee other inputs.
