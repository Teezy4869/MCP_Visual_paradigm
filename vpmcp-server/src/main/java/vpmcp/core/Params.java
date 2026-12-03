package vpmcp.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Validation of tool arguments. Free of Visual Paradigm types so it can be unit tested. */
public final class Params {

    private Params() {
    }

    /** Parses a JSON Schema written with single quotes, which keeps schemas readable in Java strings. */
    public static JsonObject schema(String singleQuotedJson) {
        return JsonParser.parseString(singleQuotedJson.replace('\'', '"')).getAsJsonObject();
    }

    public static String requireString(JsonObject params, String name) throws McpToolException {
        JsonElement value = params.get(name);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString() || value.getAsString().trim().isEmpty()) {
            throw new McpToolException("\"" + name + "\" is required and must be a non-empty string.");
        }
        return value.getAsString().trim();
    }

    public static String optionalString(JsonObject params, String name, String fallback) throws McpToolException {
        JsonElement value = params.get(name);
        if (value == null || value.isJsonNull()) {
            return fallback;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new McpToolException("\"" + name + "\" must be a string.");
        }
        String text = value.getAsString().trim();
        return text.isEmpty() ? fallback : text;
    }

    public static Integer optionalInt(JsonObject params, String name) throws McpToolException {
        JsonElement value = params.get(name);
        if (value == null || value.isJsonNull()) {
            return null;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new McpToolException("\"" + name + "\" must be a number.");
        }
        double number = value.getAsDouble();
        if (number != Math.rint(number) || Math.abs(number) > 1_000_000) {
            throw new McpToolException("\"" + name + "\" must be an integer between -1000000 and 1000000.");
        }
        return (int) number;
    }

    public static int requireInt(JsonObject params, String name) throws McpToolException {
        Integer value = optionalInt(params, name);
        if (value == null) {
            throw new McpToolException("\"" + name + "\" is required and must be an integer.");
        }
        return value;
    }

    public static boolean optionalBoolean(JsonObject params, String name, boolean fallback) throws McpToolException {
        JsonElement value = params.get(name);
        if (value == null || value.isJsonNull()) {
            return fallback;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new McpToolException("\"" + name + "\" must be true or false.");
        }
        return value.getAsBoolean();
    }

    public static JsonObject optionalObject(JsonObject params, String name) throws McpToolException {
        JsonElement value = params.get(name);
        if (value == null || value.isJsonNull()) {
            return null;
        }
        if (!value.isJsonObject()) {
            throw new McpToolException("\"" + name + "\" must be an object.");
        }
        return value.getAsJsonObject();
    }

    /** Every item must be an object; a missing array is treated as empty. */
    public static List<JsonObject> objectArray(JsonObject params, String name) throws McpToolException {
        List<JsonObject> items = new ArrayList<>();
        JsonElement value = params.get(name);
        if (value == null || value.isJsonNull()) {
            return items;
        }
        if (!value.isJsonArray()) {
            throw new McpToolException("\"" + name + "\" must be an array of objects.");
        }
        JsonArray array = value.getAsJsonArray();
        for (int i = 0; i < array.size(); i++) {
            if (!array.get(i).isJsonObject()) {
                throw new McpToolException("\"" + name + "[" + i + "]\" must be an object.");
            }
            items.add(array.get(i).getAsJsonObject());
        }
        return items;
    }

    /** Returns the value lower-cased if it is one of {@code allowed}, otherwise fails listing the choices. */
    public static String oneOf(String name, String value, String... allowed) throws McpToolException {
        String normalised = value.trim().toLowerCase();
        for (String candidate : allowed) {
            if (candidate.equals(normalised)) {
                return candidate;
            }
        }
        throw new McpToolException("\"" + name + "\" must be one of " + Arrays.toString(allowed) + ", got \"" + value + "\".");
    }

    public static Color hexColor(String name, String value) throws McpToolException {
        String text = value.trim();
        if (!text.matches("#[0-9A-Fa-f]{6}")) {
            throw new McpToolException("\"" + name + "\" must be a colour like \"#FFCC00\", got \"" + value + "\".");
        }
        return new Color(Integer.parseInt(text.substring(1), 16));
    }
}
