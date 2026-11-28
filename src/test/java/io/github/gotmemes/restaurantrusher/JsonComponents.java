package io.github.gotmemes.restaurantrusher;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Flattens a text-component JSON (as the server sends it) into code points with each one's colour,
 * the same shape {@code OrderBarReader} builds from a live {@code Component}: colour is inherited
 * from the parent unless a child sets its own.
 */
public final class JsonComponents {

  public record Flat(int[] codePoints, int[] colours, boolean hudLeft) {}

  private JsonComponents() {}

  public static Flat resource(String path) throws IOException {
    try (InputStream in = JsonComponents.class.getResourceAsStream(path)) {
      if (in == null) {
        throw new IOException("missing test resource " + path);
      }
      return flatten(new String(in.readAllBytes(), StandardCharsets.UTF_8));
    }
  }

  public static Flat flatten(String json) {
    List<int[]> out = new ArrayList<>();
    boolean[] hudLeft = {false};
    walk(JsonParser.parseString(json), -1, null, out, hudLeft);
    int[] cps = new int[out.size()];
    int[] colours = new int[out.size()];
    for (int i = 0; i < out.size(); i++) {
      cps[i] = out.get(i)[0];
      colours[i] = out.get(i)[1];
    }
    return new Flat(cps, colours, hudLeft[0]);
  }

  private static void walk(
      JsonElement e, int colour, String font, List<int[]> out, boolean[] hudLeft) {
    if (e.isJsonPrimitive()) {
      emit(e.getAsString(), colour, font, out, hudLeft);
      return;
    }
    if (e.isJsonArray()) {
      for (JsonElement child : (JsonArray) e) {
        walk(child, colour, font, out, hudLeft);
      }
      return;
    }
    JsonObject o = e.getAsJsonObject();
    int c = o.has("color") ? colour(o.get("color").getAsString()) : colour;
    String f = o.has("font") ? o.get("font").getAsString() : font;
    if (o.has("text")) {
      emit(o.get("text").getAsString(), c, f, out, hudLeft);
    }
    if (o.has("extra")) {
      walk(o.get("extra"), c, f, out, hudLeft);
    }
  }

  private static void emit(
      String text, int colour, String font, List<int[]> out, boolean[] hudLeft) {
    if (!text.isEmpty() && "rr:hud_left".equals(font)) {
      hudLeft[0] = true;
    }
    text.codePoints().forEach(cp -> out.add(new int[] {cp, colour}));
  }

  private static int colour(String s) {
    if (s.startsWith("#")) {
      return Integer.parseInt(s.substring(1), 16);
    }
    return switch (s) {
      case "white" -> 0xFFFFFF;
      case "black" -> 0x000000;
      default -> -1;
    };
  }
}
