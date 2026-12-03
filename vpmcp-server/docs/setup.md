# Setup (Windows)

1. Copy the Open API jar of **your** VP version into the project (not committed):
   ```powershell
   New-Item -ItemType Directory -Force lib
   Copy-Item "C:\Program Files\Visual Paradigm 18.1\lib\openapi.jar" lib\
   ```
2. Build (downloads Maven on first run; runs unit tests):
   ```powershell
   .\mvnw.cmd clean package
   ```
3. Close Visual Paradigm (the running VP locks the plugin jar), then install the whole plugin folder:
   ```powershell
   Copy-Item -Recurse -Force target\plugins\vpmcp.server "$env:APPDATA\VisualParadigm\plugins\"
   ```
   Back up an existing `vpmcp.server` folder first if you have custom `mcp.properties` in it.
4. Start VP and open a project. `Tools → MCP Server` should say `running on port 8899`.
5. Register with Claude Code once, for all projects:
   ```powershell
   claude mcp add --transport http --scope user visual-paradigm http://127.0.0.1:8899/mcp
   claude mcp list
   ```
6. Port: create `mcp.properties` next to `plugin.xml` with `port=8910` if 8899 is taken, and re-register Claude Code with the new URL.

**Restart rules:** a new plugin build needs a VP restart. Switching projects does not.
