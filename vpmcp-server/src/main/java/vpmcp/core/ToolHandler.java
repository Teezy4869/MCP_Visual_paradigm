package vpmcp.core;

import com.google.gson.JsonObject;

/** The body of a {@link SimpleTool}. */
@FunctionalInterface
public interface ToolHandler {

    JsonObject handle(JsonObject params) throws McpToolException;
}
