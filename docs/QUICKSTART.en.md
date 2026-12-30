# Using MergeGuard on your own project

English | [한국어](QUICKSTART.md)

This is the order for finding, together with Claude Code, errors that only appear when two feature branches are combined, before you merge them. The first connection takes some time. After that, one line, `/mergeguard:check`, is enough.

Most screens and the command output are still in Korean. Button and screen names below are given in Korean with a translation the first time they appear.

## What you need

- Java 21, Git 2.38 or later, and Docker (running). For AI, either Claude Code or one AI connected on the "연결" (Connections) screen is enough, and with neither you can still check by writing the connection file yourself. Node 20 or later is needed only the first time the screens are built from source.
- A repository to test: **a Spring Boot project (Gradle Wrapper or Maven)**. Register a folder cloned on this computer, or import it on the screen with an `https://github.com/…` address (section 3). Other remote addresses are not accepted. **You do not have to add any MergeGuard code to the repository.**
- The app runs inside a container with no outside network. For an app that needs a database, list the database container in the connection file so it starts alongside (section 3). An app that cannot start without an outside API (mail, payments and so on) needs a fake implementation in a test profile. The build runs outside the container, on this computer, with the repository's own build tool (for Maven the repository's `mvnw`, or this computer's `mvn` if there is none). A Maven version that `mvnw` downloads for the first time is installed one at a time before the builds start. If the installed copy is already broken, it is moved to a folder with `.broken-` in its name in the same place (`~/.m2/wrapper/dists`) and installed again. You can delete the moved folder.

## 1. Start the server

```bash
server/bin/mergeguard start
```

If you use the installed copy ([packaging/INSTALL.en.md](../packaging/INSTALL.en.md)), read `server/bin/mergeguard` in this document as `mergeguard`. Nothing is built, and data lives in `~/.mergeguard` instead of under `server/`.

This builds the runner, the server and the screens, starts them, and the screens appear when you open `http://127.0.0.1:8080` in a browser. You do not start the screens separately. If Docker or the port has a problem, it tells you why. Leave this terminal running.

If another program uses 8080, start on another port. Then also set `MERGEGUARD_URL` so that `mergeguard` commands in other terminals and Claude Code know the address.

```bash
server/bin/mergeguard start --server.port=8081
```

```bash
export MERGEGUARD_URL=http://127.0.0.1:8081
```

To use it from any folder, add one line to your shell settings (`~/.zshrc` and so on). From here on this document just says `mergeguard`.

```bash
alias mergeguard="<MergeGuard folder>/server/bin/mergeguard"
```

To use AI without the screens (servers, CI), give the key as an environment variable before starting. The service is chosen by the shape of the key (`sk-ant-…` is Claude, `sk-proj-…` is OpenAI); for any other shape you must set `MERGEGUARD_AI_PROVIDER` or it does not turn on. A connection made on the "연결" screen takes priority. The key is never passed to the build or run of the app under check.

```bash
export MERGEGUARD_AI_API_KEY=...                # a Claude or OpenAI key
export MERGEGUARD_AI_MODEL=claude-haiku-5-5     # optional. Empty means the service's default model
export MERGEGUARD_AI_MAX_TOKENS=16000           # optional. Upper limit on the length (cost) of one answer
mergeguard start
```

The variables are listed in [.env.example](../.env.example), and each path from the very beginning is in [AI-SETUP.md](AI-SETUP.md).

## 2. Install the plugin in Claude Code

After starting the server, type this in Claude Code. Expanding "프로젝트 추가" (Add project) on the screen gives you the command with this computer's path filled in.

```text
/plugin marketplace add <MergeGuard folder>/plugin
/plugin install mergeguard@mergeguard-local
```

You can also install straight from the GitHub repository. The `.claude-plugin/marketplace.json` at the top of the repository is the listing. These two lines were actually installed with Claude Code 2.1.353 on 2026-12-22.

```text
/plugin marketplace add mergeguard-dev/MergeGuard
/plugin install mergeguard@mergeguard
```

You are set when `/mcp` shows mergeguard as connected. If you started the server later, reconnect from `/mcp`. To try it once without installing: `claude --plugin-dir <MergeGuard folder>/plugin/mergeguard`.

## 3. Connect a repository

### Import a GitHub repository on the screen

Start the server, put `https://github.com/owner/repository` into "GitHub 저장소 주소" (GitHub repository address) on the first screen and press "불러오기" (Import). The server clones it to `server/data/repos/<id>` on this computer (`~/.mergeguard/data/repos/<id>` in the installed copy), registers it, and lets you pick from every branch on the remote. The repository is never changed or pushed anywhere.

- Only repositories on GitHub (github.com) are accepted. The address can be written as `github.com/owner/repository`, `git@github.com:owner/repository.git`, or copied from the browser address bar with `…/tree/main` or `…/pull/12` at the end; the owner and repository name are picked out of it. If it also names a subfolder, as in `…/tree/main/complete`, that folder is preselected as the one to check. Clone repositories from elsewhere yourself and register them with `mergeguard register` below.
- A private repository is fetched if this computer's git has a saved login, or if you logged in to GitHub on the "연결" screen (see "Private repositories: GitHub login" below). The screens have no field for a token or password.
- After the import, "점검 준비" (Prepare to check) on the project screen shows what is left, in order: connection file, rules, check. Paste the command shown there into Claude Code (`/mergeguard:setup <id>`) and Claude reads the source and the two branches, drafts the connection file, starts one branch to test it, and suggests rule candidates. Drafts and candidates are marked "AI 초안" (AI draft) and "AI가 제안한 후보" (suggested by AI) on the screen and are used for checks only after a person reads and approves them. On this path the AI work is done by your own Claude Code. The server calls an AI only when you connected one on "연결" and handed it the work yourself on the screen.
- You do not need Claude Code. If you connected an AI on "연결", hand it the work on the screen. The plugin (section 2) is not needed on this path.
  1. In "앱에서 바로 준비하기" (Prepare right in the app) under "점검 준비", pick two branches. If you write what must hold in one sentence, that sentence becomes the requirement of the first rule.
  2. Press "AI에게 준비 맡기기" (Let AI prepare). The server reads the source and asks the connected AI for a connection-file draft, really builds and starts both branches on this computer to test it, and on failure gives the output back to the AI to fix. It also returns up to three rule candidates.
  3. Read and approve the draft and the candidates. They are used for checks only once approved.
  - Two things to know before pressing (also written right above the button): the AI is called up to four times, and a paid service may charge for each. The test starts that repository's app from an AI draft no person has read yet, so press it only on a repository you trust.
  - What goes to the AI: the source files the two branches changed, the controllers and the classes they name, `application*.yml` and `.properties`, and the build files. Values that look like passwords, tokens or keys are replaced with placeholders such as `[MASKED-1]`, but not every secret can be found ([PRIVACY](PRIVACY.en.md)). At most 150,000 characters in total; files beyond that are not sent. With a model on this computer nothing leaves it.
  - The connection test runs that repository's build and its own tests on this computer (see the `runTests` note below), once per branch and again after every fix.
  - A connection file that a person wrote or approved is never overwritten. If the AI never manages to write one in the right format, that ends as a failure and the skeleton stays as it was.
  - With the free model on this computer, the model does not write the connection file. The server builds the draft from the addresses and body fields it finds in the source and tests it. It then offers up to six conditions that held in the tests of both branches as rule candidates (stock never exceeds its initial value, a value never goes negative, the same id never appears twice). The model is not called. The sentence you wrote is not attached to a candidate automatically: approve the one that means the same, reject the rest, and write the rule yourself if none does. This works when the branches add requests and the repository has a POST that creates the data they use and a GET that lists it. If the repository does not fit (it needs a login, or the bodies are nested) or the draft fails the test, the model takes over, and a small model often fails. Use "화면에서 직접 쓰기" (Write it on the screen) then.
- If the repository has `mergeguard/adapter.json`, that file is used. If not, the JSON API addresses are found in the source and a skeleton is created at `server/projects/<id>/adapter.json`. The skeleton has empty request bodies and example input, so it cannot check anything as is, and the project screen says so. To fill it in without AI, open "화면에서 직접 쓰기" (Write it on the screen) in step 1 of the project screen. It is a form. "저장소에서 찾은 주소" (Addresses found in the repository) lists the addresses found in the source of every branch, including ones that exist on only one branch, and says which branches have each. Pressing "요청으로 넣기" (Add as a request) fills the body fields from the request type, creates input values of the same names with examples, and, for an address that exists on only one side, adds the feature entry (`features`) as well. "빈 본문 채우기" (Fill empty bodies) fills the skeleton's empty bodies in one go. Adjust the example values and the order, then press "저장" (Save). The form builds the input format (`inputSchema`) and the example input (`exampleInput`). Items the form does not cover, such as a login header or a database to start alongside, go in "JSON으로 직접 고치기" (Edit as JSON) below it, using the table below. The form leaves those items alone. If the format is wrong it is not saved and each wrong place is listed. Once saved it counts as a file you wrote and is used for checks without a separate approval. After saving, "이 브랜치로 연결 시험" (Test the connection with this branch) in the same place really starts one branch and sends the example input (no AI is called; the repository's build runs on this computer). You can also edit that file in an editor, or open Claude Code in the cloned folder and use `/mergeguard:setup`. Edits show up on the project screen right away.
- An app that needs a login or a database is prepared in the form too. Under "앱을 띄우는 환경" (Environment the app starts in) you add the database to start next to the app (PostgreSQL, MySQL, MariaDB, MongoDB and Redis each have a button that adds the service and the environment variables the app connects with), environment variables for the app, the profile and the build limit. If the build files name a database driver, or a settings file reads environment variables as `${NAME}`, those are suggested first. Images are not downloaded, so pull them beforehand with the `docker pull` line the form shows. Under "로그인과 머리글" (Login and headers) choose the login address and press "로그인 요청 넣기" (Add the login request): the login request goes first and the token from its response is added to every request as a header (for an app that logs in with a cookie only the request is added). Each request can also keep values from its response ("응답에서 꺼내 둘 값") and carry headers of its own. Write only made-up test accounts and passwords.
- For an app that has no list address and only returns one thing at a time, such as `GET /api/accounts/{id}`, press "읽을 표로 넣기" (Add as a table to read) on that address. The `{id}` in the address is tied to an input value and "응답이 하나" (One object) is turned on.
- Addresses are found in multi-module repositories and in projects that sit in a subfolder too. If the top of the repository has no build files and only subfolders do, choose one in "점검할 폴더" (Folder to check) at the top of the form. The chosen folder becomes `projectDir` in the connection file, and only that folder's addresses are listed. If there is only one to choose, it is already chosen. A multi-module repository that builds from the top has nothing to choose.
- If the repository has `mergeguard/rules.json`, the rules you do not have yet are shown under "지켜야 할 규칙" (Rules to keep). Pressing "초안으로 넣기" (Add as drafts) makes them drafts; they are used for the verdict only after you read and approve them. You can add them once the connection file is done. A rule whose id you already have is not changed.
- When new branches or commits are pushed, press "GitHub에서 다시 받기" (Fetch from GitHub again) on the project screen. If you edited files in the cloned folder, it stops instead of overwriting them.
- Fetching runs no code. Builds and runs happen when you start a connection test or a check (see the `runTests` note below).

The first screen shows only your own repositories. Examples are behind the "예제로 써 보기" (Try an example) button. The installed copy unpacks the notice-alert and lab-booking examples on first start; in the source folder you see the lab repositories you built with the `lab/` scripts.

### Register a repository that is on this computer

Run `mergeguard register` in the repository folder. It registers the project even without a connection file, and you fill in the connection with the form on the project screen. When you add addresses found by the form, create requests (no `{name}` in the address) go before requests such as cancel or confirm.

If you use Claude Code, open it in your repository and type `/mergeguard:setup`. Claude reads the API and the two branches, writes the connection file, registers the project, and really starts one branch to confirm the connection. You can also write it yourself.

If you start without Claude Code, first create a skeleton in the repository folder. It finds the JSON API addresses in the source (`@GetMapping` and the like in `@RestController`), writes `mergeguard/adapter.json`, and tells you what to edit. It reads the source as text only and does not build or run anything, and it does not overwrite an existing file. The skeleton's request bodies and example input are empty; fill them in using the table below.

```bash
mergeguard init
```

If several subfolders hold projects, choose one: `mergeguard init --project-dir services/order`.

### The connection file `adapter.json`

It lists the requests sent identically to all four versions and the addresses the result is read from. Only the API the app already has is used. Keep it at `mergeguard/adapter.json` inside the repository, or outside the repository and point to it with `--adapter` when registering. A full example is `lab/stockroom-src/mergeguard/adapter.json` (a stock and order service with no MergeGuard code at all).

| Field | Meaning |
|---|---|
| `schemaVersion` | 1 |
| `features[]` | A feature name and a source file that exists only in versions that have the feature. `{"name":"CANCEL","whenFile":"src/main/java/…/CancelController.java"}`. Whether each version has the feature is decided by whether this file exists |
| `features[].whenText` | For a feature that adds a method or address to an existing file instead of a new file. The feature counts as present only in versions where that file contains this text. `{"name":"LOST","whenFile":"src/main/java/…/LoanController.java","whenText":"/{id}/lost"}` |
| `steps[]` | Requests to send, in order: `name`, `method`, `path`, `body`. With `feature`, the request is sent only to versions that have that feature |
| `steps[].forEach` | Name an input array such as `"$orders"` to send once per item. Use `"$item.id"`, or `{item.id}` in a path |
| `steps[].accept` | 4xx codes (not 404) for a request that is allowed to be refused. 2xx is always normal and 5xx is always a run failure. A refusal that is not listed still does not stop the check when every version that received the request refused it the same way; it is only pointed out (section 4). If a request that worked on a branch is refused only in the merged result, do not list the code here. Write a `succeeds` rule instead (section 4) |
| `observe[]` | An observation table name and the GET address to read. The response must be an array of rows. If it is wrapped, as in `{"content":[…]}`, give the array's place with `rowsAt: "content"`. One row is one subject; values are numbers, strings or booleans |
| `observe[].single` | With `true`, a response (or the field at `rowsAt`) that is one object is read as one row. Use it for an app that has no list address and only returns one thing at a time, such as `GET /api/accounts/{id}` |
| `{name}` in `observe[].path` | Filled like a step path, from an input value (`{accountId}`) or a value an earlier step saved (`{saved.accountId}`). With `"forEach": "$accounts"` the address is read once per item into one table, and the item is written `{item.id}` in the path. A 404 from an address filled this way means that version does not have that thing, and it is read as no row (in a connection trial, a table with nothing read asks you to check the address). A 404 from an address that is not filled is a failed run, as before |
| `inputSchema` | JSON Schema of the input `values`. Inputs produced by AI are validated with it too |
| `exampleInput` | An example input, used for registration and the connection test |
| `readyPath` | GET address used to see whether the app is up. Without it the first observe address is used (it waits for a 2xx). If every observe address is filled from input values, it waits for any answer from `/` |
| `profile` | Spring profile to activate (optional) |
| `runTests` | `false` skips the project's own tests in the build. The default is to run them. The build and those tests run on this computer with the repository's build tool, not in the container. If the tests pull Docker images (Testcontainers and the like) or reach outside services, that really happens, so set `false` if you do not want it |
| `buildSeconds` | Build time limit for one version (60 to 1800 seconds) |
| `projectDir` | The folder of the project when it sits in a subfolder of the repository (for example `complete` or `services/order`). The build, the search for the runnable jar and the team test results all use this folder, and `artifact` is written relative to it. Only `whenFile` under `features` is still written from the top of the repository. The folder must be the same in all four versions |
| `buildParallel` | Number of versions built together (1 to 4, default 2). Requests and observations always run one version at a time. Use 1 if memory is short |
| `artifact` | Path of the runnable jar. Without it, one is looked for in the top-level `build/libs` or `target`. If none is there (multi-module repositories), module folders two levels down are searched, and if there are several, the one jar packaged by Spring Boot is used when there is exactly one. If it cannot decide, the connection test lists the jars it found |
| `headers` | Headers added to every request. Values saved by an earlier step can be used, as in `{"Authorization": "Bearer {saved.token}"}` |
| `steps[].save` | Values taken from the response JSON and kept. `{"token": "data.accessToken"}`. Later steps use them in a path as `{saved.token}`, in a body as `"$saved.token"`, and in headers |
| `steps[].saveKey` | The key for saving separately per item in a repeated step. `"saveKey": "$item.ref"`. Later, pick one by key: `{saved.orderId[item]}`, `"$saved.orderId[item.ref]"` |
| `steps[].files` | Files to upload with the request. When present the request is sent as `multipart/form-data`. `{"file": {"filename": "rows.csv", "text": "$csv", "type": "text/csv"}}`. The key is the form part name. Give the content as `text` (literal text, or `"$inputName"` for text from the input) or as `base64`, one of the two. It cannot point to a file on this PC or in the repository. The fields of `body` go along as form fields (object or array fields as JSON parts). Up to 5 per request |
| `steps[].saveHeader` | A value to keep from a response header. `{"orderId": "Location/last"}`. With `/last` at the end only the last segment of the address is kept, like the `17` of `Location: /orders/17`. Used exactly like `save`, and `saveKey` applies to it as well |
| `steps[].insteadOf` | When the same action is sent to a different address depending on the version, write the name of the first step on the step for the later address. Both steps need a `feature`. If one of them was sent in a version, the other is not left as a "skipped step" and does not block the verdict, and the features of both steps are left out of the check that "the features of the merged result are the union of both branches". See "A branch that moved an address" below |
| `skipTasks` | Gradle tasks to leave out of the build. `["test", "asciidoctor"]`. For projects whose runnable-jar task depends on test or documentation tasks, so that the build fails or takes long even with `runTests` set to `false` (passed as `-x name`). Not used for Maven |
| `steps[].headers` | Headers added to that request only |
| `env` | Environment variables for starting the app. `{"DB_URL": "jdbc:postgresql://db:5432/app"}`. A value may be up to 2000 characters |
| `services[]` | Containers started with the app. `{"name": "db", "image": "postgres:16-alpine", "port": 5432, "env": {…}}` |

Every version starts empty in a new container, so no reset address is needed. Seed data that the app inserts on startup goes into all four versions alike.

**A branch that moved an address.** When one branch moves `POST /api/files` to `POST /api/v2/files`, that branch and the merged result no longer have the old address. Declare each address as a feature (`whenFile` and `whenText` tell which versions have it) and write `"insteadOf": "name of the old step"` on the step for the new address.

```json
"features": [{"name": "V1", "whenFile": "src/main/java/app/FileController.java", "whenText": "@PostMapping(\"/api/files\")"},
             {"name": "V2", "whenFile": "src/main/java/app/FileController.java", "whenText": "@PostMapping(\"/api/v2/files\")"}],
"steps": [{"name": "upload", "feature": "V1", "method": "POST", "path": "/api/files",
           "body": {"owner": "$owner"}, "files": {"file": {"filename": "notes.txt", "text": "$text"}}},
          {"name": "upload_v2", "feature": "V2", "insteadOf": "upload", "method": "POST", "path": "/api/v2/files",
           "body": {"owner": "$owner"}, "files": {"file": {"filename": "notes.txt", "text": "$text"}}}]
```

If neither could be sent in some version, the verdict is held as before (`STEP_NOT_RUN`).

**APIs where the server creates the ID.** When creating an order makes the server choose a number that later requests must use, put a name of your own (`ref`) in the input and save the number per name with `saveKey`.

```json
{"name": "order", "method": "POST", "path": "/api/orders", "forEach": "$orders",
 "body": {"qty": "$item.qty"}, "save": {"orderId": "id"}, "saveKey": "$item.ref"},
{"name": "cancel", "method": "POST", "path": "/api/orders/{saved.orderId[item]}/cancel", "forEach": "$cancels"}
```

With the input `{"orders": [{"ref": "A", "qty": 1}, {"ref": "B", "qty": 2}], "cancels": ["B"]}`, the cancel request goes to the number order B received. Numbers may differ between versions. Rules are judged on the values in the observed tables, so using the number itself as a rule's `subject` can make comparison across versions go wrong. Use a value the input decides, such as a product code, as the subject.

**APIs that need a login.** Put the login request first, take the token with `save`, and use it in `headers`. Requests before the login go without that header. For apps that log in with a session cookie, cookies are carried along automatically, so the login step is all you write. Saved values are not kept in run records. Use test-only accounts and passwords (the connection file is copied into run records as is). A full example is `lab/stockroom-src/mergeguard/adapter-auth-db.json`.

```json
"steps": [
  {"name": "로그인", "method": "POST", "path": "/login",
   "body": {"user": "tester", "password": "test-only"}, "save": {"token": "data.accessToken"}}
],
"headers": {"Authorization": "Bearer {saved.token}"}
```

**Apps that need a database to start.** List a database image in `services` and each version gets a new database container on the same dedicated network as the app. That network cannot reach the outside. The app connects using `name` as the host name, and you pass connection details in `env`. With `port`, the app starts only after that port is open. MergeGuard does not download images. If one is missing, run `docker pull <image>` yourself. Up to three services, with Docker isolation only. Service containers start with the default capabilities dropped and only `CHOWN`, `DAC_OVERRIDE`, `FOWNER`, `SETGID` and `SETUID` kept (checked with the official MySQL, MariaDB, PostgreSQL, Redis, MongoDB and Prometheus images). An image that needs any other capability to start cannot be used. Every version starts with an empty database, so the app must create its schema on startup (Flyway, `schema.sql` and so on).

```json
"env": {"DB_URL": "jdbc:postgresql://db:5432/app", "DB_USER": "app", "DB_PASSWORD": "test-only"},
"services": [{"name": "db", "image": "postgres:16-alpine", "port": 5432,
              "env": {"POSTGRES_DB": "app", "POSTGRES_USER": "app", "POSTGRES_PASSWORD": "test-only"}}]
```

**Keeping connection code inside the app (optional).** If features are hard to tell apart by file, or no API exposes the values to observe, put a controller that is active only in the `mergeguard` profile on the common ancestor and set `featuresPath` (answering `{"features":["COUPON"]}`), `resetPath` and `resetBody`. `features[]` and `featuresPath` cannot be used together. An example is `lab/shop-lab-src/`.

### Register and test the connection

Run this in the repository folder. The ID comes from the folder name; to choose another, write `mergeguard register <ID> <folder>`.

```bash
mergeguard register
```

If the connection file is outside the repository, add `--adapter <path>` the first time. After editing the file, register again with the same command. `mergeguard doctor <ID>` tells you what is missing.

You can register before there is a connection file. In that case open the address it prints and fill the file in under "화면에서 직접 쓰기" (Write it on the screen) on the project screen. If the repository has a rule file (`mergeguard/rules.json`), the command says so too.

Before running four versions, build and start a single branch and send the example input to see whether the connection is right. It takes about 30 seconds.

```bash
mergeguard try <ID> feature/cancel-order
```

You get the response code of every request, the observed rows, and the build and run times. On failure it shows which request was stopped by which response, and the end of the log.

## 4. Set the rules

```text
/mergeguard:rules my-shop Even with a coupon and points together, the amount to pay must not go below 0
```

Claude drafts the rule, and only what a person reads and approves is used for verdicts. Approve on the screen or in a terminal you opened yourself. To write a rule yourself, make a file and submit it as a draft (approval is separate in the same way).

To write one on the screen without AI, open "양식으로 규칙 쓰기" (Write a rule with the form) under "지켜야 할 규칙" (Rules to keep) on the project screen. Write what must hold in one sentence, choose the kind (compare a value in every row, no duplicates, compare a count or sum per group, compare rows per input item, no overlapping ranges, a request must succeed) and the table (for "a request must succeed", a request from the connection file instead), fill in the fields for that kind, and press "규칙 초안 넣기" (Add rule draft). The list then shows a "검사 방법" (How it is checked) sentence that the server produced by reading the rule. Read whether that sentence matches what you meant, then approve. The field names you can use are in the rows of the connection test output. Items the form lacks, such as `whenFeature`, go in through a file as below.

```json
{"requirement": "쿠폰과 포인트를 함께 써도 결제 금액은 0원보다 작아지면 안 된다",
 "rule": {"id": "PAYABLE_NOT_NEGATIVE", "title": "결제 금액은 음수가 될 수 없다", "type": "each",
          "table": "orders", "subject": ["id"], "field": "payable", "op": ">=", "right": 0}}
```

```bash
mergeguard draft-rule my-shop rule.json
```

```bash
mergeguard approve-rule my-shop PAYABLE_NOT_NEGATIVE
```

A rule that was approved by mistake or has wrong content is fixed in the rule list on the project screen. "승인 취소" (Undo approval; "거절 취소", Undo rejection, for a rejected rule) turns the rule back into a draft and takes it out of the verdict. "고치기" (Edit) loads the rule into the form, and submitting it again replaces it with a draft of the same id (a rule that was approved must be approved again). "지우기" (Delete) removes it from the list. Undone decisions and the content before an edit stay in the rule's "지난 기록" (History), and deleted rules stay in `rules-removed.json` in the project folder.

| Kind | Example |
|---|---|
| `unique` | A student never gets the same notice twice |
| `each` | Every order's amount to pay is 0 or more. The right-hand value can be an input value such as `"$stock"` |
| `group` | The sum of reserved quantity per product is at most the stock |
| `perInput` | Every order in the input has exactly one payment record |
| `noOverlap` | Booking times for the same room do not overlap |
| `compare` | The sum of ordered quantity per product is at most that product's stock. A per-item sum or row count in one table is compared with the same item in another table |
| `succeeds` | A read-only user can still query metrics. One request from the connection file (`step`) must succeed (2xx) every time it is sent |

**Looking at some rows only (`where`) and comparing two tables (`compare`).** A rule that reads a table (`unique`, `each`, `group`, `perInput`, `noOverlap`, `compare`) can carry `where`, and then it looks only at the rows that meet every condition. There can be up to five conditions, and a value is a number, a string, `true`/`false`, `"$inputName"`, `null` (with `==` and `!=` only: whether the field is empty), or `{"field": "total"}` (another field of the same row; "only orders that have paid less than the total" is `{"field": "paid", "op": "<", "value": {"field": "total"}}`).

```json
{"requirement": "A paid order's amount to pay cannot be negative",
 "rule": {"id": "PAID_NOT_NEGATIVE", "title": "A paid order's amount to pay cannot be negative",
          "type": "each", "table": "orders", "subject": ["id"], "field": "payable", "op": ">=", "right": 0,
          "where": [{"field": "status", "op": "==", "value": "PAID"}]}}
```

`compare` groups one table by `by`, takes the sum (`sum`), the number of rows (`count`), the largest value (`max`) or the smallest value (`min`), and compares it with the same item in another table (`other`). In a table with one row per item, `sum` is that row's value. "The highest bid per item equals that item's current price" puts `"aggregate": "max"` on the left.

```json
{"requirement": "Ordered quantity that is not cancelled plus remaining stock equals the received quantity",
 "rule": {"id": "STOCK_ADDS_UP", "title": "Ordered quantity that is not cancelled plus remaining stock equals the received quantity",
          "type": "compare", "table": "orderItems", "by": ["productId"], "aggregate": "sum", "field": "quantity",
          "where": [{"field": "status", "op": "!=", "value": "CANCELLED"}],
          "plus": {"table": "products", "by": ["id"], "aggregate": "sum", "field": "stock"},
          "op": "==",
          "other": {"table": "products", "by": ["id"], "aggregate": "sum", "field": "received"}}}
```

- `other.by` must have as many fields as `by`; items are matched by value, in order. Leave out `by` on both sides to compare the whole tables at once.
- Every item that appears in either table is checked. An item with no rows on one side counts as 0 there (`max` and `min` too). A product with no orders has an ordered quantity of 0, and an order for a product that is missing from the product table is compared with a stock of 0.
- Write `right` (a number or `"$inputName"`) in place of `other` to compare with that value. For example, add the remaining stock with `plus` and compare with the received quantity from the input with `"right": "$stock"`.
- With `right`, only items that appear in the left-hand table (or in `plus`) are checked. "Every product has at least one order" written with `right: 1` misses a product that has no orders, because it is not among the items. Write such a requirement with `other`, against the row count of the product table.
- When items are matched, numbers that are written differently but have the same value are the same item (`1`, `1.0`, the text `"1"`).
- `plus` is optional and is added to the left-hand value. `other` and `plus` can each carry their own `where` (the form on the screen takes conditions for the first table only; write the others in JSON or through an AI draft).
- If a field named in `where` is missing from a row, the row is not dropped and the check ends as inconclusive, because it may be a typo in the rule. A field whose value is `null` matches only a `null` condition. When two fields of the same row are compared, they are equal only if both are `null`.
- Use `where` only when the requirement is about some of the rows. Using it to leave out rows that break the rule hides the violation. The sentence you read before approving starts with "…행만 본다" (looks only at these rows), so check it there.

**Catching a request that is refused after the merge.** When one branch tightens a permission or a condition and the other adds a new address, each works alone and yet the merged result can answer 403. The stored data does not change, so a rule that reads tables cannot see it. `succeeds` names a `steps[].name` instead of a table.

```json
{"requirement": "읽기 전용 사용자도 지표를 조회할 수 있다",
 "rule": {"id": "READER_CAN_QUERY", "title": "읽기 전용 사용자도 지표를 조회할 수 있다",
          "type": "succeeds", "step": "읽기 전용 사용자가 지표 조회"}}
```

- A 4xx other than 404 is a violation, even when the code is listed in that step's `accept`. A 404 or 5xx may mean a broken app or a wrong address, so it is left as inconclusive and not called a violation.
- If only one branch has the request, write `features` and that step's `feature`. The request is then not sent to versions without the feature, and their responses are not counted. Without it, a refusal in BASE can make the result read as a problem that existed before the merge.
- A request sent several times through `forEach` is judged one by one (`주문 #2` is the second one).
- If a later request needs a value (`save`) that the refused request should have returned, the run stops there. The result is then inconclusive, not a violation, and the reason also names the request that was refused first.
- Even without a rule, the result screen and the terminal tell you when a request that succeeded on a branch does not succeed in the merged result.
- If that refusal (a 4xx other than 404) is not in `accept` either, the remaining requests and observations still run. If another rule is violated, the result is a violation. If not, the result is inconclusive (`REFUSED_AFTER_MERGE`), not a pass. A rule that expects the effect of the refused request can itself be reported as violated (`MERGE_ONLY`) here. This happens even when the refusal is correct, and confirming the refusal does not remove that violation, so check whether the rule should also hold when the request is refused. Approve a `succeeds` rule if the request must succeed, or confirm the refusal as below if it is expected, then check again. A refusal listed in `accept` is only pointed out and does not change the verdict or the exit code.
- When a refusal listed in `accept` means something was never created, and a later request names that same thing (confirming an order that was refused for lack of stock), the app usually answers 400 or 404. The check then carries on to the end in every version, and the result says that it did not see what happens when that request succeeds. A 401, 403 or 5xx may have another cause, so the check still stops there. The check does not verify that the thing is really missing. It goes by whether the name first appeared in the input values of the refused request. If the thing was already in the app's data, even a refusal that happens only in the merged result is just pointed out and does not hold back the verdict, so the check can end as "문제 없음" (no problem). Look at the request and the responses per version in the result, and approve a `succeeds` rule if the request must succeed.
- A request that the input itself makes the app refuse (an order for more than the stock, for example) is not caused by the merge. Even when the refusal (a 4xx other than 404) is not in `accept`, the check runs to the end and gives a verdict if every version that received the request got the same responses in the same order. The result says "이 입력에서 네 버전 모두가 똑같이 거절했습니다" (every version refused it the same way for this input) and shows the start of the app's answer (`refusedEverywhere` in the run record). This input did not show what happens when that request succeeds, so even after a pass it is worth checking once more with an input that is not refused. Later requests that need a value (`save`) the refused request should have returned are not sent. If the versions answered differently (only one branch refused, or the codes differ), that version is an environment error as before, and the reason lists the response per version. A 404, a 5xx or a 401 (not logged in) is an environment error even when every version returns it; a 401 in every version points at the login settings in the connection file, not at the input. A request watched by a `succeeds` rule is not passed over this way; the rule judges it.

**When the refusal is expected.** A refusal after the merge can be correct, for example a 409 when confirming an order that was already cancelled. Open "요청이 거절되는 게 정상인가요?" (Is it normal for this request to be refused?) on the result screen and confirm it with a reason. Without the screen (in CI, for example), take the JSON in the check output, write the reason in the empty `requirement` and `title`, add it with `draft-rule` and approve it. It stays in the rule list as `refusalExpected`, and the approval can be undone or the entry deleted like any rule.

```json
{"requirement": "취소한 주문은 확정할 수 없다",
 "rule": {"id": "REFUSAL_OK_5201B99E", "title": "취소한 주문은 확정할 수 없다", "type": "refusalExpected", "step": "확정",
          "seen": {"case": "stock-example", "setup": "1f0c…(16 digits)", "a": "feature/cancel-order", "b": "feature/deferred-stock",
                   "responses": {"BASE": "SKIPPED", "A": "SKIPPED", "B": "200", "MERGED": "409"},
                   "commits": {"A": "16d78fe…", "B": "609504c…"}}}}
```

- From the next check on, the result reads "문제 없음" (no problem), with "확인한 거절" (confirmed refusal) and the reason below it. The refusal itself is not hidden.
- **It applies to exactly the same situation only.** The request, the input values, the connection file (`setup` is a fingerprint of these two), the names of the two branches and the responses of all four versions must match. If any of them differs, the check asks again. For a request sent several times, which one was refused also counts. Swapping the two branches is the same situation.
- Commits are not compared. If new commits land on a branch and all of the above stay the same, the refusal still counts as confirmed, and if the code changed the line adds "확인한 뒤 코드가 바뀌었습니다" (the code has changed since this was confirmed) with the branch name. `commits` is used only for this. The reason for the refusal (the response body) is not compared, so when you see that line, check that the reason still holds. It does not appear when only JSON files (rules, connection file, inputs) in the `mergeguard/` folder at the top of the repository changed, so adding the confirmation to the target branch does not trigger it. If the commit from the time of confirmation cannot be found (a shallow clone, a force push), there is no way to tell, so it appears.
- A 404 or 5xx, an unfinished check, and a request covered by a `succeeds` rule cannot be confirmed as expected. The entry is not used for the verdict, so approving only this does not make a check possible.

Requirements the seven kinds used for the verdict cannot express cannot be judged yet. These cannot be written today:

- Computed values: a ratio, an amount taken from a rate table, the number of days between two dates, and anything else that needs values multiplied, divided or looked up
- Filtering rows by a value in another table: "orders of active members only", where the condition lives in a different table (`where` reads fields of the same row only)
- References between rows of one table: parent and child items, the order of neighbouring rows
- Change over time: comparing a value before and after a request
- "Or" between conditions

## 5. Check before merging

There are three ways to check. On each, it is the runner that really runs the four versions and gives the verdict, and one run usually takes one to three minutes.

### With Claude Code

```text
/mergeguard:check feature/coupon feature/point
```

1. Claude reads the two changes and proposes inputs to test.
2. It runs the four versions and explains the result and the cause.
3. If a fix is proposed, read the diff and decide. Adopt it in a terminal you opened yourself.

   ```bash
   mergeguard approve <analysis ID> <proposal ID>
   ```

4. Adopting creates a new `mergeguard/fix-…` branch. Tell Claude you adopted it and it verifies again with the same input. Existing branches are not changed. Merging and pushing are yours to do.

For other tools that use MCP, such as Cursor, VS Code (Copilot), Gemini CLI and Codex, see [Using MergeGuard from other AI tools](MCP-CLIENTS.md) (Korean).

### On the screen (works without AI)

1. On "병합 전 점검" (Check before merge), pick two branches.
2. Press "시험 상황 자동으로 만들기" (Build test situations automatically). The server reads the two branches' changes and the input format and first builds situations where both touch the same subject and where values meet at a boundary. Each situation is named after what was lined up, for example `stock = orders[0].qty + 1 (7)`. No AI is used, and the screen says so. A situation that changes a single value also moves any other value whose order relative to it would flip (raising only the quantity above the stock makes the app refuse the order, and then nothing is tested). When you press the button again after checking, situations this project has already checked are left out, and so is any size order (for example `stock < qty`) seen only in situations where every version refused the requests. The description at the top says what was left out. Only the order between integers is considered, so situations refused for another reason can still appear.
3. Read the situations and run them. Press "이 상황으로 점검" (Check this situation) on each, or hand them all over at once with "아직 점검하지 않은 상황 N개 모두 점검" (Check all N situations not yet checked). They then run one after another, and a table on the same screen collects the result of each (violation, no problem, in progress).

A check uses approved rules only. If rule candidates were still waiting for approval when it started, the result screen says how many and which ones. Read and approve them, then check again: other problems may show up.

This path cannot read what the code means, so it gives no explanation of the cause and no fix. If you connected an AI (see "Connecting an AI" below), "연결한 AI에게 맡기기" (Hand it to the connected AI) appears on the same screen.

### In a terminal

The server must be running. Without an input, the example input of the connection file is used.

```bash
mergeguard check my-shop feature/coupon feature/point --input case.json
```

The exit code gives the result, so you can use it in scripts.

| Exit code | Meaning |
|---|---|
| 0 | No problem |
| 1 | Rule violation |
| 2 | Git conflict |
| 3 | Inconclusive, or could not start |

Even with exit code 0, the screen and the terminal do not say "문제 없음" (no problem) in two cases. The verdict and the exit code stay the same.

- "규칙 위반 없음, 확인 필요" (no rule broken, needs a look): the team's tests failed only in the merged result, or a request that worked on a branch did not succeed in the merged result.
- "시험이 되지 않음" (nothing was tested): almost every request was refused (an order for more than the stock is refused, and so is every later request that names that order). No rule could have been broken, so this does not mean the merge is safe. Check again with an input whose requests succeed. In the check history these two show in a different colour from "문제 없음".

For the example projects (notice, booking), `mergeguard check notice-lab feature/department feature/keyword` without `--input` uses the public example input from the screen.

If you stop it with Ctrl+C, the check is cancelled too, and the app, containers and temporary folders it started are removed.

One check can also run several inputs (up to 20). Repeat `--input`, give a folder with `--inputs` (every `.json` in it), or run every situation saved in the project with `--saved`.

```bash
mergeguard check my-shop feature/coupon feature/point --inputs cases/
mergeguard check my-shop feature/coupon feature/point --saved
```

Each input gets one result line and the overall result comes last. The exit code follows the overall result: 0 if every input passes, 1 if any input violates a rule, 2 on a Git conflict, 3 if any input could not be judged (inconclusive, failed or cancelled). If any input is malformed, the check says which input and what is wrong, and starts nothing. Each input is judged the same way as in a single-input check. All inputs run on the commits the branches had when the check was accepted, and each commit is built once.

On the screen, put inputs into "입력 여러 개로 한 번에 점검" (Check several inputs at once) on the check screen. To save a situation, press "이 입력을 늘 돌릴 상황으로 저장" (Save this input as a situation to always run) on the result screen or "지금 고른 입력 저장" (Save the chosen input) on the check screen. A saved situation is only an input; the approved rules still decide what a violation is.

If a violation came out and you made a fixed branch, run it together with the same input. Exit code 0 if every violation is gone, 1 if any remains or a new one appears.

```bash
mergeguard check my-shop feature/coupon feature/point --input case.json --fixed fix/coupon-point
```

## Connecting an AI (optional)

Every step above can be finished without AI. Once connected, an AI drafts the connection file, rule candidates and test inputs for you. Each path from the very beginning (creating a key through disconnecting) is in [AI-SETUP.md](AI-SETUP.md); this section only has what you need to choose.

Open "연결" at the top of the screen. From the top it shows these, in this order.

| Path | When | What you do |
|---|---|---|
| 무료 모델 설치하고 연결 (Install the free model and connect) | You have no AI | One button. No account or key, and your changes do not leave this computer |
| Claude Code로 쓰기 (Use with Claude Code) | You use or can use Claude Code | It checks whether Claude Code is on this computer and shows the steps (or the install and login steps if not). MergeGuard never takes or uses your Claude login |
| OpenRouter 계정으로 로그인 (Log in with an OpenRouter account) | You have an OpenRouter account | Press "로그인해서 연결" (Log in and connect); you go through the login page and come back |
| 고급: API 키로 직접 연결 (Advanced: connect with an API key) | You have an Anthropic (Claude), OpenAI or Gemini key, or use another address that accepts the OpenAI format | Expand it and enter the key |

What changes after connecting:

- "연결한 AI에게 맡기기" appears on "병합 전 점검". Pressing it sends the input format, the approved rules and the two branches' changes to that service, and the charge goes to your account there. With the free model on this computer nothing leaves it.
- Inputs made by the AI are validated and attached as proposals. Wrong ones are shown with the reason and are not run.
- The key is stored only in this computer's data folder (`ai.json`, readable by the owner only) and is never shown on the screen again.
- If another AI is already connected, you are asked before switching. Switching deletes the existing connection and its saved key. Switching between free models on this computer deletes no key, so it does not ask.

### Using the free model

1. Press "무료 모델 설치하고 연결" on "연결".
2. On a computer without Ollama, the installed copy downloads the Ollama release file (about 1.8 GB on Windows, 0.2 GB on macOS, 1.8 GB on Linux) into `data/ollama` in the work folder, unpacks it, and starts it listening only on an address inside this computer. It is not installed system-wide, and the file is used only if its version and sha256 match what is written in the code.
3. The model `qwen2.5-coder:1.5b` (986 MB, Apache 2.0 license) is downloaded and connected.

- Linux needs `zstd` to unpack (`sudo apt install zstd` and the like; without it the connection screen shows this command, and after installing it, pressing "다시 확인" (Check again) brings the button back). On Linux without zstd, or when started from the source folder, install and start [Ollama](https://ollama.com/download) yourself and then press the button.
- Under "받을 모델" (Model to download) on the connection screen you can choose the larger `qwen2.5-coder:7b` (about 4.7 GB, Apache 2.0 license).
- To use some other model you download yourself, set its name in `MERGEGUARD_LOCAL_MODEL` when starting the server. Checking the license is up to you.
- An AI request waits five minutes by default. To wait longer, set a duration in `MERGEGUARD_AI_TIMEOUT` (for example `20m`, `90s`) or start with `mergeguard start --mergeguard.ai-timeout=20m`. Always give a unit (ms, s, m, h) and a value between one second and two hours. Otherwise the server does not start and says why.
- Even after you stop waiting, the model on this computer (Ollama) finishes computing that request, so it may be busy for a while.

### Limits of the free model, and what was measured

It is a small model and its proposals are clumsy. **Do not trust its explanations; decide whether to run by looking at the input values only.** If you need proper proposals, connect a large service or use Claude Code.

| Model | Size and license | What was measured |
|---|---|---|
| `qwen2.5-coder:1.5b` (default) | 986 MB, Apache 2.0 | Five runs on the same example gave 0 to 2 proposals in a usable format per run, and never an input where the two changes collide. Explanations came out in English and made up content not in the changes. It uses about 1.2 GB of memory while running (value shown by Ollama; one measurement on Linux without a GPU) |
| `qwen2.5-coder:3b` | 1.9 GB, non-commercial research (Qwen Research License) | Better at the format but likewise produced no colliding input and was about twice as slow. Not downloaded by default because of its license |
| `qwen2.5-coder:7b` | about 4.7 GB, Apache 2.0 | Slower than the small model: on Linux without a graphics card one request took more than five minutes |

## Private repositories: GitHub login

Not needed for public repositories, or if this computer's git is already logged in.

1. Press the GitHub login on "연결".
2. Enter the code shown on the screen at github.com/login/device and allow it.
3. When you return to the screen, the login is done.

The token is stored only on this computer and is used only to fetch and refresh repositories.

### Check every PR automatically

Once you have come this far, the same connection file and approved rules can check every PR in GitHub Actions. The command below writes `mergeguard/adapter.json`, `mergeguard/rules.json` (approved rules only) and `.github/workflows/mergeguard.yml` into the repository folder. You commit and push yourself. On the screen, "CI용 파일 받기" (Get files for CI) on the project page gives the same files. Details are in [GITHUB-ACTION.en.md](GITHUB-ACTION.en.md).

```bash
mergeguard export my-shop --workflow
```

## Try it with an example first

```bash
lab/build-shop-lab.sh ../MergeGuard-lab/shop-lab
```

```bash
server/bin/mergeguard register shop-lab ../MergeGuard-lab/shop-lab --adapter lab/shop-lab-src/mergeguard/adapter.json --example
```

With `--example` it appears under "예제로 써 보기" on the screen. Without it, it appears among your own repositories.

It is a small shop where the coupon and points features each pass their own tests, but together they can make the amount to pay negative.

Both commands work while the server is running. The server re-reads the project list on every request, so it shows up without a restart. Registration remembers the repository's absolute path. If you moved the MergeGuard folder, or fetched it on another computer, and the screen shows "사용할 수 없음" (unavailable), run the `register` above again (if the repository is no longer at the old path, the path is replaced with the new one).

## What AI and people each do

| What AI does | What the machine verifies | What a person does |
|---|---|---|
| Summarize the changes and where they meet | That quoted code exists in that commit | |
| Propose inputs | Schema, duplicates, the run and the verdict | Adopt, edit or reject |
| Explain the cause | That observed counts equal the record | |
| Propose a fix | Re-verification with the same input | Review the diff and adopt |
| Draft rules | Table and field format | Approve that it matches the requirement |

AI acts inside the Claude Code you opened, or the server calls the service you connected on "연결" only when you press "연결한 AI에게 맡기기". Without a connection the server calls no model. "시험 상황 자동으로 만들기" builds inputs by a fixed method, not with AI. Either way the runner does the running and the judging, and a person decides whether to run.

## Limits to know

- A result with no violation means there was no problem for the inputs that were tried. It does not guarantee safety.
- The build (Gradle, Maven) runs directly on this computer. Register only repositories you trust. AI fixes can change only files under `src/main` and `src/test`, but test code runs during the build, so read the diff before adopting.
- The server listens only on this computer and has no login. Other programs on the same computer can call the decision API. The plugin has no decision tool, but that is not an enforcement mechanism.
- Only one run executes at a time.

## When you are stuck

When an error occurs, the screen shows a one-line cause and "해결 방법 보기" (How to fix) right there. It takes you to that error's guide: why it happened, what to do, and a shortcut button. All error guides are collected under "오류가 났을 때 할 일" (What to do about an error) on the "도움말" (Help) screen (`#/help`), which also explains the concepts and answers common questions, and the terminal commands print the same guide under an error. The getting-started steps are at `#/start`. The table below collects what you often meet when using Claude Code and the connection file.

| What you see | What to do |
|---|---|
| Claude cannot find the mergeguard tools | Start the server and reconnect from `/mcp` |
| The project shows "사용할 수 없음" (unavailable) | Check the registered path with `server/bin/mergeguard doctor <id>`. Create the repository or run `register` again. No server restart is needed |
| `NO_APPROVED_RULES` | Approve a rule in section 4 |
| `BRANCH_MOVED` | Commits were added after the analysis. Run `/mergeguard:check` anew |
| `BUILD_FAILED` | Look at build.log on the run screen. See whether `./gradlew bootJar test` (`mvn package` for Maven) works in the repository. Try a single branch first with `mergeguard try` |
| 400, 409 and so on in the connection test | The "앱의 답" (the app's answer) line shows the start of the body the app returned, with secrets replaced by `***`. If the order is wrong, such as an order sent before its product, reorder `steps` |
| 404 or 5xx in the connection test | Match the addresses and bodies in `steps` to that branch's controllers. Put `feature` on requests for features that branch does not have |
| The "기능 구분" (feature detection) check says it needs attention | The path in `features[].whenFile` exists on no branch, or the text in `whenText` is in that file on no branch. Check for a typo |
| A request is refused (403 and so on) only in the merged result | The merge may have caused it, and listing the code in `accept` hides it. If the request must succeed, approve a `succeeds` rule and check again. If the refusal is expected, confirm it with a reason on the result screen (section 4) |
| `REFUSED_AFTER_MERGE` | The verdict is held back for the reason above. It is not a problem with the check environment. The refused request and its response are in the parentheses. Without parentheses, the refusal kept the run from finishing, so it cannot be confirmed as expected |
| A 404 because the address exists only in some versions | 404 cannot go in `accept`. Put `feature` on that step and tell the versions apart in `features` (with `whenText` if there is no new file) |
| An unknown Docker image is pulled during the connection test | The repository's own tests pulled it (Testcontainers and the like). `"runTests": false` in the connection file skips the tests |
| A request or observation gets 401 or 403 | Look at `save` and `headers` of the login step. Make sure the login step was not skipped in that version |
| A message that a service image is missing | Run `docker pull <image>` yourself |
| A notice that every version refused a request the same way | The input itself makes the app refuse the request (an order for more than the stock, for example). The verdict is unchanged. To see what happens when the request succeeds, check again with values that are not refused |
| `ENVIRONMENT_ERROR` with "버전마다 답이 달랐다" (the versions answered differently) | Only one branch refused the request, or the response codes differ. Look at the response per version in the reason. Use a `succeeds` rule if the request must succeed, or `accept` if it may be refused |
| `ENVIRONMENT_ERROR`, `TIMEOUT` | Look at app.log. If a database was started alongside, also look at service-<name>.log on the run screen. If the message says the feature list differs from what was expected, look at `features`. Check that the app is not looking for an outside database or network |
| `TEXT_CONFLICT` | It is a Git conflict. Resolve the conflict first, then test |
