package vpmcp.vp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.vp.plugin.ApplicationManager;
import com.vp.plugin.DiagramManager;
import com.vp.plugin.diagram.IConnectorUIModel;
import com.vp.plugin.diagram.IDiagramElement;
import com.vp.plugin.diagram.IDiagramTypeConstants;
import com.vp.plugin.diagram.IDiagramUIModel;
import com.vp.plugin.diagram.IShapeUIModel;
import com.vp.plugin.diagram.format.IFillColor;
import com.vp.plugin.model.IAssociation;
import com.vp.plugin.model.IAssociationEnd;
import com.vp.plugin.model.IAttribute;
import com.vp.plugin.model.IClass;
import com.vp.plugin.model.IDBColumn;
import com.vp.plugin.model.IDBTable;
import com.vp.plugin.model.IEnumerationLiteral;
import com.vp.plugin.model.IModelElement;
import com.vp.plugin.model.IOperation;
import com.vp.plugin.model.IParameter;
import com.vp.plugin.model.IProject;
import com.vp.plugin.model.IProjectTransaction;
import com.vp.plugin.model.IRelationship;
import com.vp.plugin.model.factory.IModelElementFactory;
import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import vpmcp.core.McpToolException;
import vpmcp.core.Params;
import vpmcp.core.ToolHandler;

/**
 * Creates and edits native UML model elements and their diagram views through the Visual
 * Paradigm Open API. Every model element gets a real model object; shapes and connectors are
 * views of those objects, never free-standing drawings. Nothing here deletes anything.
 */
public final class UmlWriter {

    private static final String[] VISIBILITIES = {"public", "private", "protected", "package"};
    private static final Set<String> NODE_TYPES = new HashSet<>(java.util.Arrays.asList(IModelElementFactory.MODEL_TYPE_CLASS, IModelElementFactory.MODEL_TYPE_ACTOR, IModelElementFactory.MODEL_TYPE_USE_CASE));

    private final IProject project;
    private final DiagramManager diagramManager;
    private final IModelElementFactory factory = IModelElementFactory.instance();

    private UmlWriter(IProject project) {
        this.project = project;
        this.diagramManager = ApplicationManager.instance().getDiagramManager();
    }

    public static UmlWriter forOpenProject() throws McpToolException {
        return new UmlWriter(DiagramLocator.requireOpenProject());
    }

    /** Groups all changes of one tool call into a single project transaction. */
    public static ToolHandler transactional(ToolHandler handler) {
        return params -> {
            IProject project = DiagramLocator.requireOpenProject();
            IProjectTransaction transaction = project.startProjectTransaction();
            try {
                return handler.handle(params);
            } finally {
                if (transaction != null) {
                    transaction.endTransaction();
                }
            }
        };
    }

    // ---------------------------------------------------------------- reading

    public JsonObject listDiagrams() {
        JsonArray diagrams = new JsonArray();
        for (IDiagramUIModel diagram : project.toDiagramArray()) {
            JsonObject json = new JsonObject();
            json.addProperty("id", diagram.getId());
            json.addProperty("name", diagram.getName());
            json.addProperty("type", diagram.getType());
            json.addProperty("element_count", diagram.diagramElementCount());
            json.addProperty("vpp_url", project.getName() + ".vpp://diagram/" + diagram.getId());
            diagrams.add(json);
        }
        JsonObject result = new JsonObject();
        result.addProperty("project_name", project.getName());
        result.add("diagrams", diagrams);
        return result;
    }

    /** A compact view of a diagram: what model each shape shows and what each connector links. */
    public JsonObject structure(String diagramRef) throws McpToolException {
        IDiagramUIModel diagram = requireDiagram(diagramRef);
        JsonArray nodes = new JsonArray();
        JsonArray edges = new JsonArray();
        for (IDiagramElement element : elements(diagram)) {
            IModelElement model = element.getModelElement();
            JsonObject json = new JsonObject();
            json.addProperty("view_id", element.getId());
            json.addProperty("shape_type", element.getShapeType());
            json.addProperty("model_id", model == null ? null : model.getId());
            json.addProperty("model_type", model == null ? null : model.getModelType());
            json.addProperty("name", model == null ? null : model.getName());
            if (element instanceof IConnectorUIModel) {
                IConnectorUIModel connector = (IConnectorUIModel) element;
                json.addProperty("from_view_id", connector.getFromShape() == null ? null : connector.getFromShape().getId());
                json.addProperty("to_view_id", connector.getToShape() == null ? null : connector.getToShape().getId());
                if (model instanceof IRelationship) {
                    IRelationship relationship = (IRelationship) model;
                    json.add("from_model", brief(relationship.getFrom()));
                    json.add("to_model", brief(relationship.getTo()));
                }
                if (model instanceof IAssociation) {
                    json.addProperty("from_multiplicity", multiplicity(((IAssociation) model).getFromEnd()));
                    json.addProperty("to_multiplicity", multiplicity(((IAssociation) model).getToEnd()));
                }
                edges.add(json);
            } else {
                if (element instanceof IShapeUIModel) {
                    IShapeUIModel shape = (IShapeUIModel) element;
                    JsonObject bounds = new JsonObject();
                    bounds.addProperty("x", shape.getX());
                    bounds.addProperty("y", shape.getY());
                    bounds.addProperty("width", shape.getWidth());
                    bounds.addProperty("height", shape.getHeight());
                    json.add("bounds", bounds);
                }
                if (model instanceof IClass) {
                    json.add("attributes", attributes((IClass) model));
                    json.add("operations", operations((IClass) model));
                    if (((IClass) model).hasStereotype("enumeration")) {
                        JsonArray literals = new JsonArray();
                        for (IEnumerationLiteral literal : ((IClass) model).toEnumerationLiteralArray()) {
                            literals.add(literal.getName());
                        }
                        json.add("literals", literals);
                    }
                }
                if (model instanceof IDBTable) {
                    json.add("columns", columns((IDBTable) model));
                }
                nodes.add(json);
            }
        }
        JsonObject result = new JsonObject();
        result.add("diagram", describe(diagram));
        result.add("nodes", nodes);
        result.add("edges", edges);
        return result;
    }

    /** Structural checks that catch broken or misleading UML; it reports, it never fixes. */
    public JsonObject validate(String diagramRef) throws McpToolException {
        IDiagramUIModel diagram = requireDiagram(diagramRef);
        JsonArray errors = new JsonArray();
        JsonArray warnings = new JsonArray();
        Map<String, String> modelByTypeAndName = new HashMap<>();
        Set<String> connectedModels = new HashSet<>();
        List<IModelElement> nodeModels = new ArrayList<>();

        for (IDiagramElement element : elements(diagram)) {
            IModelElement model = element.getModelElement();
            if (model == null) {
                warnings.add("View " + element.getId() + " (" + element.getShapeType() + ") has no model element.");
                continue;
            }
            if (element instanceof IConnectorUIModel) {
                IConnectorUIModel connector = (IConnectorUIModel) element;
                if (!(model instanceof IRelationship)) {
                    continue;
                }
                IRelationship relationship = (IRelationship) model;
                IModelElement from = relationship.getFrom();
                IModelElement to = relationship.getTo();
                if (from == null || to == null) {
                    errors.add(model.getModelType() + " " + model.getId() + " is missing an end.");
                    continue;
                }
                connectedModels.add(from.getId());
                connectedModels.add(to.getId());
                IModelElement fromShapeModel = connector.getFromShape() == null ? null : connector.getFromShape().getModelElement();
                IModelElement toShapeModel = connector.getToShape() == null ? null : connector.getToShape().getModelElement();
                boolean matches = sameIds(from, fromShapeModel) && sameIds(to, toShapeModel);
                boolean matchesReversed = sameIds(from, toShapeModel) && sameIds(to, fromShapeModel);
                if (!matches && !matchesReversed) {
                    errors.add("Connector " + element.getId() + " does not link the shapes of its relationship's ends (" + from.getName() + " -> " + to.getName() + ").");
                }
                String kindProblem = kindProblem(model.getModelType(), from, to);
                if (kindProblem != null) {
                    errors.add(kindProblem);
                }
            } else if (NODE_TYPES.contains(model.getModelType())) {
                nodeModels.add(model);
                String name = model.getName();
                if (name == null || name.trim().isEmpty()) {
                    warnings.add(model.getModelType() + " " + model.getId() + " has no name.");
                    continue;
                }
                String key = model.getModelType() + "|" + name.trim().toLowerCase();
                String previous = modelByTypeAndName.put(key, model.getId());
                if (previous != null && !previous.equals(model.getId())) {
                    warnings.add("Two different " + model.getModelType() + " elements are named \"" + name + "\" (" + previous + ", " + model.getId() + ").");
                }
            }
        }
        if (IDiagramTypeConstants.DIAGRAM_TYPE_USE_CASE_DIAGRAM.equals(diagram.getType())) {
            for (IModelElement model : nodeModels) {
                if (!connectedModels.contains(model.getId())) {
                    warnings.add(model.getModelType() + " \"" + model.getName() + "\" is not connected to anything on this diagram.");
                }
            }
        }
        JsonObject result = new JsonObject();
        result.add("diagram", describe(diagram));
        result.addProperty("valid", errors.size() == 0);
        result.add("errors", errors);
        result.add("warnings", warnings);
        return result;
    }

    // ---------------------------------------------------------------- diagrams

    public JsonObject createDiagram(String kind, String name) throws McpToolException {
        String type = "class".equals(kind) ? IDiagramTypeConstants.DIAGRAM_TYPE_CLASS_DIAGRAM : IDiagramTypeConstants.DIAGRAM_TYPE_USE_CASE_DIAGRAM;
        for (IDiagramUIModel existing : project.toDiagramArray()) {
            if (type.equals(existing.getType()) && name.equalsIgnoreCase(existing.getName())) {
                throw new McpToolException("A " + type + " named \"" + existing.getName() + "\" already exists (id " + existing.getId() + "). Use it, or choose another name.");
            }
        }
        IDiagramUIModel diagram = diagramManager.createDiagram(type);
        diagram.setName(name);
        diagramManager.openDiagram(diagram);
        JsonObject result = new JsonObject();
        result.add("diagram", describe(diagram));
        return result;
    }

    public JsonObject renameDiagram(String diagramRef, String newName) throws McpToolException {
        IDiagramUIModel diagram = requireDiagram(diagramRef);
        String oldName = diagram.getName();
        diagram.setName(newName);
        JsonObject result = new JsonObject();
        result.addProperty("old_name", oldName);
        result.add("diagram", describe(diagram));
        return result;
    }

    // ---------------------------------------------------------------- nodes

    /**
     * Adds an actor, use case or class to a diagram. An existing model element with the same
     * type and name is reused (shown on this diagram) unless reuse_existing is false.
     */
    public JsonObject addNode(String modelType, JsonObject params) throws McpToolException {
        IDiagramUIModel diagram = requireDiagram(Params.requireString(params, "diagram_id"));
        String name = Params.requireString(params, "name");
        boolean reuse = Params.optionalBoolean(params, "reuse_existing", true);
        JsonObject position = Params.optionalObject(params, "position");
        JsonObject size = Params.optionalObject(params, "size");
        int x = position == null ? 100 : Params.requireInt(position, "x");
        int y = position == null ? 100 : Params.requireInt(position, "y");
        Integer width = size == null ? null : Params.requireInt(size, "width");
        Integer height = size == null ? null : Params.requireInt(size, "height");
        List<JsonObject> attributes = Params.objectArray(params, "attributes");
        List<JsonObject> operations = Params.objectArray(params, "operations");
        for (JsonObject attribute : attributes) {
            checkMember(attribute);
        }
        for (JsonObject operation : operations) {
            checkMember(operation);
            for (JsonObject parameter : Params.objectArray(operation, "parameters")) {
                Params.requireString(parameter, "name");
            }
        }

        IModelElement model = reuse ? findByName(modelType, name) : null;
        boolean reused = model != null;
        if (reused) {
            IDiagramElement existingView = viewOf(diagram, model);
            if (existingView != null) {
                JsonObject result = nodeResult(diagram, existingView, model, true);
                result.addProperty("already_on_diagram", true);
                result.addProperty("note", "Nothing was changed; attributes and operations given here were not added. Use add_attribute / add_operation.");
                return result;
            }
        } else {
            model = createNodeModel(modelType);
            model.setName(name);
        }
        if (model instanceof IClass) {
            for (JsonObject attribute : attributes) {
                createAttribute((IClass) model, attribute);
            }
            for (JsonObject operation : operations) {
                createOperation((IClass) model, operation);
            }
        }
        IShapeUIModel shape = (IShapeUIModel) diagramManager.createDiagramElement(diagram, model);
        shape.setBounds(x, y, width == null ? defaultWidth(modelType) : width, height == null ? defaultHeight(modelType) : height);
        if (width == null || height == null) {
            shape.fitSize();
        }
        return nodeResult(diagram, shape, model, reused);
    }

    public JsonObject addAttribute(JsonObject params) throws McpToolException {
        IClass owner = requireClass(Params.requireString(params, "class_id"));
        checkMember(params);
        IAttribute attribute = createAttribute(owner, params);
        return memberResult(owner, attribute);
    }

    public JsonObject addOperation(JsonObject params) throws McpToolException {
        IClass owner = requireClass(Params.requireString(params, "class_id"));
        checkMember(params);
        for (JsonObject parameter : Params.objectArray(params, "parameters")) {
            Params.requireString(parameter, "name");
        }
        IOperation operation = createOperation(owner, params);
        return memberResult(owner, operation);
    }

    /** Renames an attribute and/or changes its type or visibility. The type may point at a class or enumeration. */
    public JsonObject setAttribute(JsonObject params) throws McpToolException {
        IClass owner = requireClass(Params.requireString(params, "class_id"));
        String name = Params.requireString(params, "attribute");
        IAttribute attribute = owner.getAttributeByName(name);
        if (attribute == null) {
            throw new McpToolException("Class \"" + owner.getName() + "\" has no attribute named \"" + name + "\".");
        }
        String newName = Params.optionalString(params, "new_name", null);
        String type = Params.optionalString(params, "type", null);
        String typeRef = Params.optionalString(params, "type_ref", null);
        String visibility = Params.optionalString(params, "visibility", null);
        if (type != null && typeRef != null) {
            throw new McpToolException("Give either \"type\" or \"type_ref\", not both.");
        }
        IClass typeClass = typeRef == null ? null : requireClass(typeRef);
        String checkedVisibility = visibility == null ? null : Params.oneOf("visibility", visibility, VISIBILITIES);
        if (newName == null && type == null && typeClass == null && checkedVisibility == null) {
            throw new McpToolException("Nothing to change: give new_name, type, type_ref or visibility.");
        }
        String oldType = attribute.getTypeAsString();
        if (newName != null) {
            attribute.setName(newName);
        }
        if (type != null) {
            attribute.setType(type);
        }
        if (typeClass != null) {
            attribute.setType(typeClass);
        }
        if (checkedVisibility != null) {
            attribute.setVisibility(checkedVisibility);
        }
        JsonObject result = memberResult(owner, attribute);
        result.addProperty("old_type", oldType);
        result.addProperty("type", attribute.getTypeAsString());
        return result;
    }

    /** Adds a class stereotyped «enumeration» with its literals, or reuses one of the same name. */
    public JsonObject addEnumeration(JsonObject params) throws McpToolException {
        IDiagramUIModel diagram = requireDiagram(Params.requireString(params, "diagram_id"));
        String name = Params.requireString(params, "name");
        JsonObject position = Params.optionalObject(params, "position");
        int x = position == null ? 100 : Params.requireInt(position, "x");
        int y = position == null ? 100 : Params.requireInt(position, "y");
        List<String> literals = new ArrayList<>();
        for (com.google.gson.JsonElement literal : params.has("literals") && params.get("literals").isJsonArray() ? params.getAsJsonArray("literals") : new JsonArray()) {
            if (!literal.isJsonPrimitive() || literal.getAsString().trim().isEmpty()) {
                throw new McpToolException("\"literals\" must be an array of non-empty strings.");
            }
            literals.add(literal.getAsString().trim());
        }
        if (literals.isEmpty()) {
            throw new McpToolException("\"literals\" must list at least one value.");
        }
        IModelElement existing = findByName(IModelElementFactory.MODEL_TYPE_CLASS, name);
        if (existing != null && !((IClass) existing).hasStereotype("enumeration")) {
            throw new McpToolException("A class named \"" + name + "\" already exists and is not an enumeration.");
        }
        IClass enumeration = (IClass) existing;
        if (enumeration == null) {
            enumeration = factory.createClass();
            enumeration.setName(name);
            enumeration.addStereotype("enumeration");
        }
        for (String literal : literals) {
            if (enumeration.getEnumerationLiteralByName(literal) == null) {
                enumeration.createEnumerationLiteral().setName(literal);
            }
        }
        IDiagramElement view = viewOf(diagram, enumeration);
        if (view == null) {
            IShapeUIModel shape = (IShapeUIModel) diagramManager.createDiagramElement(diagram, enumeration);
            shape.setBounds(x, y, 120, 60);
            shape.fitSize();
            view = shape;
        }
        return nodeResult(diagram, view, enumeration, existing != null);
    }

    /** Changes the multiplicity or role name of one end of an association. */
    public JsonObject setAssociationEnd(JsonObject params) throws McpToolException {
        String id = Params.requireString(params, "association_id");
        IModelElement model = project.getModelElementById(id);
        if (!(model instanceof IAssociation)) {
            throw new McpToolException("\"" + id + "\" is not the model id of an association (get it from get_diagram_structure edges[].model_id).");
        }
        String end = Params.oneOf("end", Params.requireString(params, "end"), "from", "to");
        String multiplicity = Params.optionalString(params, "multiplicity", null);
        String roleName = Params.optionalString(params, "role_name", null);
        if (multiplicity == null && roleName == null) {
            throw new McpToolException("Give \"multiplicity\" and/or \"role_name\".");
        }
        IAssociation association = (IAssociation) model;
        IAssociationEnd target = (IAssociationEnd) ("from".equals(end) ? association.getFromEnd() : association.getToEnd());
        String oldMultiplicity = target.getMultiplicity();
        if (multiplicity != null) {
            target.setMultiplicity(multiplicity);
        }
        if (roleName != null) {
            target.setName(roleName);
        }
        JsonObject result = new JsonObject();
        result.add("association", brief(association));
        result.add("from_model", brief(association.getFrom()));
        result.add("to_model", brief(association.getTo()));
        result.addProperty("end", end);
        result.addProperty("old_multiplicity", oldMultiplicity);
        result.addProperty("multiplicity", target.getMultiplicity());
        return result;
    }

    /** Changes type name, length or nullability of an ERD column. */
    public JsonObject setDbColumn(JsonObject params) throws McpToolException {
        IDBTable table = requireTable(Params.requireString(params, "table"));
        String name = Params.requireString(params, "column");
        IDBColumn column = table.getDBColumnByName(name);
        if (column == null) {
            throw new McpToolException("Table \"" + table.getName() + "\" has no column named \"" + name + "\".");
        }
        String typeName = Params.optionalString(params, "type_name", null);
        boolean clearTypeName = params.has("type_name") && typeName == null;
        Integer typeCode = Params.optionalInt(params, "type_code");
        Integer length = Params.optionalInt(params, "length");
        JsonObject before = column(column);
        if (typeName == null && !clearTypeName && typeCode == null && length == null && !params.has("nullable")) {
            throw new McpToolException("Give type_code, type_name, length and/or nullable.");
        }
        if (typeCode != null) {
            column.setType(typeCode);
        }
        if (typeName != null || clearTypeName) {
            column.setTypeName(typeName);
        }
        if (length != null) {
            column.setLength(length);
        }
        if (params.has("nullable")) {
            column.setNullable(Params.optionalBoolean(params, "nullable", true));
        }
        JsonObject result = new JsonObject();
        result.addProperty("table", table.getName());
        result.add("before", before);
        result.add("after", column(column));
        return result;
    }

    /** Adds a column to an ERD table, refusing a name the table already has. */
    public JsonObject addDbColumn(JsonObject params) throws McpToolException {
        IDBTable table = requireTable(Params.requireString(params, "table"));
        String name = Params.requireString(params, "column");
        int typeCode = Params.requireInt(params, "type_code");
        Integer length = Params.optionalInt(params, "length");
        boolean nullable = Params.optionalBoolean(params, "nullable", true);
        boolean unique = Params.optionalBoolean(params, "unique", false);
        if (table.getDBColumnByName(name) != null) {
            throw new McpToolException("Table \"" + table.getName() + "\" already has a column named \"" + name + "\".");
        }
        IDBColumn column = table.createDBColumn();
        column.setName(name);
        column.setType(typeCode);
        if (length != null) {
            column.setLength(length);
        }
        column.setNullable(nullable);
        column.setUnique(unique);
        JsonObject result = new JsonObject();
        result.addProperty("table", table.getName());
        result.add("column", column(column));
        return result;
    }

    // ---------------------------------------------------------------- relationships

    /**
     * Creates a relationship model element and its connector between two shapes of the
     * diagram. {@code from}/{@code to} are the tool's semantic ends; see UmlTools for meaning.
     */
    public JsonObject addRelationship(String modelType, JsonObject params) throws McpToolException {
        IDiagramUIModel diagram = requireDiagram(Params.requireString(params, "diagram_id"));
        IDiagramElement fromView = requireView(diagram, Params.requireString(params, "from"));
        IDiagramElement toView = requireView(diagram, Params.requireString(params, "to"));
        if (IModelElementFactory.MODEL_TYPE_GENERALIZATION.equals(modelType) || IModelElementFactory.MODEL_TYPE_EXTEND.equals(modelType)) {
            // VP stores generalization as general -> specific and extend as base -> extension (verified on VP 18.1),
            // the reverse of the tool's child -> parent / extension -> base arguments.
            IDiagramElement swap = fromView;
            fromView = toView;
            toView = swap;
        }
        IModelElement from = fromView.getModelElement();
        IModelElement to = toView.getModelElement();
        if (from == null || to == null) {
            throw new McpToolException("Both ends must be shapes that show a model element.");
        }
        String problem = kindProblem(modelType, from, to);
        if (problem != null) {
            throw new McpToolException(problem);
        }
        String name = Params.optionalString(params, "name", null);
        String fromMultiplicity = Params.optionalString(params, "from_multiplicity", null);
        String toMultiplicity = Params.optionalString(params, "to_multiplicity", null);
        String aggregation = Params.oneOf("aggregation", Params.optionalString(params, "aggregation", "none"), "none", "shared", "composite");

        for (IDiagramElement element : elements(diagram)) {
            IModelElement existing = element.getModelElement();
            if (element instanceof IConnectorUIModel && existing instanceof IRelationship && modelType.equals(existing.getModelType())
                    && sameIds(((IRelationship) existing).getFrom(), from) && sameIds(((IRelationship) existing).getTo(), to)) {
                JsonObject result = relationshipResult(diagram, element, existing);
                result.addProperty("already_on_diagram", true);
                return result;
            }
        }

        IRelationship relationship = createRelationshipModel(modelType);
        relationship.setFrom(from);
        relationship.setTo(to);
        if (name != null) {
            relationship.setName(name);
        }
        if (relationship instanceof IAssociation) {
            IAssociationEnd fromEnd = (IAssociationEnd) ((IAssociation) relationship).getFromEnd();
            IAssociationEnd toEnd = (IAssociationEnd) ((IAssociation) relationship).getToEnd();
            if (fromMultiplicity != null) {
                fromEnd.setMultiplicity(fromMultiplicity);
            }
            if (toMultiplicity != null) {
                toEnd.setMultiplicity(toMultiplicity);
            }
            if (!"none".equals(aggregation)) {
                // UML puts the diamond on the whole's end; "from" is the whole.
                fromEnd.setAggregationKind("shared".equals(aggregation) ? IAssociationEnd.AGGREGATION_KIND_SHARED : IAssociationEnd.AGGREGATION_KIND_COMPOSITED);
            }
        }
        IDiagramElement connector = diagramManager.createConnector(diagram, relationship, fromView, toView, null);
        return relationshipResult(diagram, connector, relationship);
    }

    // ---------------------------------------------------------------- visuals

    public JsonObject setBounds(JsonObject params) throws McpToolException {
        IDiagramUIModel diagram = requireDiagram(Params.requireString(params, "diagram_id"));
        IDiagramElement view = requireView(diagram, Params.requireString(params, "element_id"));
        if (!(view instanceof IShapeUIModel)) {
            throw new McpToolException("Element " + view.getId() + " is a connector; only shapes have bounds.");
        }
        IShapeUIModel shape = (IShapeUIModel) view;
        Integer x = Params.optionalInt(params, "x");
        Integer y = Params.optionalInt(params, "y");
        Integer width = Params.optionalInt(params, "width");
        Integer height = Params.optionalInt(params, "height");
        if ((width != null && width <= 0) || (height != null && height <= 0)) {
            throw new McpToolException("\"width\" and \"height\" must be positive.");
        }
        shape.setBounds(x == null ? shape.getX() : x, y == null ? shape.getY() : y, width == null ? shape.getWidth() : width, height == null ? shape.getHeight() : height);
        rerouteConnectors(diagram, shape);
        return nodeResult(diagram, shape, shape.getModelElement(), false);
    }

    /** Connectors keep their old points when a shape moves through the API, so redraw them centre to centre. */
    private static void rerouteConnectors(IDiagramUIModel diagram, IShapeUIModel moved) {
        for (IDiagramElement element : elements(diagram)) {
            if (element instanceof IConnectorUIModel) {
                IConnectorUIModel connector = (IConnectorUIModel) element;
                IShapeUIModel from = connector.getFromShape();
                IShapeUIModel to = connector.getToShape();
                if (from != null && to != null && (moved.getId().equals(from.getId()) || moved.getId().equals(to.getId()))) {
                    connector.clearPoints();
                    connector.addPoint(new java.awt.Point(from.getX() + from.getWidth() / 2, from.getY() + from.getHeight() / 2));
                    connector.addPoint(new java.awt.Point(to.getX() + to.getWidth() / 2, to.getY() + to.getHeight() / 2));
                }
            }
        }
    }

    public JsonObject setStyle(JsonObject params) throws McpToolException {
        IDiagramUIModel diagram = requireDiagram(Params.requireString(params, "diagram_id"));
        IDiagramElement view = requireView(diagram, Params.requireString(params, "element_id"));
        String fill = Params.optionalString(params, "fill_color", null);
        String foreground = Params.optionalString(params, "foreground_color", null);
        if (fill == null && foreground == null) {
            throw new McpToolException("Give at least one of \"fill_color\" or \"foreground_color\".");
        }
        Color fillColor = fill == null ? null : Params.hexColor("fill_color", fill);
        Color foregroundColor = foreground == null ? null : Params.hexColor("foreground_color", foreground);
        if (fillColor != null) {
            if (!(view instanceof IShapeUIModel)) {
                throw new McpToolException("Element " + view.getId() + " is a connector; it has no fill.");
            }
            IFillColor fillModel = ((IShapeUIModel) view).getFillColor();
            fillModel.setType(IFillColor.TYPE_SOLID);
            fillModel.setColor1(fillColor);
            ((IShapeUIModel) view).getFillColor().applySetting();
        }
        if (foregroundColor != null) {
            view.setForeground(foregroundColor);
        }
        JsonObject result = new JsonObject();
        result.addProperty("element_id", view.getId());
        result.addProperty("fill_color", fill);
        result.addProperty("foreground_color", foreground);
        return result;
    }

    public JsonObject layout(String diagramRef, String style) throws McpToolException {
        IDiagramUIModel diagram = requireDiagram(diagramRef);
        // VP 18.1 only applies a layout once the diagram is rendered; on a closed diagram it waited until opened.
        diagramManager.openDiagram(diagram);
        switch (style) {
            case "auto": diagramManager.autoLayout(diagram); break;
            case "hierarchic": diagramManager.layout(diagram, DiagramManager.LAYOUT_HIERARCHIC); break;
            case "orthogonal": diagramManager.layout(diagram, DiagramManager.LAYOUT_ORTHOGONAL); break;
            case "organic": diagramManager.layout(diagram, DiagramManager.LAYOUT_ORGANIC); break;
            case "tree": diagramManager.layout(diagram, DiagramManager.LAYOUT_TREE_STYLE); break;
            default: diagramManager.layout(diagram, DiagramManager.LAYOUT_CIRCULAR); break;
        }
        JsonObject result = new JsonObject();
        result.addProperty("layout", style);
        result.add("diagram", describe(diagram));
        return result;
    }

    // ---------------------------------------------------------------- helpers

    /** Why this kind of relationship cannot join these two elements, or null if it can. */
    private static String kindProblem(String modelType, IModelElement from, IModelElement to) {
        String fromType = from.getModelType();
        String toType = to.getModelType();
        if (sameIds(from, to) && !IModelElementFactory.MODEL_TYPE_ASSOCIATION.equals(modelType)) {
            return modelType + " cannot connect \"" + from.getName() + "\" to itself.";
        }
        if (IModelElementFactory.MODEL_TYPE_INCLUDE.equals(modelType) || IModelElementFactory.MODEL_TYPE_EXTEND.equals(modelType)) {
            if (!IModelElementFactory.MODEL_TYPE_USE_CASE.equals(fromType) || !IModelElementFactory.MODEL_TYPE_USE_CASE.equals(toType)) {
                return modelType + " must connect two use cases, not " + fromType + " \"" + from.getName() + "\" and " + toType + " \"" + to.getName() + "\".";
            }
        }
        if (IModelElementFactory.MODEL_TYPE_GENERALIZATION.equals(modelType) && !fromType.equals(toType)) {
            return "Generalization must connect two elements of the same type, not " + fromType + " and " + toType + ".";
        }
        if (IModelElementFactory.MODEL_TYPE_ASSOCIATION.equals(modelType) && (!NODE_TYPES.contains(fromType) || !NODE_TYPES.contains(toType))) {
            return "Association must connect classes, actors or use cases, not " + fromType + " and " + toType + ".";
        }
        return null;
    }

    private void checkMember(JsonObject member) throws McpToolException {
        Params.requireString(member, "name");
        Params.oneOf("visibility", Params.optionalString(member, "visibility", "public"), VISIBILITIES);
    }

    private IAttribute createAttribute(IClass owner, JsonObject spec) throws McpToolException {
        IAttribute attribute = owner.createAttribute();
        attribute.setName(Params.requireString(spec, "name"));
        String type = Params.optionalString(spec, "type", null);
        if (type != null) {
            attribute.setType(type);
        }
        attribute.setVisibility(Params.oneOf("visibility", Params.optionalString(spec, "visibility", "private"), VISIBILITIES));
        return attribute;
    }

    private IOperation createOperation(IClass owner, JsonObject spec) throws McpToolException {
        IOperation operation = owner.createOperation();
        operation.setName(Params.requireString(spec, "name"));
        String returnType = Params.optionalString(spec, "return_type", null);
        if (returnType != null) {
            operation.setReturnType(returnType);
        }
        operation.setVisibility(Params.oneOf("visibility", Params.optionalString(spec, "visibility", "public"), VISIBILITIES));
        for (JsonObject parameterSpec : Params.objectArray(spec, "parameters")) {
            IParameter parameter = factory.createParameter();
            parameter.setName(Params.requireString(parameterSpec, "name"));
            String type = Params.optionalString(parameterSpec, "type", null);
            if (type != null) {
                parameter.setType(type);
            }
            operation.addParameter(parameter);
        }
        return operation;
    }

    private IModelElement createNodeModel(String modelType) {
        if (IModelElementFactory.MODEL_TYPE_ACTOR.equals(modelType)) {
            return factory.createActor();
        }
        if (IModelElementFactory.MODEL_TYPE_USE_CASE.equals(modelType)) {
            return factory.createUseCase();
        }
        return factory.createClass();
    }

    private IRelationship createRelationshipModel(String modelType) {
        switch (modelType) {
            case IModelElementFactory.MODEL_TYPE_ASSOCIATION: return factory.createAssociation();
            case IModelElementFactory.MODEL_TYPE_GENERALIZATION: return factory.createGeneralization();
            case IModelElementFactory.MODEL_TYPE_INCLUDE: return factory.createInclude();
            case IModelElementFactory.MODEL_TYPE_EXTEND: return factory.createExtend();
            default: return factory.createDependency();
        }
    }

    private static int defaultWidth(String modelType) {
        return IModelElementFactory.MODEL_TYPE_ACTOR.equals(modelType) ? 40 : 120;
    }

    private static int defaultHeight(String modelType) {
        return IModelElementFactory.MODEL_TYPE_ACTOR.equals(modelType) ? 80 : 60;
    }

    private IDiagramUIModel requireDiagram(String ref) throws McpToolException {
        return DiagramLocator.locate(VppUrl.parse(ref), project, new ArrayList<>());
    }

    private IModelElement findByName(String modelType, String name) {
        for (IModelElement element : project.toAllLevelModelElementArray(modelType)) {
            if (element != null && name.equals(element.getName())) {
                return element;
            }
        }
        return null;
    }

    private IDBTable requireTable(String ref) throws McpToolException {
        IModelElement model = project.getModelElementById(ref);
        if (model == null) {
            model = findByName(IModelElementFactory.MODEL_TYPE_DB_TABLE, ref);
        }
        if (!(model instanceof IDBTable)) {
            throw new McpToolException("No ERD table with id or name \"" + ref + "\" exists in the open project.");
        }
        return (IDBTable) model;
    }

    private static JsonArray columns(IDBTable table) {
        JsonArray array = new JsonArray();
        IDBColumn[] columns = table.toDBColumnArray();
        if (columns != null) {
            for (IDBColumn column : columns) {
                array.add(column(column));
            }
        }
        return array;
    }

    private static JsonObject column(IDBColumn column) {
        JsonObject json = new JsonObject();
        json.addProperty("id", column.getId());
        json.addProperty("name", column.getName());
        json.addProperty("type_name", column.getTypeName());
        json.addProperty("type_code", column.getType());
        json.addProperty("length", column.getLength());
        json.addProperty("nullable", column.isNullable());
        json.addProperty("primary_key", column.isPrimaryKey());
        json.addProperty("unique", column.isUnique());
        return json;
    }

    private IClass requireClass(String ref) throws McpToolException {
        IModelElement model = project.getModelElementById(ref);
        if (model == null) {
            model = findByName(IModelElementFactory.MODEL_TYPE_CLASS, ref);
        }
        if (!(model instanceof IClass)) {
            throw new McpToolException("No class with id or name \"" + ref + "\" exists in the open project.");
        }
        return (IClass) model;
    }

    /** Resolves a view id, or the id of a model element shown on the diagram, to its view. */
    private static IDiagramElement requireView(IDiagramUIModel diagram, String ref) throws McpToolException {
        for (IDiagramElement element : elements(diagram)) {
            IModelElement model = element.getModelElement();
            if (ref.equals(element.getId()) || (model != null && ref.equals(model.getId()))) {
                return element;
            }
        }
        throw new McpToolException("Nothing with view id or model id \"" + ref + "\" is shown on diagram \"" + diagram.getName() + "\". Add it to the diagram first.");
    }

    private static IDiagramElement viewOf(IDiagramUIModel diagram, IModelElement model) {
        for (IDiagramElement element : elements(diagram)) {
            if (sameIds(element.getModelElement(), model)) {
                return element;
            }
        }
        return null;
    }

    private static List<IDiagramElement> elements(IDiagramUIModel diagram) {
        List<IDiagramElement> list = new ArrayList<>();
        IDiagramElement[] array = diagram.toDiagramElementArray();
        if (array != null) {
            for (IDiagramElement element : array) {
                if (element != null) {
                    list.add(element);
                }
            }
        }
        return list;
    }

    private static boolean sameIds(IModelElement a, IModelElement b) {
        return a != null && b != null && a.getId().equals(b.getId());
    }

    private static String multiplicity(Object end) {
        return end instanceof IAssociationEnd ? ((IAssociationEnd) end).getMultiplicity() : null;
    }

    private JsonObject describe(IDiagramUIModel diagram) {
        JsonObject json = new JsonObject();
        json.addProperty("id", diagram.getId());
        json.addProperty("name", diagram.getName());
        json.addProperty("type", diagram.getType());
        json.addProperty("vpp_url", project.getName() + ".vpp://diagram/" + diagram.getId());
        return json;
    }

    private static JsonObject brief(IModelElement model) {
        if (model == null) {
            return null;
        }
        JsonObject json = new JsonObject();
        json.addProperty("id", model.getId());
        json.addProperty("name", model.getName());
        json.addProperty("model_type", model.getModelType());
        return json;
    }

    private static JsonArray attributes(IClass owner) {
        JsonArray array = new JsonArray();
        IAttribute[] attributes = owner.toAttributeArray();
        if (attributes != null) {
            for (IAttribute attribute : attributes) {
                JsonObject json = brief(attribute);
                json.addProperty("type", attribute.getTypeAsString());
                json.addProperty("visibility", attribute.getVisibility());
                array.add(json);
            }
        }
        return array;
    }

    private static JsonArray operations(IClass owner) {
        JsonArray array = new JsonArray();
        IOperation[] operations = owner.toOperationArray();
        if (operations != null) {
            for (IOperation operation : operations) {
                JsonObject json = brief(operation);
                json.addProperty("return_type", operation.getReturnTypeAsString());
                json.addProperty("visibility", operation.getVisibility());
                array.add(json);
            }
        }
        return array;
    }

    private JsonObject nodeResult(IDiagramUIModel diagram, IDiagramElement view, IModelElement model, boolean reused) {
        JsonObject result = new JsonObject();
        result.addProperty("diagram_id", diagram.getId());
        result.addProperty("view_id", view.getId());
        result.add("model", brief(model));
        result.addProperty("reused_existing_model", reused);
        if (view instanceof IShapeUIModel) {
            IShapeUIModel shape = (IShapeUIModel) view;
            JsonObject bounds = new JsonObject();
            bounds.addProperty("x", shape.getX());
            bounds.addProperty("y", shape.getY());
            bounds.addProperty("width", shape.getWidth());
            bounds.addProperty("height", shape.getHeight());
            result.add("bounds", bounds);
        }
        return result;
    }

    private static JsonObject memberResult(IClass owner, IModelElement member) {
        JsonObject result = new JsonObject();
        result.add("class", brief(owner));
        result.add("member", brief(member));
        return result;
    }

    private static JsonObject relationshipResult(IDiagramUIModel diagram, IDiagramElement connector, IModelElement relationship) {
        JsonObject result = new JsonObject();
        result.addProperty("diagram_id", diagram.getId());
        result.addProperty("view_id", connector.getId());
        result.add("model", brief(relationship));
        result.add("from_model", brief(((IRelationship) relationship).getFrom()));
        result.add("to_model", brief(((IRelationship) relationship).getTo()));
        return result;
    }
}
