# Environment Report

Collected 2026-11-29 on the target machine with PowerShell. No credentials or licence data are included.

| Item | Detected |
|---|---|
| OS | Windows 11 Pro 10.0.22621 |
| JDK used to build | OpenJDK 21.0.13 (Microsoft build) |
| `JAVA_HOME` | `C:\Program Files\Android\Android Studio\jbr` |
| Maven | Not on PATH — the bundled wrapper `mvnw.cmd` downloads Maven itself |
| Git | 2.55.0.windows.3 |
| Claude Code | 2.1.319 |
| Visual Paradigm install | `C:\Program Files\Visual Paradigm 18.1` |
| Visual Paradigm version | 18.1 |
| Edition | Enterprise (Evaluation Copy) — from `product_edition.properties` and window title |
| VP bundled JRE | 11.0.16.1 (`jre\release`) |
| Open API jar | `C:\Program Files\Visual Paradigm 18.1\lib\openapi.jar` (2,497,847 bytes, 2026-10-29) |
| Plugin directory | `%APPDATA%\VisualParadigm\plugins\` — did not exist before; created for this install |
| Existing plugins | None |
| Port 8899 | Free at discovery time |
| VP running at discovery | Yes (PID 18684) |
| Project open at discovery | a local course project (21 diagrams, connected to a Teamwork Cloud repository) |
| Claude Code MCP servers before | claude.ai Docs/Google Docs/Google Drive, plugin context7, plugin firebase — no `visual-paradigm` entry |

## Compatibility notes

1. **VP version mismatch.** The upstream VisualParadigmMcp targets VP 17.0; this machine has 18.1. Checked by compiling against the local 18.1 `openapi.jar`: the original code and all new code compile without changes. Compile success proves the method signatures exist in 18.1; runtime behaviour is only proven by the integration tests in `TEST_REPORT.md`.
2. **Java.** The plugin emits Java 11 bytecode (`maven.compiler.release=11`), which matches VP's bundled JRE 11.0.16.
3. **Plugin directory.** VP 18.1 is installed under `Program Files` (not writable — `vp.log` records "Cannot write to folder ... Access is denied"), so the plugin is installed under `%APPDATA%\VisualParadigm\plugins`, as upstream recommends.
4. **Long paths.** Cloning into the session folder failed with "Filename too long"; cloned with `git -c core.longpaths=true` and set `core.longpaths=true` in the repo.
5. **The open project is real coursework on a Teamwork server.** All write tests must use a separate test project, never `finaloffinal.vpp`.
6. **Evaluation licence.** VP is an evaluation copy. Whether plugins load under the evaluation licence is confirmed (or not) by the plugin log after restart; when the evaluation expires, VP and the plugin stop working.
