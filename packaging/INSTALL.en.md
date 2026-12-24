# Installing MergeGuard

English | [한국어](INSTALL.md)

This is how to use the prebuilt bundle without building the source. A bundle is published for every version on [Releases](https://github.com/mergeguard-dev/MergeGuard/releases).

Most screens and the command output are still in Korean. Button names below are given in Korean with a translation.

## What you need

- macOS, Linux, or Windows 10 or later (for Windows see "On Windows" below)
- git. MergeGuard starts without it, but importing and checking repositories need it, and the screen tells you how to install it.
- Java 21 or later. If you do not have it, the install script downloads one (see "Java").
- Docker. Each version runs isolated in a container during a check. MergeGuard still starts without it (see "Without Docker").

Node is not needed. The screens are prebuilt inside the bundle.

## Install

On macOS and Linux one line installs the latest version. For Windows see "On Windows" below.

```bash
curl -fsSL https://github.com/mergeguard-dev/MergeGuard/releases/latest/download/install.sh | bash
```

The script unpacks the bundle into `~/.local/share/mergeguard/<version>` and links `~/.local/bin/mergeguard`. It does not use administrator rights. The downloaded bundle is compared with its `.sha256` and is not installed if they differ.

Other ways to install:

- **Pick a version.** Download `install.sh` and name the version: `bash install.sh --version 0.13.1`. Versions 0.13.0 and earlier cannot be picked: their install files were taken down (2026-12-24) because those bundles were missing some of the licence notices of the open-source software they include. Their release notes, tags and source are still there.
- **Install from a downloaded bundle (no network).** Download `mergeguard-<version>.tar.gz`, its `.sha256` and `install.sh` from Releases, then:

  ```bash
  bash install.sh --from mergeguard-<version>.tar.gz
  ```

- **If it says it cannot find the latest version.** GitHub's latest-release address is blocked where you are, for example behind a company proxy. Use one of the two ways above.

The `docs/` folder inside the install folder contains this document, the [QUICKSTART](../docs/QUICKSTART.en.md) (using MergeGuard on your own project), the AI setup guide (`AI-SETUP`) and the GitHub Action guide.

## Start

```bash
mergeguard start
```

When the server is up, your browser opens http://127.0.0.1:8080. Enter a GitHub repository address to import it. The steps that follow are in `docs/QUICKSTART.en.md` (where it says `server/bin/mergeguard`, use `mergeguard` in an installed copy). To keep the browser closed, start with `mergeguard start --no-open`. The browser opens only when you start MergeGuard yourself in a terminal, not when a script or another program starts it.

## Examples

On the first start MergeGuard unpacks two example repositories, notice alerts and lab booking, into `data/examples` in the work folder (default `~/.mergeguard/data/examples`) and registers them under "예제로 써 보기" (Try an example). Before connecting your own repository you can open "예제로 써 보기" on the first screen, pick two branches and run a check right away.

- The examples are inside the bundle, so no network is used to get them. Only git is needed.
- If a project or folder with the same name (`notice-lab`, `booking-lab`) already exists, it is left alone.
- To remove one, delete its folder in `data/examples` and the folder with the same name in `projects`. If both are gone, the example is unpacked again on the next start.
- The shop and stockroom examples are not in the installed copy. Build them with the scripts in `lab/` in the source folder.

## Java

If this computer has Java 21 or later, MergeGuard uses it. If not, or if the version is older, the install script downloads Eclipse Temurin JDK 21 (about 200 MB) into the install folder (`~/.local/share/mergeguard/jdk-21`, or `%LOCALAPPDATA%\MergeGuard\jdk-21` on Windows) for MergeGuard alone. It does not use administrator rights and does not touch any other Java, `JAVA_HOME` or PATH on this computer.

- The version to download and the sha256 of its file are pinned inside the install script (as of 2026-12-21 `jdk-21.0.13.1+2`; Windows ARM64 only, `jdk-21.0.12.1+1`). The file comes from the releases of `github.com/adoptium/temurin21-binaries`, and nothing is installed if its sha256 differs from the pinned value. The pinned values were checked to be the same in two places, the Adoptium API (`api.adoptium.net`) and the `.sha256.txt` of the GitHub release. When raising the version, update the tables in both `install.sh` and `install.ps1`.
- A new JDK is fully unpacked into a side folder (`jdk-21.new`) and run once before it replaces the folder in use. If a download or unpack fails midway, the Java you had stays.
- If `MERGEGUARD_JDK_ARCHIVE` holds a file path and a file with the right sha256 is already there, it is used instead of downloading again. If not, the downloaded file is left there (so CI does not download it every time).
- To skip the download, install with `install.sh --no-java` (`install.ps1 -NoJava` on Windows) and install Java 21 yourself.
- The downloaded JDK is also used to build the repositories you check. If a repository needs another Java version, install that version yourself and put it on PATH.
- Deleting the install folder deletes it too.

## Without Docker

MergeGuard starts even when Docker is off or missing. Checks can then run only with "weak isolation", where each version is started as a process on this computer instead of in a container, and **you are asked to confirm that once.**

- What gets weaker: the app under check reaches the outside network and the files on this computer directly, and nothing limits its CPU or memory use. **Use it only on repositories you trust.** Check code from other people, or repositories whose content you do not know, with Docker on.
- What is unavailable: `services` in the connection file (database containers and the like).
- When you run `mergeguard start` in a terminal, it shows this warning and asks whether to check with weak isolation. Under the question it says what each answer does. Answer `yes` (any letter case; `y` is not accepted) to start with weak isolation; the answer is saved in the work folder (`~/.mergeguard/data/weak-isolation.json`). After that you are not asked again and only see the warning.
- If you just press Enter or answer anything else, MergeGuard starts but checks are blocked. Press "약한 격리로 점검하기" (Check with weak isolation) in the notice at the top of the screen to allow them from then on. A confirmation given on the screen is remembered in the same file. While weak isolation is active, the notice "약한 격리로 실행 중" (Running with weak isolation) and the same warning stay at the top of the screen, and "확인 취소" (Withdraw confirmation) undoes it.
- Before you confirm, check requests are not accepted (`WEAK_ISOLATION_NOT_CONFIRMED`), so the app under check never starts. Only a confirmation typed by a person in the terminal or pressed on the screen counts. Requests from scripts or AI tools that try to confirm through the API are refused. `mergeguard try` (the connection test) goes through the same confirmation. "다시 실행" (Run again) for a run that used weak isolation also works only while the confirmation stands (it is refused after you withdraw it, or on a server started with Docker).
- Where nobody can be asked (scripts, CI, a registered service), MergeGuard does not switch to weak isolation, even if an earlier confirmation remains. To check without Docker in such places, give the option yourself: `mergeguard start --mergeguard.isolation=process`. This option skips the confirmation, so use it only where you know what is being checked.
- To isolate with containers, start Docker and restart MergeGuard. MergeGuard does not install Docker for you, because that can need administrator rights and a restart.
- If you give `--mergeguard.isolation=docker` and Docker is off, MergeGuard stops instead of starting it.

Other things to know:

- Registered projects and run records live in `~/.mergeguard`. Change it with `MERGEGUARD_HOME`.
- `mergeguard version` shows the installed version and both folders.
- `mergeguard status` shows whether MergeGuard is running and at which address, and `mergeguard stop` stops the running server (also one started in another window). A running server writes its process number and port to `data/server.json` in the work folder and removes the file when it stops. If a check is running, `stop` ends it and removes the app, containers and temporary folders it started before shutting down. Anything left behind by a crash is removed at the next start. If another program now uses the recorded process number, `stop` leaves it alone. `mergeguard list` shows the registered projects.
- The Claude Code plugin is in `plugin/mergeguard` in the install folder. "점검 준비" (Prepare to check) on the screen shows the command to paste.

## On Windows

Use PowerShell or the command prompt (cmd). Git is required (for example `winget install Git.Git`). If Java 21 or later is missing, the install script downloads it (see "Java").

You can install Git before or after running the install script. If you run the script yourself in a terminal and Git is missing, it asks whether to install Git now with winget. It installs only if you type `y` or `예`; pressing Enter alone does not install (winget itself asks about its terms and administrator rights). If you decline, or it cannot ask (scripts, CI), MergeGuard is installed and you are told Git is missing. `mergeguard start` still starts without Git: the screens, settings and AI connection work, "Git이 필요합니다" (Git is required) appears at the top of the screen, and importing or checking a repository is refused with the same guide (GIT_MISSING). Install Git and restart MergeGuard. Commands that read a repository directly, such as `try` and `check`, do not run without Git and say why. A window where Git was just installed has the old PATH and does not know the `git` command, but the install script and `mergeguard` also look at the PATH a new terminal would get and at Git's default install folders (such as `C:\Program Files\Git\cmd`), so you do not have to open a new window. If Git is installed somewhere unusual and is still not found, open a new terminal.

Download and run the install script in PowerShell to install the latest version.

```powershell
irm https://github.com/mergeguard-dev/MergeGuard/releases/latest/download/install.ps1 -OutFile "$env:TEMP\mergeguard-install.ps1"
powershell -ExecutionPolicy Bypass -File "$env:TEMP\mergeguard-install.ps1"
$env:Path += ";$env:LOCALAPPDATA\MergeGuard\bin"
```

To install from a downloaded bundle, get `mergeguard-<version>.tar.gz`, its `.sha256` and `install.ps1` from Releases, then:

```powershell
powershell -ExecutionPolicy Bypass -File install.ps1 -From mergeguard-<version>.tar.gz
```

- If you ran it yourself in a terminal, after installing it asks "지금 MergeGuard를 켤까요?" (Start MergeGuard now?). Press Enter and it starts in that window (even if PATH is still the old one). Add `-NoStart` to skip the question.
- The bundle is unpacked into `%LOCALAPPDATA%\MergeGuard\<version>` and the command is created as `%LOCALAPPDATA%\MergeGuard\bin\mergeguard.cmd`. That folder is added to your user PATH, so `mergeguard` works from the next new terminal. To use it right away in the window you installed from, run `$env:Path += ";$env:LOCALAPPDATA\MergeGuard\bin"` once (the third line above). Add `-NoPath` to leave PATH alone. Administrator rights are not used.
- Data lives in `%USERPROFILE%\.mergeguard`. The commands are the same as on macOS and Linux (`mergeguard start`, `register`, `try`, `check` and so on).
- Inside a batch file (`.bat`, `.cmd`) call it as `call mergeguard ...`. Without `call` the batch file ends at that line.
- To uninstall, delete the `%LOCALAPPDATA%\MergeGuard` folder.
- The three lines above download the install script into the temp folder (`%TEMP%`), run it, and add the command folder to that window's PATH. A script run with `powershell -File` is a separate PowerShell: it can change your user PATH but not the PATH of the window that called it, so without the third line that window says `mergeguard` is not recognized (new windows are fine). If you download with `-OutFile install.ps1` as the older README said, the file stays in the current folder, and an administrator window opens in `C:\Windows\System32`. Administrator rights are not needed.
- The `install.ps1` attached to a release is pinned to that release (from 0.11.1). It does not ask GitHub for the latest version, and it keeps installing its own version even after a newer one is out. To install a newer version, run the lines above again to download a new `install.ps1`.
- The `install.ps1` of 0.11.0 and earlier stops with "최신 판을 찾지 못했습니다" (Could not find the latest version) when no version is given. After it read the version from the latest-release address, a following check erased the value. That file was taken down with the other install files of 0.13.0 and earlier (2026-12-24). If you still have a copy, do not use it; run the README lines to download a new `install.ps1`.
- An `install.ps1` without a pinned version (the one in the repository) looks for it in three ways in turn (the redirect address, the GitHub API, the address after the redirect) and shows the reason for each if all fail.

**Docker.** To run each version isolated in a container, Docker Desktop (WSL2 mode, Linux containers) must be running. If Docker is missing or only runs Windows containers, `mergeguard start` asks once whether to check with weak isolation (see "Without Docker").

**What has been verified.** On the GitHub Actions Windows server (windows-latest), install, server start, project registration, applying rules and an example check (process isolation) that finds one violation are verified (`.github/workflows/windows.yml`). The README lines are run against the latest published release, in Windows PowerShell 5.1 and in the System32 folder, every night and at each release (`.github/workflows/install-latest-windows.yml`). On a real Windows 10 PC (PowerShell 5.1, administrator window) a person saw the 0.11.0 README lines stop while looking for the latest version (2026-12-22). The cause was the script fault described above, so it was the same on every PC. The three ways of looking are each tested separately on Windows (`windows.yml`). On a real Windows 10 PC (command prompt, a folder with a Korean path on a OneDrive desktop), a person verified installing v0.10.0 with `-From` and the Java download (2026-12-22). At that time Git was not found in the same window where it had just been installed; later versions find it. Not yet verified: checking with Docker isolation on Windows, starting the server and clicking through the screens on a Windows PC, and running the whole unit test suite on Windows. Inside WSL2, install the same way as on Linux.

## Upgrading and uninstalling

- New version: install again. A new version folder is created and the command points to it. Data in `~/.mergeguard` stays.
- Uninstall: delete the `~/.local/share/mergeguard` folder and `~/.local/bin/mergeguard`. To remove your data too, delete `~/.mergeguard`.
- If you are connected to the free model, the downloaded Ollama starts together with MergeGuard. To stop it, press "AI 없이 쓰기" (Use without AI) on the connection screen (it stops right away and does not start next time). To prevent any download or start, run `mergeguard start --mergeguard.local-runtime=off` or set the environment variable `MERGEGUARD_LOCAL_RUNTIME=off` (in Windows PowerShell, `$env:MERGEGUARD_LOCAL_RUNTIME="off"`). MergeGuard never starts or stops an Ollama you installed separately.
- If you pressed "무료 모델 설치하고 연결" (Install the free model and connect) on the connection screen, the program that runs the model (Ollama) is unpacked in `data/ollama` in the work folder (2.3 GB as measured on Windows). Delete that folder to remove it. The downloaded model (about 1 GB) is in Ollama's own `~/.ollama/models` (`%USERPROFILE%\.ollama\models` on Windows). Delete that folder as well if you do not use Ollama otherwise.

## If you used the source folder before

`server/bin/mergeguard` in the source folder keeps data in `server/projects` and `server/data`. The installed copy uses `~/.mergeguard`, so the two have separate project lists. To move over, copy both folders into `~/.mergeguard`.

## Homebrew (planned)

A formula draft is in `packaging/homebrew/mergeguard.rb`. The repository and Releases are public (since 2026-12-22), but the tap repository does not exist yet. Once the formula is published to a tap, `brew install mergeguard-dev/tap/mergeguard` will work. Until then use the install script above.
