package com.arstudio.servlet;

import com.arstudio.backend.db.CatalogObjectEntity;
import com.arstudio.backend.db.PlacedObjectEntity;
import com.arstudio.backend.db.SceneEntity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Zero-dependency JSON serializer and recursive-descent parser for AR Studio Servlets.
 * Handles arbitrary JSON object nesting, arrays, numeric types, booleans, and escape sequences.
 */
public final class JsonUtil {

    private JsonUtil() {}

    public static String escape(String input) {
        if (input == null) return "";
        StringBuilder out = new StringBuilder(input.length() + 8);
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '"' -> out.append("\\\"");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    public static String sceneToJson(SceneEntity s) {
        StringBuilder sb = new StringBuilder();
        sb.append('{')
          .append("\"id\":").append(s.getId()).append(',')
          .append("\"sceneName\":\"").append(escape(s.getSceneName())).append("\",")
          .append("\"description\":\"").append(escape(s.getDescription())).append("\",")
          .append("\"platform\":\"").append(escape(s.getPlatform())).append("\",")
          .append("\"createdAt\":").append(s.getCreatedAt()).append(',')
          .append("\"updatedAt\":").append(s.getUpdatedAt()).append(',')
          .append("\"timestamp\":").append(s.getUpdatedAt()).append(',')
          .append("\"objectCount\":").append(s.getObjectCount()).append(',')
          .append("\"objects\":[");
        List<PlacedObjectEntity> objects = s.getObjects();
        for (int i = 0; i < objects.size(); i++) {
            if (i > 0) sb.append(',');
            PlacedObjectEntity o = objects.get(i);
            sb.append('{')
              .append("\"id\":").append(o.getId()).append(',')
              .append("\"sceneId\":").append(o.getSceneId()).append(',')
              .append("\"objectType\":\"").append(escape(o.getObjectType())).append("\",")
              .append("\"objectName\":\"").append(escape(o.getObjectName())).append("\",")
              .append("\"posX\":").append(o.getPosX()).append(',')
              .append("\"posY\":").append(o.getPosY()).append(',')
              .append("\"posZ\":").append(o.getPosZ()).append(',')
              .append("\"rotX\":").append(o.getRotX()).append(',')
              .append("\"rotY\":").append(o.getRotY()).append(',')
              .append("\"rotZ\":").append(o.getRotZ()).append(',')
              .append("\"scaleX\":").append(o.getScaleX()).append(',')
              .append("\"scaleY\":").append(o.getScaleY()).append(',')
              .append("\"scaleZ\":").append(o.getScaleZ()).append(',')
              .append("\"scale\":").append(o.getScaleX()).append(',')
              .append("\"materialColor\":\"").append(escape(o.getMaterialColor())).append("\"")
              .append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    public static String scenesToJson(List<SceneEntity> scenes) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"count\":").append(scenes.size()).append(",\"scenes\":[");
        for (int i = 0; i < scenes.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(sceneToJson(scenes.get(i)));
        }
        sb.append("]}");
        return sb.toString();
    }

    public static String catalogToJson(List<CatalogObjectEntity> catalog) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"count\":").append(catalog.size()).append(",\"objects\":[");
        for (int i = 0; i < catalog.size(); i++) {
            if (i > 0) sb.append(',');
            CatalogObjectEntity c = catalog.get(i);
            sb.append('{')
              .append("\"id\":").append(c.getId()).append(',')
              .append("\"type\":\"").append(escape(c.getObjectType())).append("\",")
              .append("\"name\":\"").append(escape(c.getObjectName())).append("\",")
              .append("\"description\":\"").append(escape(c.getDescription())).append("\",")
              .append("\"defaultColor\":\"").append(escape(c.getDefaultColor())).append("\",")
              .append("\"triangles\":").append(c.getTriangles()).append(',')
              .append("\"compound\":").append(c.isCompound()).append(',')
              .append(String.format(Locale.US, "\"boundingVolumeM3\":%.5f", c.getBoundingVolumeM3()))
              .append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException("Empty JSON payload");
        }
        Parser parser = new Parser(json);
        Object root = parser.parseValue();
        parser.skipWhitespace();
        if (parser.hasMore()) {
            throw new IllegalArgumentException("Unexpected trailing JSON content");
        }
        if (!(root instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("JSON root must be an object");
        }
        return (Map<String, Object>) root;
    }

    public static String getString(Map<String, Object> map, String key, String defaultVal) {
        Object val = map.get(key);
        return val == null ? defaultVal : String.valueOf(val);
    }

    public static float getFloat(Map<String, Object> map, String key, float defaultVal) {
        Object val = map.get(key);
        if (val instanceof Number num) {
            return num.floatValue();
        }
        if (val instanceof String s && !s.isBlank()) {
            return Float.parseFloat(s);
        }
        return defaultVal;
    }

    private static final class Parser {
        private final String src;
        private int pos = 0;

        Parser(String src) {
            this.src = src;
        }

        boolean hasMore() {
            return pos < src.length();
        }

        void skipWhitespace() {
            while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) {
                pos++;
            }
        }

        Object parseValue() {
            skipWhitespace();
            if (pos >= src.length()) {
                throw new IllegalArgumentException("Unexpected end of JSON");
            }
            char ch = src.charAt(pos);
            return switch (ch) {
                case '{' -> parseMap();
                case '[' -> parseList();
                case '"' -> parseString();
                case 't', 'f' -> parseBoolean();
                case 'n' -> parseNull();
                default -> parseNumber();
            };
        }

        private Map<String, Object> parseMap() {
            pos++; // '{'
            Map<String, Object> map = new LinkedHashMap<>();
            skipWhitespace();
            if (pos < src.length() && src.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipWhitespace();
                if (pos >= src.length() || src.charAt(pos) != '"') {
                    throw new IllegalArgumentException("Expected JSON string key at index " + pos);
                }
                String key = parseString();
                skipWhitespace();
                expect(':');
                Object value = parseValue();
                map.put(key, value);
                skipWhitespace();
                if (pos >= src.length()) throw new IllegalArgumentException("Unterminated JSON object");
                char next = src.charAt(pos++);
                if (next == '}') return map;
                if (next != ',') throw new IllegalArgumentException("Expected ',' or '}' at index " + (pos - 1));
            }
        }

        private List<Object> parseList() {
            pos++; // '['
            List<Object> list = new ArrayList<>();
            skipWhitespace();
            if (pos < src.length() && src.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(parseValue());
                skipWhitespace();
                if (pos >= src.length()) throw new IllegalArgumentException("Unterminated JSON array");
                char next = src.charAt(pos++);
                if (next == ']') return list;
                if (next != ',') throw new IllegalArgumentException("Expected ',' or ']' at index " + (pos - 1));
            }
        }

        private String parseString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < src.length()) {
                char c = src.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (pos >= src.length()) throw new IllegalArgumentException("Invalid JSON escape");
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"', '\\', '/' -> sb.append(esc);
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (pos + 4 > src.length()) throw new IllegalArgumentException("Invalid unicode escape");
                            sb.append((char) Integer.parseInt(src.substring(pos, pos + 4), 16));
                            pos += 4;
                        }
                        default -> throw new IllegalArgumentException("Unsupported escape \\" + esc);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated JSON string");
        }

        private Boolean parseBoolean() {
            if (src.startsWith("true", pos)) {
                pos += 4;
                return Boolean.TRUE;
            }
            if (src.startsWith("false", pos)) {
                pos += 5;
                return Boolean.FALSE;
            }
            throw new IllegalArgumentException("Invalid boolean at index " + pos);
        }

        private Object parseNull() {
            if (src.startsWith("null", pos)) {
                pos += 4;
                return null;
            }
            throw new IllegalArgumentException("Invalid null at index " + pos);
        }

        private Double parseNumber() {
            int start = pos;
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (Character.isDigit(c) || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') {
                    pos++;
                } else {
                    break;
                }
            }
            if (start == pos) throw new IllegalArgumentException("Invalid JSON token at index " + pos);
            return Double.valueOf(src.substring(start, pos));
        }

        private void expect(char expected) {
            if (pos >= src.length() || src.charAt(pos) != expected) {
                throw new IllegalArgumentException("Expected '" + expected + "' at index " + pos);
            }
            pos++;
        }
    }
}
