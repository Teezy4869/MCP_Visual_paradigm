package vpmcp.core;

import com.google.gson.JsonObject;

/** A tool assembled from a definition and a handler, so small tools need no class of their own. */
public final class SimpleTool implements McpTool {

    private final ToolDefinition definition;
    private final ToolHandler handler;

    public SimpleTool(String name, String description, JsonObject inputSchema, ToolHandler handler) {
        this.definition = new ToolDefinition(name, description, inputSchema);
        this.handler = handler;
    }

    @Override
    public ToolDefinition getDefinition() {
        return definition;
    }

    @Override
    public JsonObject execute(JsonObject params) throws McpToolException {
        return handler.handle(params);
    }
}
