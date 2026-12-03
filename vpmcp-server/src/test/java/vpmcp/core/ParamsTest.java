package vpmcp.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.Color;
import org.junit.jupiter.api.Test;

class ParamsTest {

    private static JsonObject json(String singleQuoted) {
        return JsonParser.parseString(singleQuoted.replace('\'', '"')).getAsJsonObject();
    }

    @Test
    void requireStringRejectsMissingBlankAndNonString() throws McpToolException {
        assertEquals("Customer", Params.requireString(json("{'n':' Customer '}"), "n"));
        assertThrows(McpToolException.class, () -> Params.requireString(json("{}"), "n"));
        assertThrows(McpToolException.class, () -> Params.requireString(json("{'n':'  '}"), "n"));
        assertThrows(McpToolException.class, () -> Params.requireString(json("{'n':5}"), "n"));
    }

    @Test
    void optionalIntAcceptsWholeNumbersOnly() throws McpToolException {
        assertEquals(200, Params.optionalInt(json("{'x':200}"), "x"));
        assertNull(Params.optionalInt(json("{}"), "x"));
        assertThrows(McpToolException.class, () -> Params.optionalInt(json("{'x':1.5}"), "x"));
        assertThrows(McpToolException.class, () -> Params.optionalInt(json("{'x':'10'}"), "x"));
        assertThrows(McpToolException.class, () -> Params.optionalInt(json("{'x':99999999}"), "x"));
    }

    @Test
    void oneOfNormalisesCaseAndRejectsUnknown() throws McpToolException {
        assertEquals("private", Params.oneOf("visibility", "Private", "public", "private"));
        McpToolException failure = assertThrows(McpToolException.class, () -> Params.oneOf("visibility", "friend", "public", "private"));
        assertTrue(failure.getMessage().contains("friend"));
    }

    @Test
    void objectArrayRejectsNonObjectItems() throws McpToolException {
        assertEquals(0, Params.objectArray(json("{}"), "a").size());
        assertEquals(2, Params.objectArray(json("{'a':[{},{}]}"), "a").size());
        assertThrows(McpToolException.class, () -> Params.objectArray(json("{'a':[{},1]}"), "a"));
        assertThrows(McpToolException.class, () -> Params.objectArray(json("{'a':{}}"), "a"));
    }

    @Test
    void hexColorParsesOnlyRrggbb() throws McpToolException {
        assertEquals(new Color(0xFF, 0xCC, 0x00), Params.hexColor("c", "#FFcc00"));
        assertThrows(McpToolException.class, () -> Params.hexColor("c", "red"));
        assertThrows(McpToolException.class, () -> Params.hexColor("c", "#FFF"));
    }

    @Test
    void optionalBooleanRejectsStrings() throws McpToolException {
        assertTrue(Params.optionalBoolean(json("{}"), "b", true));
        assertThrows(McpToolException.class, () -> Params.optionalBoolean(json("{'b':'yes'}"), "b", true));
    }

    @Test
    void schemaConvertsSingleQuotes() {
        assertEquals("object", Params.schema("{'type':'object'}").get("type").getAsString());
    }
}
