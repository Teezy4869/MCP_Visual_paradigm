# Supported tools

Diagram arguments accept a bare diagram id or a `Project.vpp://diagram/<id>` address. Element arguments accept a **view id** (shape on the diagram) or the **model id** of an element shown on that diagram. Every result returns the relevant view and model ids.

| Tool | Kind | Notes |
|---|---|---|
| `get_diagram_by_url` | read | Upstream. Full graph with formatting; `detail: full` dumps every property. |
| `list_diagrams` | read | All diagrams: id, name, type, element count, vpp_url. |
| `get_diagram_structure` | read | Compact: shapes → model (id, type, name, bounds, attributes, operations); connectors → linked models and multiplicities. |
| `validate_diagram` | read | Errors: connector/relationship mismatch, missing ends, include/extend not between use cases, generalization across types. Warnings: views without model, unnamed or duplicate-named elements, unconnected actors/use cases on use case diagrams. |
| `create_diagram` | write | `type`: `class` \| `use_case`. Refuses a duplicate name of the same type. Opens the diagram. |
| `rename_diagram` | write | |
| `add_actor`, `add_use_case` | write | `position {x,y}`, optional `size`; reuses an existing element of the same name unless `reuse_existing: false`. |
| `add_class` | write | Optional `attributes[{name,type,visibility}]` (default private) and `operations[{name,return_type,visibility,parameters[{name,type}]}]` (default public). If the class is already on the diagram nothing is changed. |
| `add_attribute`, `add_operation` | write | `class_id` = class model id or exact name. |
| `add_association` | write | `from_multiplicity`, `to_multiplicity`, `aggregation` (`shared`/`composite`, diamond on `from`). |
| `add_generalization` | write | `from` = child, `to` = parent. Read-backs show VP's order (from_model = parent). |
| `add_dependency` | write | `from` = client, `to` = supplier. |
| `add_include` | write | `from` = base, `to` = included use case. |
| `add_extend` | write | `from` = extension, `to` = base. Read-backs show VP's order (from_model = base). VP auto-adds an extension point to the base. |
| `set_element_bounds` | write | Omitted values unchanged; attached connectors are redrawn. |
| `set_element_style` | write | `fill_color`, `foreground_color` as `#RRGGBB`. |
| `auto_layout` | write | `auto`, `hierarchic`, `orthogonal`, `organic`, `tree`, `circular`. Moves every shape. |

Not supported yet: Sequence and Activity diagrams, deleting anything, packages/namespaces (new elements go to the project root), rollback of a partially applied call.
