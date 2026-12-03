package vpmcp.tools;

import com.google.gson.JsonObject;
import com.vp.plugin.model.factory.IModelElementFactory;
import vpmcp.core.McpToolRegistry;
import vpmcp.core.Params;
import vpmcp.core.SimpleTool;
import vpmcp.core.ToolHandler;
import vpmcp.vp.UmlWriter;

/**
 * MCP definitions of the inspection and editing tools for Class and Use Case diagrams. Only
 * the schema and description live here; the Visual Paradigm work is done by {@link UmlWriter}.
 */
public final class UmlTools {

    private static final String DIAGRAM_ID = "'diagram_id':{'type':'string','description':'Diagram id or vpp:// address, as returned by list_diagrams or create_diagram.'}";
    private static final String POSITION = "'position':{'type':'object','properties':{'x':{'type':'integer'},'y':{'type':'integer'}},'required':['x','y'],'description':'Top-left corner in diagram coordinates. Default 100,100.'}";
    private static final String SIZE = "'size':{'type':'object','properties':{'width':{'type':'integer'},'height':{'type':'integer'}},'required':['width','height'],'description':'Omit to let Visual Paradigm fit the shape to its content.'}";
    private static final String REUSE = "'reuse_existing':{'type':'boolean','default':true,'description':'Reuse a model element of the same type and exact name if the project already has one, instead of creating a duplicate.'}";
    private static final String VISIBILITY = "'visibility':{'type':'string','enum':['public','private','protected','package']}";
    private static final String PARAMETERS = "'parameters':{'type':'array','items':{'type':'object','properties':{'name':{'type':'string'},'type':{'type':'string'}},'required':['name']}}";
    private static final String ATTRIBUTE_PROPS = "'name':{'type':'string'},'type':{'type':'string','description':'Type name, e.g. String.'}," + VISIBILITY;
    private static final String OPERATION_PROPS = "'name':{'type':'string'},'return_type':{'type':'string','description':'e.g. void.'}," + VISIBILITY + "," + PARAMETERS;
    private static final String ENDS = "'from':{'type':'string','description':'View id or model id of the source shape on this diagram.'},'to':{'type':'string','description':'View id or model id of the target shape on this diagram.'},'name':{'type':'string'}";
    private static final String ELEMENT_ID = "'element_id':{'type':'string','description':'View id of a shape, or the model id of an element shown on the diagram.'}";

    private UmlTools() {
    }

    public static void registerAll(McpToolRegistry registry) {
        registry.register(read("list_diagrams", "List every diagram of the open Visual Paradigm project with its id, name, type and vpp:// address.",
                "{'type':'object','properties':{},'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().listDiagrams()));

        registry.register(read("get_diagram_structure", "Return a compact structure of one diagram: each shape with its model element (id, type, name, bounds, class attributes and operations) and each connector with the model elements it links. Use it to read back what was created.",
                "{'type':'object','properties':{" + DIAGRAM_ID + "},'required':['diagram_id'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().structure(Params.requireString(params, "diagram_id"))));

        registry.register(read("validate_diagram", "Check a diagram for structural UML problems: views without model elements, connectors whose shapes do not match their relationship ends, include/extend between non-use-cases, generalization across types, duplicate names, and (on use case diagrams) unconnected actors or use cases. Reports only; changes nothing.",
                "{'type':'object','properties':{" + DIAGRAM_ID + "},'required':['diagram_id'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().validate(Params.requireString(params, "diagram_id"))));

        registry.register(write("create_diagram", "Create a new, empty native Class Diagram or Use Case Diagram in the open project and open it. Fails if a diagram of that type and name already exists.",
                "{'type':'object','properties':{'type':{'type':'string','enum':['class','use_case']},'name':{'type':'string'}},'required':['type','name'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().createDiagram(Params.oneOf("type", Params.requireString(params, "type"), "class", "use_case"), Params.requireString(params, "name"))));

        registry.register(write("rename_diagram", "Rename a diagram.",
                "{'type':'object','properties':{" + DIAGRAM_ID + ",'new_name':{'type':'string'}},'required':['diagram_id','new_name'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().renameDiagram(Params.requireString(params, "diagram_id"), Params.requireString(params, "new_name"))));

        registry.register(write("add_actor", "Add an actor (a real model element plus its shape) to a diagram.",
                "{'type':'object','properties':{" + DIAGRAM_ID + ",'name':{'type':'string'}," + POSITION + "," + SIZE + "," + REUSE + "},'required':['diagram_id','name'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().addNode(IModelElementFactory.MODEL_TYPE_ACTOR, params)));

        registry.register(write("add_use_case", "Add a use case (a real model element plus its shape) to a diagram.",
                "{'type':'object','properties':{" + DIAGRAM_ID + ",'name':{'type':'string'}," + POSITION + "," + SIZE + "," + REUSE + "},'required':['diagram_id','name'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().addNode(IModelElementFactory.MODEL_TYPE_USE_CASE, params)));

        registry.register(write("add_class", "Add a class (a real model element plus its shape) to a diagram, optionally with attributes and operations. All inputs are validated before anything is created.",
                "{'type':'object','properties':{" + DIAGRAM_ID + ",'name':{'type':'string'},"
                        + "'attributes':{'type':'array','items':{'type':'object','properties':{" + ATTRIBUTE_PROPS + "},'required':['name']},'description':'Default visibility private.'},"
                        + "'operations':{'type':'array','items':{'type':'object','properties':{" + OPERATION_PROPS + "},'required':['name']},'description':'Default visibility public.'},"
                        + POSITION + "," + SIZE + "," + REUSE + "},'required':['diagram_id','name'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().addNode(IModelElementFactory.MODEL_TYPE_CLASS, params)));

        registry.register(write("add_attribute", "Add an attribute to an existing class. Every diagram showing the class shows it.",
                "{'type':'object','properties':{'class_id':{'type':'string','description':'Model id or exact name of the class.'}," + ATTRIBUTE_PROPS + "},'required':['class_id','name'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().addAttribute(params)));

        registry.register(write("add_operation", "Add an operation to an existing class.",
                "{'type':'object','properties':{'class_id':{'type':'string','description':'Model id or exact name of the class.'}," + OPERATION_PROPS + "},'required':['class_id','name'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().addOperation(params)));

        registry.register(write("set_attribute", "Rename an existing attribute, or change its visibility or type. \"type\" is a plain type name such as DateTime; \"type_ref\" makes the type a class or enumeration of the project (model id or exact name).",
                "{'type':'object','properties':{'class_id':{'type':'string','description':'Model id or exact name of the class.'},'attribute':{'type':'string','description':'Current attribute name.'},'new_name':{'type':'string'},'type':{'type':'string'},'type_ref':{'type':'string'}," + VISIBILITY + "},'required':['class_id','attribute'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().setAttribute(params)));

        registry.register(write("add_enumeration", "Add an enumeration (a class stereotyped <<enumeration>> with literals) to a diagram. An existing enumeration of the same name is reused and missing literals are added.",
                "{'type':'object','properties':{" + DIAGRAM_ID + ",'name':{'type':'string'},'literals':{'type':'array','items':{'type':'string'}}," + POSITION + "},'required':['diagram_id','name','literals'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().addEnumeration(params)));

        registry.register(write("set_association_end", "Change the multiplicity (e.g. 0..1, 1, 0..*) or role name of one end of an existing association. \"from\"/\"to\" are as shown by get_diagram_structure.",
                "{'type':'object','properties':{'association_id':{'type':'string','description':'Association model id (edges[].model_id).'},'end':{'type':'string','enum':['from','to']},'multiplicity':{'type':'string'},'role_name':{'type':'string'}},'required':['association_id','end'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().setAssociationEnd(params)));

        registry.register(write("set_db_column", "Change the type, length or nullability of a column of an ERD table. VP stores the column type as a numeric type_code (read existing codes with get_diagram_structure on the ERD: 9 integer, 27 varchar, 17 date on VP 18.1). type_name is only a free-text label and does not change the type; pass an empty type_name to clear it. Returns the column before and after.",
                "{'type':'object','properties':{'table':{'type':'string','description':'ERD table model id or exact name.'},'column':{'type':'string'},'type_code':{'type':'integer'},'type_name':{'type':'string'},'length':{'type':'integer'},'nullable':{'type':'boolean'}},'required':['table','column'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().setDbColumn(params)));

        registry.register(write("add_db_column", "Add a column to an ERD table. type_code is VP's numeric column type (see set_db_column).",
                "{'type':'object','properties':{'table':{'type':'string'},'column':{'type':'string'},'type_code':{'type':'integer'},'length':{'type':'integer'},'nullable':{'type':'boolean','default':true},'unique':{'type':'boolean','default':false}},'required':['table','column','type_code'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().addDbColumn(params)));

        registry.register(write("add_association", "Connect two classes, actors or use cases on a diagram with an association. With aggregation, \"from\" is the whole and \"to\" the part.",
                "{'type':'object','properties':{" + DIAGRAM_ID + "," + ENDS + ",'from_multiplicity':{'type':'string','description':'e.g. 1, 0..1, *'},'to_multiplicity':{'type':'string'},'aggregation':{'type':'string','enum':['none','shared','composite'],'default':'none'}},'required':['diagram_id','from','to'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().addRelationship(IModelElementFactory.MODEL_TYPE_ASSOCIATION, params)));

        registry.register(write("add_generalization", "Add a generalization: \"from\" is the specific element (child), \"to\" the general one (parent). Both must have the same type. Visual Paradigm stores it parent -> child, so read-backs show from_model = parent.",
                "{'type':'object','properties':{" + DIAGRAM_ID + "," + ENDS + "},'required':['diagram_id','from','to'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().addRelationship(IModelElementFactory.MODEL_TYPE_GENERALIZATION, params)));

        registry.register(write("add_dependency", "Add a dependency: \"from\" is the client that depends, \"to\" the supplier.",
                "{'type':'object','properties':{" + DIAGRAM_ID + "," + ENDS + "},'required':['diagram_id','from','to'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().addRelationship(IModelElementFactory.MODEL_TYPE_DEPENDENCY, params)));

        registry.register(write("add_include", "Add an <<include>> between use cases: \"from\" is the base use case, \"to\" the included one.",
                "{'type':'object','properties':{" + DIAGRAM_ID + "," + ENDS + "},'required':['diagram_id','from','to'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().addRelationship(IModelElementFactory.MODEL_TYPE_INCLUDE, params)));

        registry.register(write("add_extend", "Add an <<extend>> between use cases: \"from\" is the extending use case, \"to\" the base use case it extends. Visual Paradigm stores it base -> extension, so read-backs show from_model = base.",
                "{'type':'object','properties':{" + DIAGRAM_ID + "," + ENDS + "},'required':['diagram_id','from','to'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().addRelationship(IModelElementFactory.MODEL_TYPE_EXTEND, params)));

        registry.register(write("set_element_bounds", "Move and/or resize a shape. Omitted values stay as they are.",
                "{'type':'object','properties':{" + DIAGRAM_ID + "," + ELEMENT_ID + ",'x':{'type':'integer'},'y':{'type':'integer'},'width':{'type':'integer'},'height':{'type':'integer'}},'required':['diagram_id','element_id'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().setBounds(params)));

        registry.register(write("set_element_style", "Set a shape's solid fill colour and/or an element's foreground (line) colour, as #RRGGBB.",
                "{'type':'object','properties':{" + DIAGRAM_ID + "," + ELEMENT_ID + ",'fill_color':{'type':'string'},'foreground_color':{'type':'string'}},'required':['diagram_id','element_id'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().setStyle(params)));

        registry.register(write("auto_layout", "Re-arrange a diagram with one of Visual Paradigm's layout algorithms. Moves every shape on the diagram.",
                "{'type':'object','properties':{" + DIAGRAM_ID + ",'layout':{'type':'string','enum':['auto','hierarchic','orthogonal','organic','tree','circular'],'default':'auto'}},'required':['diagram_id'],'additionalProperties':false}",
                params -> UmlWriter.forOpenProject().layout(Params.requireString(params, "diagram_id"), Params.oneOf("layout", Params.optionalString(params, "layout", "auto"), "auto", "hierarchic", "orthogonal", "organic", "tree", "circular"))));
    }

    private static SimpleTool read(String name, String description, String schema, ToolHandler handler) {
        return new SimpleTool(name, description, Params.schema(schema), handler);
    }

    private static SimpleTool write(String name, String description, String schema, ToolHandler handler) {
        return new SimpleTool(name, description, Params.schema(schema), UmlWriter.transactional(handler));
    }
}
