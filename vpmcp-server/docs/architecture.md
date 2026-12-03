# Architecture

```
Claude Code ──MCP over HTTP (127.0.0.1:8899/mcp)──▶ vpmcp plugin inside Visual Paradigm
                                                     │
   core/   McpServer, McpProtocolHandler, JsonRpc    │  protocol only, no VP types
           McpTool, SimpleTool, ToolHandler, Params  │
   tools/  GetDiagramByUrlTool, UmlTools             │  tool names, schemas, descriptions
   vp/     EdtToolInvoker                            │  every call runs on the Swing EDT
           DiagramExtractor, DiagramLocator, ...     │  read path (upstream)
           UmlWriter                                 │  write path (new)
                                                     ▼
                                   Visual Paradigm Open API (openapi.jar, VP 18.1)
```

* **Protocol layer** (`vpmcp.core`) knows nothing about Visual Paradigm; `Params` validates tool arguments and is unit tested.
* **Tool layer** (`vpmcp.tools.UmlTools`) declares each tool's name, description and JSON Schema and forwards to `UmlWriter`. Write tools are wrapped by `UmlWriter.transactional`.
* **VP layer** (`vpmcp.vp.UmlWriter`) does the model work:
  * Model elements come from `IModelElementFactory` (`createClass`, `createActor`, `createUseCase`, `createAssociation`, …). Shapes and connectors come from `DiagramManager.createDiagramElement(diagram, model)` and `createConnector(diagram, relationship, fromView, toView, null)`, so every shape is a view of a real model element.
  * Attributes and operations are created with `IClass.createAttribute()` / `createOperation()`.
  * Each write tool runs inside `IProject.startProjectTransaction()` … `endTransaction()`. The Open API has no rollback, so arguments are validated before the first change.
  * Existing elements with the same type and name are reused (`reuse_existing`, default true); an identical relationship already on the diagram is returned instead of duplicated.
  * No tool deletes anything.
* **Threading**: `EdtToolInvoker` marshals every tool call onto the Swing event dispatch thread with `invokeAndWait`.

## Visual Paradigm quirks found during testing (VP 18.1)

* `IGeneralization.setFrom` is the **general** (parent) end; `IExtend.setFrom` is the **base** use case. `add_generalization` and `add_extend` swap their arguments so callers keep UML's child→parent / extension→base meaning.
* Moving a shape with `setBounds` leaves connectors at their old points; `set_element_bounds` therefore redraws attached connectors centre to centre.
