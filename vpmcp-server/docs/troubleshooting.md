# Troubleshooting

The upstream table in `README.md` still applies (missing menu entry, `BindException`, 403 on non-localhost `Origin`, "No project is currently open"). Additions found on this machine:

| Symptom | Cause and fix |
|---|---|
| `git clone` fails with "Filename too long" | Windows path limit. Clone with `git -c core.longpaths=true clone …` or into a short path. |
| Copying `vpmcp.jar` fails / old tools still listed | VP is running and holds the old jar. Close VP, copy, start VP. |
| Starting VP a second time shows "Workspace in use" | A second VP instance was launched. Click OK, then **Cancel** in Workspace Launcher; the first instance is unaffected. |
| Generalization / extend arrow points the wrong way | You are running a build from before the direction fix. Rebuild and reinstall. |
| Connector stays where a shape used to be | Shape was moved by something other than `set_element_bounds`, or by a build before the reroute fix. Moving the shape once in VP redraws it. |
| `claude mcp list` shows visual-paradigm as failed | VP not running or no project open. Start VP first, then Claude Code (or run `/mcp` to reconnect). |
| Tool returns `isError` with a message | The message is meant to be acted on (unknown id, element not on diagram, wrong element types). Nothing was changed when validation fails. |
