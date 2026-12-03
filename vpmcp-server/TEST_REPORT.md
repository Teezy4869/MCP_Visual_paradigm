# Test Report — 2026-11-29

Environment: Visual Paradigm Enterprise 18.1 build 20261101 (evaluation), JRE 11.0.16.1, Claude Code 2.1.319, Windows 11.
All write tests ran against a dedicated project **Test_mcp**; the user's coursework project was only read.

* **Endpoint:** `http://127.0.0.1:8899/mcp` (loopback only)
* **Plugin dir:** `%APPDATA%\VisualParadigm\plugins\vpmcp.server`
* **Build:** `.\mvnw.cmd clean package` — BUILD SUCCESS, 7/7 unit tests pass (`ParamsTest`)
* **Claude Code:** `visual-paradigm` registered at user scope; `claude mcp list` → `√ Connected`
* Tests were driven by JSON-RPC `tools/call` over HTTP (same endpoint Claude Code uses) and checked by read-back through the API plus a screenshot of the VP window for arrow directions.

## Checklist

| Check | Result | Evidence |
|---|---|---|
| Visual Paradigm plugin loaded | PASS | `vpmcp.log`: "MCP server listening on http://127.0.0.1:8899/mcp"; `Tools → MCP Server Status` shows RUNNING |
| MCP HTTP endpoint available | PASS | HTTP 200 |
| MCP tools/list responds | PASS | 19 tools |
| Claude Code discovers server | PASS | `claude mcp list` → Connected |
| Claude Code discovers MCP tools | NOT TESTED | needs a new Claude Code session (`/mcp`); this session's tool list was fixed at start |
| Read existing diagram | PASS | `list_diagrams` on PTTKHT_Final → 21 diagrams |
| Create native Class Diagram | PASS | `MCP_Connection_Test_ClassDiagram`, visible and editable in VP |
| Add class and attributes | PASS | `Customer` `-customerId : String`, `+updateProfile() : void` rendered in VP |
| Add relationship (association) | PASS | `places` Customer 1 — * Order |
| Generalization direction | PASS (after fix) | Admin ─▷ Customer, triangle on parent. First build was reversed; fixed. |
| Create native Use Case Diagram | PASS | actor + Register/Login/Place Order + associations |
| Include | PASS | Place Order ⇢ Login |
| Extend direction | PASS (after fix) | Track Order ⇢ Place Order, extension point on base. First build was reversed; fixed. |
| Invalid relationship rejected | PASS | include from Actor → error, nothing created |
| Duplicate avoided | PASS | second `add_class Customer` → `already_on_diagram`, unchanged |
| Invalid diagram id | PASS | actionable error |
| Modify diagram positions | PASS (after fix) | `set_element_bounds` moved Order; connector follows after fix |
| Set style (fill) | PASS | VipCustomer filled #FFE699 |
| Rename diagram | PASS | navigator shows new name |
| auto_layout | PARTIAL | layout applied only when the diagram was opened in VP. Build now opens the diagram first — **NOT TESTED** in VP. |
| Read back diagram structure | PASS | `get_diagram_structure` matches the screen |
| validate_diagram | PASS | `valid: true` on both test diagrams |
| Undo (Ctrl+Z) groups one tool call | NOT TESTED | |
| Dependency, add_attribute, add_operation (standalone), foreground colour | NOT TESTED | code compiles against 18.1 API |

## Capability summary

* **Read-only connectivity:** working.
* **Native UML creation:** working for Class and Use Case diagrams (real model elements, shapes and connectors).
* **Native UML editing:** move/resize, fill colour, rename working; layout needs re-test.
* **Under development / not supported:** Sequence and Activity diagrams, delete, packages, rollback.

## Known leftovers in Test_mcp

The VipCustomer generalization and Apply Voucher extend were created by the first build and point the wrong way. Delete them by hand if wanted (no delete tool by design).

## Manual steps after installing a new build

Close VP → copy `vpmcp.jar` → start VP → open a project. Claude Code picks the server up in new sessions (or via `/mcp` reconnect).
