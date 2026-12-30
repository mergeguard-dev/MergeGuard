# Privacy and data

[한국어](PRIVACY.md)

MergeGuard is a program that runs on your computer. Its makers run no server, and MergeGuard does not send them your code, your check results or your usage. It collects no usage statistics.

## What stays on this computer

- Copies of the repositories you register, check records, connection files and rules are kept in the work folder (`~/.mergeguard` by default).
- The key of the AI you connect and the GitHub sign-in token are kept only in files on this computer. They are not written to responses, records or logs.
- If you sign in to GitHub, your account name is kept in the same file as the token.
- The screen language, the light or dark setting, and whether you have seen the guide are saved in the browser.
- To delete everything, delete the work folder and the install folder. The permission you gave on GitHub is withdrawn separately (see "GitHub sign-in" below).

## What leaves this computer

Only what you turn on or press goes out.

| When | Where | What |
|---|---|---|
| You load a repository by its GitHub address | GitHub | The request to fetch that repository, with your token if you are signed in |
| You sign in to GitHub on the Connect screen | GitHub | The OAuth sign-in and a request for your account name. The permission is described under "GitHub sign-in" below |
| You connect an outside AI and press an AI feature | The service you chose (OpenRouter, Anthropic, OpenAI, Gemini, or an address you entered) | Code from the repository. What and how much is listed under "What goes to an outside AI" below. That service's privacy policy applies |
| You download the free model | Ollama and the hosts that serve the model files | The download requests. The model runs on this computer and your code does not leave it |
| You install MergeGuard | GitHub Releases and the Eclipse Temurin distribution host | The download requests |
| You run the first check (with Docker isolation) | Docker Hub | The request for the image that runs the app (`eclipse-temurin:21-jre` by default, pinned to one build by digest). Nothing is downloaded if that build is already on this computer. MergeGuard does not download the images listed under `services` in the connection file (a database, for example); you fetch those yourself with `docker pull` |
| The app being checked is built | Wherever that repository's build settings point (the Gradle distribution host, repositories such as Maven Central) | Requests by that repository's Gradle Wrapper or Maven for Gradle itself and for dependencies. That repository's build files, not MergeGuard, decide what is downloaded and from where. The build runs on this computer |

## GitHub sign-in

You need it only to load private repositories.

- GitHub OAuth apps have no read-only permission for private repositories, so MergeGuard asks for `repo`. **That permission allows reading and writing the repositories the signed-in account can access.** MergeGuard uses the token only to clone and refresh repositories and to read your account name. It writes nothing to your repositories.
- The token is not sent to MergeGuard's makers.
- **Signing out deletes only the token on this computer.** The permission you gave on GitHub remains. To withdraw it, revoke MergeGuard on GitHub under Settings > Applications > Authorized OAuth Apps.

## What goes to an outside AI

This applies when you connect an outside AI. With the free model that runs on this computer, nothing goes out.

| What you press | What is sent |
|---|---|
| Saving a connection, "연결 시험" (Test connection) | One short test message. No code is sent |
| "연결한 AI에게 맡기기" (Let the connected AI suggest situations to test) | The names of the two branches and their full changes (diffs), the input format and an example, and the approved rules. The changes can be up to 300,000 characters; if they are longer, nothing is sent and you are told |
| "AI에게 준비 맡기기" (Let AI prepare) | The source files the two branches changed, controllers and the classes they use, configuration files, build files, file names, and the condition you typed in. The source is up to about 150,000 characters. If the trial run fails, the previous draft and the trial output are also sent so the AI can fix it. One press makes up to 4 calls |
| "AI에게 원인 묻기" (Ask the AI for the cause; on the result screen of a check that found a rule violation) | The names of the two branches and their full changes (diffs), the approved rules, the input used for that check, the violation, and the records of the four versions (BASE, A, B and the merged result). The records are the table rows the app returned in that check. The changes can be up to 300,000 characters; if they are longer, nothing is sent and you are told. The records are up to 15,000 characters per version; the rest is not sent. One press makes up to 2 calls |
| "AI에게 수정안 받기" (Get a fix from the AI; on the result screen after a cause explanation) | Everything "Ask the AI for the cause" sends, plus the full merged content of the source files the two branches changed (under src/main and src/test) and the cause explanation received earlier. A file can be up to 20,000 characters and all files together up to 80,000; larger files are not sent. One press makes up to 2 calls |
| "이 문장으로 AI에게 초안 맡기기" (Let the AI draft a rule from this sentence; on the rule form) | The sentence you typed, the request names and addresses in the connection file, the names of the observed tables, the feature names, the input format, and the field names seen in the last connection trial (or, if there is none, in the last check). Source code and table values are not sent. One press makes up to 2 calls |

**Values that look like secrets are hidden before sending, but not every secret can be found.** In the code, changes, configuration, trial output and records listed above, these values are replaced with placeholders such as `[MASKED-1]`:

- Values written where the name looks like a password, token or key (`password`, `secret`, `token`, `api-key` and so on), in source code, configuration files, build files and comments
- Values recognisable by their shape, such as private keys, keys from GitHub, AWS, Google, Slack, Stripe and others, and JWTs, and passwords inside addresses (`scheme://user:password@host`)

If the AI writes a placeholder in a request body, a test input or the code of a suggested fix, it is turned back into the original value and saved on this computer. Values found only in configuration files are not put into the connection file or test inputs. Notes, reasons and rules keep the placeholder. A placeholder written in the evidence of a cause explanation is turned back only to look it up in the repository and the records on this computer; the saved text keeps the placeholder.

A secret that neither its name nor its shape gives away can still go out. Examples are a password written without a name, as in `new Account("admin", "1234")`, a key in a format of your own, or data such as customer details. In the records, only the values of fields whose name looks like a password and keys recognisable by their shape are hidden, so if you put a real person's details into the input of a check, they go out as they are. In the condition you type in, branch names, file names, and the names and addresses in the connection file, only keys recognisable by their shape are hidden. It is safer not to use an outside AI on a repository that contains secrets. If the code belongs to your company or to someone else, first check that you may send it to an outside AI.

## Claude Code plugin

The plugin connects only to the MergeGuard server on this computer (`http://127.0.0.1:8080/mcp`; change the address with `MERGEGUARD_URL`). Values that look like secrets are hidden in the code and results its tools return, in the same way as above. If Claude Code reads files in the repository with its own tools, MergeGuard cannot hide anything in them. The code and results Claude Code reads become part of your conversation with Claude Code, and from there the policies of Claude Code (Anthropic) apply. MergeGuard does not ask for or use your Claude login.

## GitHub Action

The Action runs only inside the GitHub Actions runner of that workflow. The result stays in that run's summary and, if turned on, in a comment on that PR.

## Demo site

The [demo site](https://mergeguard-dev.github.io/MergeGuard/) is a static site on GitHub Pages. MergeGuard has put no visitor statistics or tracking code in it. GitHub, which serves the site, may keep access logs (such as IP addresses) under its own privacy policy.

## Contact

[GitHub Issues](https://github.com/mergeguard-dev/MergeGuard/issues)
