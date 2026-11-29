package com.arstudio.servlet;

import com.arstudio.backend.db.PlacedObjectEntity;
import com.arstudio.backend.db.SceneEntity;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight zero-dependency JSON serialization and parsing utility for AR Studio Servlets.
 */
public final class JsonUtil {

    private JsonUtil() {}

    public static String escape(String input) {
        if (input == null) return "";
        return input.replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "\\n")
                    .replace("\r", "\\r")
                    .replace("\t", "\\t");
    }

    public static String sceneToJson(SceneEntity s) {
        StringBuilder sb = new StringBuilder();
        sb.append('{')
          .append("\"id\":").append(s.getId()).append(',')
          .append("\"sceneName\":\"").append(escape(s.getSceneName())).append("\",")
          .append("\"platform\":\"").append(escape(s.getPlatform())).append("\",")
          .append("\"timestamp\":").append(s.getTimestamp()).append(',')
          .append("\"objectCount\":").append(s.getObjectCount()).append(',')
          .append("\"objects\":[");
        List<PlacedObjectEntity> objects = s.getObjects();
        for (int i = 0; i < objects.size(); i++) {
            if (i > 0) sb.append(',');
            PlacedObjectEntity o = objects.get(i);
            sb.append('{')
              .append("\"id\":").append(o.getId()).append(',')
              .append("\"objectType\":\"").append(escape(o.getObjectType())).append("\",")
              .append("\"posX\":").append(o.getPosX()).append(',')
              .append("\"posY\":").append(o.getPosY()).append(',')
              .append("\"posZ\":").append(o.getPosZ()).append(',')
              .append("\"rotY\":").append(o.getRotY()).append(',')
              .append("\"scale\":").append(o.getScale())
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

    public static String extractStringField(String json, String fieldName) {
        if (json == null) return null;
        Pattern p = Pattern.compile("\"" + Pattern.quote(fieldName) + "\"\\s*:\\s*\"([^\"]*)\"");
        Matcher m = p.matcher(json);
        return m.find() ? m.group(1) : null;
    }

    public static Float extractFloatField(String json, String fieldName, float defaultVal) {
        if (json == null) return defaultVal;
        Pattern p = Pattern.compile("\"" + Pattern.quote(fieldName) + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)");
        Matcher m = p.matcher(json);
        return m.find() ? Float.parseFloat(m.group(1)) : defaultVal;
    }
}
