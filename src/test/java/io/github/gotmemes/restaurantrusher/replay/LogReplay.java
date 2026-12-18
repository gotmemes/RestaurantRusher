package io.github.gotmemes.restaurantrusher.replay;

import io.github.gotmemes.restaurantrusher.core.CustomerTracker;
import io.github.gotmemes.restaurantrusher.core.Indicator;
import io.github.gotmemes.restaurantrusher.core.IndicatorKind;
import io.github.gotmemes.restaurantrusher.core.OrderBarParser;
import io.github.gotmemes.restaurantrusher.core.OrderCard;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Feeds a packet recording ({@code rr-data/recordings/rec-*.log}) to a {@link CustomerTracker} the
 * way the client would: entity state and chat as they arrive, then one {@code update} per distinct
 * timestamp. Format ({@code rr-data/README.md}): each timeline line is {@code %8.2f <event>}.
 *
 * <ul>
 *   <li>{@code + <desc>} spawn, {@code ~ <new desc> (was: <old desc>)} metadata change, {@code -
 *       <desc>} removal, where {@code <desc>} = {@code <type> #<id> @x,y,z [{<item> item_name="..."
 *       model=<item_model>}] [text="<plain>"] [scale=sx,sy,sz] ...} (scale left out at 1,1,1);
 *   <li>{@code chat[System]: <plain>};
 *   <li>{@code bossbar <key>: "<plain, glyphs as \\uXXXX>" json=... p=... <colour>} or {@code
 *       bossbar <key> removed}.
 * </ul>
 *
 * <p>The plain boss bar text has no colours; the parser splits track and fill by structure.
 */
public final class LogReplay {

  private static final Pattern LINE = Pattern.compile("^\\s*(-?\\d+\\.\\d+)\\s(.*)$");
  private static final Pattern DESC =
      Pattern.compile("^(\\S+) #(\\d+) @(-?[\\d.]+),(-?[\\d.]+),(-?[\\d.]+)");
  private static final Pattern MODEL = Pattern.compile("model=([a-z0-9_.-]+):([a-z0-9_/.-]+)");
  // Quoted strings use a possessive loop (*+): Java matches it without recursing per character, so
  // a 15,000-character Rush Hour boss bar line from RR Recorder doesn't overflow the stack.
  private static final Pattern TEXT = Pattern.compile("text=\"((?:[^\"\\\\]|\\\\.)*+)\"");
  private static final Pattern SCALE = Pattern.compile("scale=(-?[\\d.eE+-]+),");
  private static final Pattern BOSSBAR =
      Pattern.compile("^bossbar (\\S+?): \"((?:[^\"\\\\]|\\\\.)*+)\"");
  private static final Pattern BOSSBAR_REMOVED = Pattern.compile("^bossbar (\\S+) removed");
  private static final Pattern CHAT = Pattern.compile("^chat\\[[^]]*]: (.*)$");

  private final CustomerTracker tracker;
  private final Map<Integer, Indicator> entities = new LinkedHashMap<>();
  private final Map<String, String> bars = new HashMap<>();

  /** The order bar's cards as parsed for the latest tick. */
  private List<OrderCard> lastCards = List.of();

  /** Called with each tick's time after its update. */
  private Consumer<Double> afterTick = t -> {};

  private int lines;
  private int entityLines;
  private int barLines;
  private int chatLines;

  public LogReplay(CustomerTracker tracker) {
    this.tracker = tracker;
  }

  /** Calls {@code c} with each tick's time, right after the tracker's update for that tick. */
  public LogReplay afterTick(Consumer<Double> c) {
    this.afterTick = c;
    return this;
  }

  /** Replays {@code log} up to recording time {@code until} (seconds). */
  public void run(Path log, double until) throws IOException {
    boolean timeline = false;
    String current = null;
    double currentTime = 0;
    for (String raw : Files.readAllLines(log, StandardCharsets.UTF_8)) {
      if (!timeline) {
        if (raw.startsWith("# --- timeline")) {
          timeline = true;
        } else if (raw.startsWith("#   bossbar ")) {
          apply(raw.substring(4), 0); // bars already up when recording started
        } else if (raw.startsWith("# ") && DESC.matcher(raw.substring(2)).find()) {
          entity(raw.substring(2)); // entities already loaded
        }
        continue;
      }
      Matcher m = LINE.matcher(raw);
      if (!m.matches()) {
        continue;
      }
      String stamp = m.group(1);
      double t = Double.parseDouble(stamp);
      if (t > until) {
        break;
      }
      if (current != null && !current.equals(stamp)) {
        tick(currentTime);
      }
      current = stamp;
      currentTime = t;
      apply(m.group(2), t);
      lines++;
    }
    if (current != null) {
      tick(currentTime);
    }
  }

  private void tick(double t) {
    List<OrderCard> cards = List.of();
    boolean present = false;
    for (String plain : bars.values()) {
      int[] cps = plain.codePoints().toArray();
      if (OrderBarParser.hasCards(cps)) {
        List<OrderCard> parsed = OrderBarParser.parse(plain);
        if (!present || parsed.size() > cards.size()) {
          cards = parsed;
        }
        present = true;
      }
    }
    lastCards = cards;
    tracker.update(t, new ArrayList<>(entities.values()), cards, present);
    afterTick.accept(t);
  }

  private void apply(String event, double t) {
    if (event.startsWith("+ ") || event.startsWith("~ ")) {
      String desc = event.substring(2);
      int was = desc.indexOf("   (was: ");
      if (was >= 0) {
        desc = desc.substring(0, was);
      }
      entity(desc);
      entityLines++;
    } else if (event.startsWith("- ")) {
      Matcher d = DESC.matcher(event.substring(2));
      if (d.find()) {
        entities.remove(Integer.parseInt(d.group(2)));
      }
      entityLines++;
    } else if (event.startsWith("chat")) {
      Matcher c = CHAT.matcher(event);
      if (c.matches()) {
        tracker.onChat(c.group(1), t);
        chatLines++;
      }
    } else if (event.startsWith("bossbar ")) {
      Matcher removed = BOSSBAR_REMOVED.matcher(event);
      if (removed.find()) {
        bars.remove(removed.group(1));
        barLines++;
        return;
      }
      Matcher b = BOSSBAR.matcher(event);
      if (b.find()) {
        bars.put(b.group(1), unescape(b.group(2)));
        barLines++;
      }
    }
  }

  private void entity(String desc) {
    Matcher d = DESC.matcher(desc);
    if (!d.find()) {
      return;
    }
    String type = d.group(1).toLowerCase(Locale.ROOT).replace("_", "").replace("minecraft:", "");
    int id = Integer.parseInt(d.group(2));
    double x = Double.parseDouble(d.group(3));
    double y = Double.parseDouble(d.group(4));
    double z = Double.parseDouble(d.group(5));
    IndicatorKind kind = null;
    int number = -1;
    boolean glyph = false;
    if (type.contains("itemdisplay")) {
      Matcher m = MODEL.matcher(desc);
      if (m.find()) {
        kind = IndicatorKind.fromModel(m.group(1), m.group(2));
      }
    } else if (type.contains("textdisplay")) {
      Matcher m = TEXT.matcher(desc);
      if (m.find()) {
        String text = unescape(m.group(1));
        kind = IndicatorKind.fromText(text);
        number = IndicatorKind.orderTagNumber(text);
        glyph = true;
      }
    }
    if (kind == null) {
      entities.remove(id); // e.g. the item or text changed away from an indicator
      return;
    }
    Matcher s = SCALE.matcher(desc);
    double scaleX = s.find() ? Double.parseDouble(s.group(1)) : 1.0;
    entities.put(id, new Indicator(id, kind, x, y, z, scaleX > 0.01, number, glyph, scaleX));
  }

  /** {@code \\uXXXX}, {@code \\"} and {@code \\\\} escapes. */
  private static String unescape(String s) {
    StringBuilder sb = new StringBuilder(s.length());
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '\\' && i + 1 < s.length()) {
        char n = s.charAt(i + 1);
        if (n == 'u' && i + 6 <= s.length()) {
          sb.append((char) Integer.parseInt(s.substring(i + 2, i + 6), 16));
          i += 5;
          continue;
        }
        if (n == 'n') {
          sb.append('\n');
        } else {
          sb.append(n);
        }
        i++;
        continue;
      }
      sb.append(c);
    }
    return sb.toString();
  }

  /** Counts of what was read, to catch a format mismatch (a parser that reads nothing). */
  public String stats() {
    return lines
        + " lines, "
        + entityLines
        + " entity, "
        + barLines
        + " bossbar, "
        + chatLines
        + " chat";
  }

  /** Whether a seat-defining indicator (alert, bubble or mood) is shown right now. */
  public boolean anySeatIndicatorShown() {
    return entities.values().stream().anyMatch(i -> i.shown() && i.kind().definesSeat());
  }

  /** The cards the tracker got on the latest tick (read it from {@link #afterTick}). */
  public List<OrderCard> lastCards() {
    return lastCards;
  }

  public int entityLines() {
    return entityLines;
  }

  public int barLines() {
    return barLines;
  }

  public int chatLines() {
    return chatLines;
  }
}
