# Running MergeGuard in GitHub Actions

English | [한국어](GITHUB-ACTION.md)

When a pull request is opened, this checks its branch against the branch it will merge into. If a rule breaks only in the merged result, the step fails and a summary comment is left on the PR.

## Files to keep in your repository

| File | Content |
|---|---|
| `mergeguard/adapter.json` | The connection file: the requests sent to the four versions and the addresses the result is read from. Format: [QUICKSTART.en.md](QUICKSTART.en.md), section 3 |
| `mergeguard/rules.json` | The rules that must hold. One `{"requirement": sentence, "rule": {...}}` or an array of them. Format: [QUICKSTART.en.md](QUICKSTART.en.md), section 4 |

### Export what you made on the screen

If you have already made and approved the connection file and rules on the MergeGuard screen or in a terminal, you do not have to copy them by hand.

```sh
mergeguard export my-shop --workflow      # writes into the registered repository folder
mergeguard export my-shop ~/work/my-shop  # writes into another folder (for a project imported on the screen by GitHub address, always name a folder you cloned yourself)
```

- It writes `mergeguard/adapter.json` and `mergeguard/rules.json`. **Only approved rules** go in; drafts waiting for approval are left out.
- Situations saved in the project (inputs to always run) are written as `mergeguard/inputs/<name>.json`. The Action runs every input in that folder.
- With `--workflow` it also creates an example `.github/workflows/mergeguard.yml`. If one already exists it is left alone.
- If the repository has a file of the same name with different content, nothing is written. Pass `--force` to overwrite.
- If the connection file is still a skeleton or an AI draft that has not been approved, or there is no approved rule, nothing is exported and the reason is given.
- On the screen, **CI용 파일 받기** (Get files for CI) under the rule list on the project page downloads or copies the same files.

Commit the written files and open a PR. The command only writes files; it does not commit or push.

### The rule file is the approval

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
      - uses: actions/checkout@v5
        with:
          fetch-depth: 0          # the full history is needed to find the commit where the branches diverged
      - uses: mergeguard-dev/MergeGuard@v0.15.0
        with:
          language: en            # language of the summary. English (en) is the default; use ko for Korean
```

In a PR you do not have to name the branches. The PR's branch and its target branch are checked. For a PR from a fork, `refs/pull/<number>/head` is fetched under the name `pr-<number>` and checked.

Outside a PR (manual runs, schedules), or to look at two other branches, name them yourself.

```yaml
      - uses: mergeguard-dev/MergeGuard@v0.15.0
        with:
          branch-a: feature/coupon
          branch-b: feature/point
```

## Merge queue and other open pull requests

Checking a PR only against its target branch misses the case where two PRs each pass on their own and break only when both are merged. A break caused by a PR merged first shows only when the other PR gets a new commit and the check runs again. Two things narrow that gap. Both work from the release after 0.15.0.

**Merge queue (`merge_group`).** If the repository uses a merge queue, add `merge_group` to the triggers. In the queue the action checks the PR's commit against "the target branch with the PRs ahead of it in the queue" (`pr-<number>` and `queue-ahead-<number>`). On a violation the PR leaves the queue and is not merged. The rules come from the target branch, and the result is only in the run's Summary (a queue has no PR to comment on). In a repository without a merge queue the trigger does nothing. The workflow written by `mergeguard export --workflow` has it. When the queue merges with a merge commit, its second parent is used as the PR's commit; with squash or rebase, `refs/pull/<number>/head` is used.

```yaml
on:
  pull_request:
  merge_group:
```

To make this check required with a merge queue, `merge_group` must be there. Without it the queue waits for the result and stalls.

**Also check against other open PRs (optional).** Each other open PR on the same target branch is merged with this PR and checked. It does not run by default; add the jobs below. The `open-prs` action makes the list (the `limit` most recently updated, 5 by default, at most 20), and a matrix checks this PR against each.

```yaml
jobs:
  open-prs:
    if: github.event_name == 'pull_request'
    runs-on: ubuntu-latest
    permissions:
      pull-requests: read     # reads the list of open PRs
    outputs:
      branches: ${{ steps.list.outputs.branches }}
    steps:
      - id: list
        uses: mergeguard-dev/MergeGuard/open-prs@v0
  with-open-prs:
    needs: open-prs
    if: needs.open-prs.outputs.branches != '[]'
    runs-on: ubuntu-latest
    permissions:
      contents: read
    strategy:
      fail-fast: false
      matrix:
        other: ${{ fromJSON(needs.open-prs.outputs.branches) }}
    steps:
      - uses: actions/checkout@v5
        with:
          fetch-depth: 0
      - uses: mergeguard-dev/MergeGuard@v0
        with:
          branch-b: ${{ matrix.other }}   # branch-a is this PR's branch
          label: "with ${{ matrix.other }}"
          comment: "false"                # no extra comment per PR; the result is in each job's Summary and check mark
```

- Only PRs from branches of the same repository are listed. PRs from forks are left out, with a note saying how many. A job on a same-repository PR can hold a write token and secrets, so fork code is not built or run there. When this PR itself comes from a fork, it runs with read permission only.
- Draft PRs are left out by default (`include-drafts: true` adds them).
- The rules come from this PR's target branch, not from `branch-b` (the other PR). Another PR loosening the rules does not affect this check.
- The check looks at the two PRs merged together, so a failure means: whichever of the two is merged second must be checked again after taking in the first.
- The permissions and behavior of the default check (the `check` job) do not change. The added jobs use only `pull-requests: read` and `contents: read`.

## Which version to call

What you write after `uses: mergeguard-dev/MergeGuard@` decides both the Action's steps and the MergeGuard version that is installed.

| What you write | Meaning | When to use it |
|---|---|---|
| `@v0.15.0` | Exactly that release. It does not change when the next release comes out | Recommended by default. To upgrade, change only the number |
| `@v0` | A tag that moves to the most recent 0.x release | When you want to follow new releases automatically. Before 1.0, behaviour may change between releases |
| `@<40-character commit ID>` | Exactly that commit. It does not change even if a tag is moved | When your organization requires Actions to be pinned to a commit |
| `@main` | The Action's steps come from main, the installed MergeGuard is the last release | Not recommended. Steps that are still being worked on are used as they are |

The `@v0` tag is moved by the release workflow when a version tag is pushed. That step first ran for 0.11.1, so `@v0` exists from 0.11.1 on.

The list of releases is at <https://github.com/mergeguard-dev/MergeGuard/releases>.

## The summary left on the PR

The same content is attached to the run's Summary. When the check runs again on the same PR, the earlier comment is edited instead of adding a new one.

- Title: one of passed, no rule violation but check needed, number of rule violations, Git conflict, or could not finish. "Check needed" means the project's tests fail only in the merged result, or a request that worked on a branch does not succeed in the merged result. The app's result screen uses the same criteria. `verdict` stays `PASS`, so the step does not fail
- Requests that fail only in the merged result, with the response each version gave. If the refusal is not in `accept`, no `succeeds` rule or recorded confirmation covers it and nothing else is violated, `verdict` is `ERROR` and the summary title says "No verdict yet". If the refusal is expected, write the reason in the JSON shown in the check output and add it to `mergeguard/rules.json` **on the target branch**. As with other rules, an entry added by the PR itself is not used for that PR's check. It applies to exactly the same situation only, and the summary names any branch whose code has changed since then. Changes to JSON files in the `mergeguard/` folder only, such as adding the confirmation, do not count. If the commit from the time of confirmation cannot be found, the branch is listed as changed ([QUICKSTART.en.md](QUICKSTART.en.md), section 4)
- For the four versions (before diverging, A, B, merged): the commit, run status, and the project's own test result
- For each violated rule: the subject, the expected value, the actual value, and whether it appeared only in the merged result
- The check output, folded

GitHub does not let workflows comment on PRs from forks. There the Action does not try; it leaves a notice that the result is in the run's Summary. The check result itself is unaffected.

## GitHub Marketplace

The repository meets the Marketplace listing conditions: public, a single `action.yml` at the root, a name (`MergeGuard check`), a description under 125 characters, and an icon and color (`branding`). Listing it is a manual step: the repository owner accepts the Marketplace Developer Agreement, turns on two-factor authentication, and picks "Publish this Action to the GitHub Marketplace" when drafting a release. It is not listed yet.

## Inputs

| Name | Default | Meaning |
|---|---|---|
| `branch-a`, `branch-b` | In a PR, the PR's branch and its target branch | The two branches to check. Required outside a PR |
| `project-dir` | `.` | Folder of the repository to check |
| `project-id` | `project` | Project ID |
| `adapter` | `mergeguard/adapter.json` in the repository | Path of the connection file |
| `rules` | `mergeguard/rules.json` in the repository | Path of the rule file. `mergeguard export` can create it |
| `rules-from` | `base` | `base` uses the target branch's rule file in a PR. `checkout` uses the checked-out file |
| `input` | `exampleInput` of the connection file | Path of the input file |
| `inputs-dir` | `mergeguard/inputs` when it has inputs | Folder of inputs. Every `.json` in it is run in one check, and the step fails if any violates. Not together with `input` |
| `fixed` | none | A fixed branch. If given, also checks that the violations are gone |
| `fail-on-violation` | `true` | Fail the step on a violation or a Git conflict |
| `fail-on-inconclusive` | empty | When the check could not finish (inconclusive or an error). Left empty, the step fails so a broken check never looks green, except in the not-applicable case, which only warns. `true` fails there too (a typo in the adapter's `whenFile` or `whenText` also skips a step in every version, and would otherwise stay green). `false` always only warns |
| `comment` | `true` | In a PR, leave the summary as a comment |
| `language` | `en` | Language of the summary's title and table headings: `en` or `ko`. Rule names and the check output do not change. Step names and error annotations are in English |
| `label` | none | A name added to the summary title, to tell several checks on one PR apart (give each its own `project-id` too) |
| `version` | Same version as this Action | MergeGuard version to use (for example `0.13.1`). `source` builds from source |
| `token` | `github.token` | Token used to download the release bundle and to comment |
| `port` | `8080` | Port of the MergeGuard server |

## Outputs

| Name | Value |
|---|---|
| `verdict` | `PASS`, `VIOLATION`, `TEXT_CONFLICT`, `ERROR` |
| `not-applicable` | `true` when the only reason for an inconclusive result is that steps of the input were skipped in all four versions: the feature is in neither compared branch, so the input does not fit this PR. Then the Action warns "Not applicable to this pull request; check needed", names the skipped steps and says to check `whenFile` and `whenText` in the adapter file for typos. It does not fail unless `fail-on-inconclusive` is `true`. So the PR's check mark is green, but the summary comment's title says "Not checked … The green check mark is not a pass". In a repository where every PR must really be checked, set `fail-on-inconclusive: true`. The `verdict` stays `ERROR` |
| `exit-code` | Exit code of `mergeguard check`. 0 passed, 1 violation, 2 Git conflict, 3 could not start |
| `run-id` | Run ID of the check |
| `summary-file` | Path of the summary (Markdown) file |
| `installed-from` | `release` (release bundle) or `source` (built from source) |

## Where MergeGuard comes from

The Action downloads the release bundle for the version written in the `VERSION` file of its own repository from GitHub Releases, and compares the sha256.

- The same holds for `@main`. `VERSION` on main is currently 0.15.0 and that release exists, so **the v0.15.0 bundle** is downloaded. So even with `@main`, the MergeGuard that does the checking (server, runner, verdict) is the last release and does not include changes merged to main after it. Only the Action's own steps (`action.yml`, `packaging/action/`) come from main.
- To run the latest source on main, set `version: source`. The Action repository's source is built, which takes a few more minutes.
- With a version such as `version: 0.13.1`, only that version is used and the step fails if it cannot be downloaded. The release bundles of 0.13.0 and earlier were taken down (2026-12-24), so naming one of them fails.
- If you pin a tag of `@v0.13.0` or earlier (without `version`), there is no bundle, so the Action builds from that tag's source, which takes a few more minutes. Moving to `@v0.15.0` or `@v0` is recommended.
- If you give no version and the bundle cannot be downloaded, it is built from source. That happens while `VERSION` has been raised but the release does not exist yet, or when another repository uses the Action while the MergeGuard repository is private (that repository's token cannot read the release).

The output `installed-from` tells you which way it was installed.

## A trigger you must not use

Do not use it with `pull_request_target`. The Action fails at once when it sees that trigger. This Action builds and runs the PR's code, and `pull_request_target` runs with a write token and secrets, so code from a fork could use those permissions. Run it with `on: pull_request`. A PR from a fork then gets read permission only: the check runs and just the comment is missing.

## What has been verified

This repository's self-test (`.github/workflows/action-selftest.yml`) runs the following on every PR that changes the Action or the verdict, runner or server code, with the example repository stockroom.

| Test | What it looks at |
|---|---|
| Building the summary | Whether stored run records give the right summary for a violation, a Git conflict, a pass and a missing record (`packaging/action/summary-test.sh`) |
| Merge queue and target branch | With a made-up `merge_group` event and repository, whether merge and squash queues pick the PR's commit and what is ahead of it, and whether the rules still come from the target branch when `branch-b` is another PR (`packaging/action/merge-queue-test.sh`) |
| Open PR list | Whether only same-repository branches are listed, leaving out this PR, drafts and forks, most recent first, and whether a missing permission is reported (`packaging/action/open-prs-test.sh`) |
| Checking the example repository (source) | Whether building and installing from the current source and checking two branches gives `VIOLATION` |
| Checking the example repository (release) | Whether installing the most recent release bundle gives the same result |
| A request refused only in the merged result | With no rule violation but a request refused only in the merged result, whether the summary says check needed, and whether it is listed as recorded once the reason is added to the rule file on the target branch and the check runs again. Both are `PASS` |
| The PR path | Whether the PR's branch and target branch are picked when no branches are named, whether the target branch's rules are used instead of rules the PR loosened, and whether exactly one summary comment is left |

"The PR path" runs against a branch created on the example repository's remote with the same name as the PR. So a PR that runs this test gets one summary comment marked "Action 자체 시험" (Action self-test). That comment is the example repository's result, not a check of that PR.

Calling it from another repository and PRs from forks were verified in the public test repository [mergeguard-action-sample](https://github.com/mergeguard-dev/mergeguard-action-sample) (2026-12-22). A PR from the same repository gets the result comment; a PR from a fork catches the violation and the result is only in the Summary.

## Things to know

- Each of the four versions is built and run, so expect about four times the target repository's build time.
- The `actions/setup-java` and `actions/setup-node` that the Action uses are pinned by commit ID.
- When there is an input folder (`inputs-dir`, or `mergeguard/inputs/` in the repository), every input in it is run and the step fails if any of them violates a rule. The table in the summary is for the first input that violated; the result of each input and the overall result are in the check output below it. A pass means the inputs given showed no problem; it does not guarantee inputs that were not given.
