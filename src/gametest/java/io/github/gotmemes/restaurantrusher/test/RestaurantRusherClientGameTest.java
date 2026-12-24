package io.github.gotmemes.restaurantrusher.test;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gotmemes.restaurantrusher.RestaurantRusherClient;
import io.github.gotmemes.restaurantrusher.config.AlertSound;
import io.github.gotmemes.restaurantrusher.config.ArrowStyle;
import io.github.gotmemes.restaurantrusher.config.RestaurantRusherConfig;
import io.github.gotmemes.restaurantrusher.config.TextEffect;
import io.github.gotmemes.restaurantrusher.core.CustomerView;
import io.github.gotmemes.restaurantrusher.core.Dish;
import io.github.gotmemes.restaurantrusher.core.Indicator;
import io.github.gotmemes.restaurantrusher.core.IndicatorKind;
import io.github.gotmemes.restaurantrusher.core.OrderBarParser;
import io.github.gotmemes.restaurantrusher.core.Phase;
import io.github.gotmemes.restaurantrusher.core.TrackerSnapshot;
import io.github.gotmemes.restaurantrusher.core.Urgency;
import io.github.gotmemes.restaurantrusher.core.UrgencyColours;
import io.github.gotmemes.restaurantrusher.game.ChefLocator;
import io.github.gotmemes.restaurantrusher.game.IndicatorScanner;
import io.github.gotmemes.restaurantrusher.game.OrderBarReader;
import io.github.gotmemes.restaurantrusher.game.PlateReader;
import io.github.gotmemes.restaurantrusher.hud.CustomerListHud;
import io.github.gotmemes.restaurantrusher.render.ArrowHud;
import io.github.gotmemes.restaurantrusher.render.LabelStyle;
import io.github.gotmemes.restaurantrusher.render.MarkerPainter;
import io.github.gotmemes.restaurantrusher.util.AlertSounds;
import io.github.gotmemes.restaurantrusher.util.PlayerFonts;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.server.bossevents.CustomBossEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.polyfrost.compose.mc.McGlyphs;
import org.polyfrost.compose.render.PolyColor;
import org.polyfrost.oneconfig.api.config.v1.ConfigManager;
import org.polyfrost.oneconfig.api.hud.v1.HudManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * End-to-end in a real client: Restaurant Rush-style seat indicators, toggled by scale (seats A and
 * C as the December 2026 {@code text_display} glyphs, seat B as the older paper {@code
 * item_display}s with {@code rr:} item models), an order boss bar in font {@code rr:hud_left}, and
 * the completion chat.
 *
 * <p>Third person first, as Mineplex builds it: an overhead camera rig ({@code item_display}, pitch
 * 62 looking +z) that the player spectates, and a chef root (the rig's id + 1, with 7 parts) 8
 * blocks below and 4.25 ahead.
 *
 * <ul>
 *   <li>Seat A, 10 blocks behind: below the screen, in front of the camera plane → bottom arrow.
 *   <li>Seat B, ahead: on screen → a label over it.
 *   <li>Seat C, 25 blocks behind: behind the camera plane → still a bottom arrow.
 * </ul>
 *
 * <p>Then first person: the player stops spectating, so the camera is the player, and the arrows
 * sit on a ring around the crosshair pointing the way to turn, whatever the pitch.
 *
 * <p>Assertions read the tracker snapshot and the markers {@link ArrowHud} drew in the last frame;
 * the screenshots are for judging the look.
 */
public final class RestaurantRusherClientGameTest implements FabricClientGameTest {

  private static final Logger LOGGER =
      LoggerFactory.getLogger(RestaurantRusherClient.MOD_NAME + " GameTest");

  private static final double EYE_X = 0.5;
  private static final double EYE_Z = 0.5;
  private static final int FEET_Y = 100;
  private static final double SEAT_Y = 93;

  private record Seat(String tag, double x, double z) {}

  private static final Seat A = new Seat("rr_a", 0.5, -9.5);
  private static final Seat B = new Seat("rr_b", 2.0, 6.0);
  private static final Seat C = new Seat("rr_c", 0.5, -25.0);

  /** Behind seat B as seen from the player, a touch to the side, so their labels overlap. */
  private static final Seat D = new Seat("rr_d", 4.1, 12.6);

  /** Vanilla's hotbar, in GUI pixels. */
  private static final int HOTBAR_WIDTH = 182;

  private static final int HOTBAR_HEIGHT = 22;

  private static final int MAGENTA = 0xFFFF00FF;

  @Override
  public void runTest(ClientGameTestContext context) {
    context.runOnClient(mc -> mc.options.pauseOnLostFocus = false);

    try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
      TestServerContext server = singleplayer.getServer();
      run(server, "gamerule advance_time false");
      run(server, "gamemode spectator @a");
      run(server, String.format(Locale.ROOT, "tp @a %s %d %s 0 62", EYE_X, FEET_Y, EYE_Z));
      singleplayer.getConnection().waitForChunksRender();
      context.waitTicks(20);
      summonRig(server);
      context.waitTicks(5);
      run(server, "spectate @e[tag=rr_rig,limit=1] @a[limit=1]");
      context.waitTicks(5);
      expect(
          context.computeOnClient(mc -> ChefLocator.ownChef(mc) != null),
          "the camera is on the rig and the chef root is found");

      summonSeat(server, A, true);
      summonSeat(server, B, false);
      summonSeat(server, C, true);
      context.waitTicks(10);
      checkWaiting(context);
      checkColours(context);
      checkOffScreenArrows(context);

      // A's order is taken and placed: alert off, mood and order tag #1 on, card #1 on the bar.
      setScale(server, A, "alert", 0);
      setScale(server, A, "mood", 0.26f);
      summonOrderTag(server, A, 1);
      server.runOnServer(srv -> {
        CustomBossEvent bar =
            srv.getCustomBossEvents()
                .create(
                    RandomSource.create(),
                    Identifier.fromNamespaceAndPath(RestaurantRusherClient.MOD_ID, "orders"),
                    orderBar(1, 34));
        bar.setPlayers(srv.getPlayerList().getPlayers());
      });
      context.waitTicks(10);
      checkOrdered(context);
      checkHeldPlate(context, server);
      // The mood glyph is swapped as the order ages: still the same ordered seat.
      setMoodGlyph(server, A, 0xE004);
      context.waitTicks(3);
      CustomerView aged = seat(snapshot(context), A);
      expect(
          aged.phase() == Phase.ORDERED && aged.mood() == IndicatorKind.MOOD_NEUTRAL,
          "seat A's mood turned neutral: " + aged);
      checkStyles(context);

      // Served: mood off, "+17s" over the seat, and the completion chat.
      setScale(server, A, "mood", 0);
      run(
          server,
          String.format(
              Locale.ROOT,
              "summon minecraft:text_display %s %s %s {Tags:[\"%s_served\"],text:\"+17s\",%s}",
              A.x,
              SEAT_Y + 0.05,
              A.z,
              A.tag,
              transformation(1.2f)));
      server.runOnServer(srv ->
          srv.getPlayerList()
              .broadcastSystemMessage(
                  Component.literal("Game> Order #1 completed. +17 seconds"), false));
      context.waitTicks(5);
      run(server, "kill @e[tag=" + A.tag + "]");
      run(server, "kill @e[tag=" + A.tag + "_served]");
      context.waitTicks(5);
      TrackerSnapshot afterServe = snapshot(context);
      expect(
          afterServe.customers().size() == 2, "served customer is gone: " + afterServe.customers());

      checkFirstPerson(context, server);
      checkCarriedInFirstPerson(context, server);
      checkOverlap(context, server);
      checkUnderVanillaHud(context, server);
      checkHiddenUnderF1(context);
      checkCommandToggle(context);
      checkMasterToggle(context);
      checkSilentWhileOff(context, server);
      checkHiddenIcons(context, server);
      checkConfigCommand(context);
      checkAlertSounds(context);
    }
  }

  // --- checks --------------------------------------------------------------------------------

  private static void checkWaiting(ClientGameTestContext context) {
    TrackerSnapshot snap = snapshot(context);
    expect(snap.active(), "seated customers make the round active");
    expect(snap.customers().size() == 3, "three customers: " + snap.customers());
    for (CustomerView c : snap.customers()) {
      expect(c.phase() == Phase.WAITING, "waiting to order: " + c);
    }
    List<ArrowHud.Drawn> frame = frame(context);
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_00_waiting");
    int guiHeight = context.computeOnClient(mc -> mc.getWindow().getGuiScaledHeight());
    expect(frame.size() == 3, "three markers drawn: " + frame);
    int onScreen = 0;
    for (ArrowHud.Drawn d : frame) {
      int seconds = Integer.parseInt(d.text().replace("s", ""));
      expect(seconds >= 27 && seconds <= 30, "fresh 30 s countdown: " + d);
      if (d.onScreen()) {
        onScreen++;
      } else {
        expect(
            d.y() > guiHeight * 0.8f,
            "arrow on the bottom edge: " + d + " (gui height " + guiHeight + ")");
        expect(Math.abs(d.angle() - Math.PI / 2) < 0.6, "arrow points down: " + d);
      }
    }
    expect(onScreen == 1, "only seat B is on screen: " + frame);
  }

  private static CustomerView seat(TrackerSnapshot snap, Seat s) {
    return snap.customers().stream()
        .filter(c -> Math.abs(c.z() - s.z) < 0.3 && Math.abs(c.x() - s.x) < 0.3)
        .findFirst()
        .orElseThrow(() -> new AssertionError(s.tag + " missing: " + snap.customers()));
  }

  /** The colour pickers colour the markers, alpha included (fresh countdowns are green). */
  private static void checkColours(ClientGameTestContext context) {
    int picked = 0x80FF00FF;
    context.runOnClient(mc -> RestaurantRusherConfig.greenColor = new PolyColor(picked));
    List<ArrowHud.Drawn> frame = frame(context);
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_07_colour_picker");
    context.runOnClient(
        mc -> RestaurantRusherConfig.greenColor = new PolyColor(UrgencyColours.DEFAULT.green()));
    expect(
        frame.size() == 3 && frame.stream().allMatch(d -> d.argb() == picked),
        "every fresh marker takes the picked green, alpha included: " + frame);
  }

  /**
   * "Show Off-Screen Arrows For" by urgency in third person: the fresh countdowns are all green, so
   * without Green, A's and C's edge arrows go and B's seat label stays.
   */
  private static void checkOffScreenArrows(ClientGameTestContext context) {
    int b = seat(snapshot(context), B).seatId();
    pickArrows(context, false, true, true, false, false);
    List<ArrowHud.Drawn> notGreen = frame(context);
    expect(
        notGreen.size() == 1 && notGreen.get(0).seatId() == b && notGreen.get(0).onScreen(),
        "Yellow and Red keep only seat B's label while everyone is green: " + notGreen);
    pickArrows(context, false, false, false, false, false);
    List<ArrowHud.Drawn> none = frame(context);
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_07b_no_edge_arrows");
    expect(
        none.size() == 1 && none.get(0).seatId() == b && none.get(0).onScreen(),
        "nothing picked keeps only seat B's label: " + none);
    pickArrows(context, true, false, false, false, false);
    List<ArrowHud.Drawn> green = frame(context);
    expect(green.size() == 3, "Green alone draws all three: " + green);
    pickArrows(context, true, true, true, true, true);
  }

  /** {@code picked}: green, yellow, red, matching orders, new customers. */
  private static void pickArrows(ClientGameTestContext context, boolean... picked) {
    context.runOnClient(mc -> RestaurantRusherConfig.arrowsFor = picked);
  }

  /**
   * Every listed urgency sound is a loaded sound event and plays; a custom id plays by its bare
   * path; an unknown custom id plays nothing and, from "Test Sound", shows an error toast.
   */
  private static void checkAlertSounds(ClientGameTestContext context) {
    for (AlertSound sound : AlertSound.values()) {
      if (sound == AlertSound.CUSTOM) {
        continue;
      }
      context.runOnClient(mc -> RestaurantRusherConfig.urgencySound = sound);
      expect(context.computeOnClient(mc -> AlertSounds.play(false)), sound + " plays");
    }
    context.runOnClient(mc -> {
      RestaurantRusherConfig.urgencySound = AlertSound.CUSTOM;
      RestaurantRusherConfig.customSoundId = " block.note_block.harp ";
    });
    expect(context.computeOnClient(mc -> AlertSounds.play(false)), "a custom bare id plays");
    context.runOnClient(mc -> RestaurantRusherConfig.customSoundId = "restaurantrusher:nope");
    expect(!context.computeOnClient(mc -> AlertSounds.play(true)), "an unknown id plays nothing");
    context.waitTicks(10); // the toast slides in
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_10_unknown_sound_toast");
    context.runOnClient(mc -> {
      RestaurantRusherConfig.urgencySound = AlertSound.PLING;
      RestaurantRusherConfig.customSoundId = "";
    });
  }

  /**
   * First person: the camera is the player. Seat B (south) and seat C (north) are off screen to
   * either side while facing west, so each gets a ring arrow at the ring's radius, B's on the left
   * and C's on the right, also looking straight up. Looking almost straight down, B (5.7 blocks
   * away, 8.6 below) comes into view and gets its seat label; C stays on the right. B's label,
   * about 10 blocks from the eye, is drawn larger than Label Size, and at exactly Label Size with
   * "Scale Labels By Distance" off; C's ring label is never scaled. With nothing picked in "Show
   * Off-Screen Arrows For", only B's seat label is left there.
   */
  private static void checkFirstPerson(ClientGameTestContext context, TestServerContext server) {
    run(server, "execute as @a run spectate");
    for (int pitch : new int[] {30, -80, 85}) {
      run(server, String.format(Locale.ROOT, "tp @a %s %d %s 90 %d", EYE_X, FEET_Y, EYE_Z, pitch));
      context.waitTicks(10);
      expect(
          context.computeOnClient(mc -> mc.getCameraEntity() == mc.player),
          "the camera is the player");
      List<ArrowHud.Drawn> frame = frame(context);
      context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_08_first_person_pitch_" + pitch);
      expect(
          context.computeOnClient(mc -> ArrowHud.INSTANCE.lastFrameRing()),
          "first person draws the ring");
      float cx = context.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth() / 2f);
      float cy = context.computeOnClient(mc -> mc.getWindow().getGuiScaledHeight() / 2f);
      int ring = RestaurantRusherConfig.ringRadius;
      expect(frame.size() == 2, "two markers at pitch " + pitch + ": " + frame);
      TrackerSnapshot snap = snapshot(context);
      int b = seat(snap, B).seatId();
      int c = seat(snap, C).seatId();
      expect(
          frame.stream().anyMatch(d -> d.seatId() == c && !d.onScreen()),
          "seat C (25 blocks north) is off screen at pitch " + pitch + ": " + frame);
      expect(
          pitch == 85 || frame.stream().noneMatch(ArrowHud.Drawn::onScreen),
          "both off screen at pitch " + pitch + ": " + frame);
      for (ArrowHud.Drawn d : frame) {
        if (d.onScreen()) {
          continue;
        }
        expect(
            Math.abs(Math.hypot(d.x() - cx, d.y() - cy) - ring) < 2,
            "on the ring (radius " + ring + " around " + cx + ", " + cy + "): " + d);
        if (d.seatId() == b) {
          expect(
              d.x() < cx - ring * 0.7f, "seat B (south) on the left at pitch " + pitch + ": " + d);
        } else if (d.seatId() == c) {
          expect(
              d.x() > cx + ring * 0.7f, "seat C (north) on the right at pitch " + pitch + ": " + d);
        }
      }
    }

    // Still at pitch 85: B on screen, C off it.
    float size = RestaurantRusherConfig.labelScale;
    int b = seat(snapshot(context), B).seatId();
    List<ArrowHud.Drawn> scaled = frame(context);
    expect(
        scaled.stream().allMatch(d -> d.onScreen() == (d.seatId() == b))
            && scaled.stream()
                .allMatch(d -> d.onScreen() ? d.scale() > size + 0.04f : d.scale() == size),
        "with distance scaling, B's seat label (~10 blocks) is larger than Label Size "
            + size
            + " and C's ring label isn't scaled: "
            + scaled);
    context.runOnClient(mc -> RestaurantRusherConfig.scaleLabelsByDistance = false);
    List<ArrowHud.Drawn> unscaled = frame(context);
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_09_first_person_unscaled");
    context.runOnClient(mc -> RestaurantRusherConfig.scaleLabelsByDistance = true);
    expect(
        unscaled.size() == 2 && unscaled.stream().allMatch(d -> d.scale() == size),
        "without distance scaling every label is Label Size " + size + ": " + unscaled);

    pickArrows(context, false, false, false, false, false);
    List<ArrowHud.Drawn> seatOnly = frame(context);
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_09_first_person_no_ring");
    pickArrows(context, true, true, true, true, true);
    expect(
        seatOnly.size() == 1 && seatOnly.get(0).seatId() == b && seatOnly.get(0).onScreen(),
        "without ring arrows only seat B's seat label is drawn: " + seatOnly);
  }

  /**
   * Seats B (6 blocks) and D (13 blocks) in line at eye level: B's label is larger and drawn after
   * D's, so it covers it. Backing away a little at a time shrinks B's label a little every time, in
   * every font.
   */
  private static void checkOverlap(ClientGameTestContext context, TestServerContext server) {
    summonSeat(server, D, true);
    run(server, String.format(Locale.ROOT, "tp @a %s 92 %s -15 0", EYE_X, EYE_Z));
    context.waitTicks(10);
    List<ArrowHud.Drawn> frame = frame(context);
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_14_overlap");
    TrackerSnapshot snap = snapshot(context);
    int b = seat(snap, B).seatId();
    int d = seat(snap, D).seatId();
    List<ArrowHud.Drawn> seats = frame.stream().filter(ArrowHud.Drawn::onScreen).toList();
    expect(
        seats.size() == 2 && seats.get(0).seatId() == d && seats.get(1).seatId() == b,
        "the nearer seat B is drawn last, over seat D: " + seats);
    expect(
        seats.get(1).scale() > seats.get(0).scale(), "the nearer seat's label is larger: " + seats);
    for (String font :
        List.of(RestaurantRusherConfig.MINECRAFT, RestaurantRusherConfig.POPPINS, "Unifont")) {
      context.runOnClient(mc -> RestaurantRusherConfig.labelFontName = font);
      float previous = Float.MAX_VALUE;
      for (int i = 0; i < 6; i++) {
        double z = EYE_Z - 0.4 * i;
        run(server, String.format(Locale.ROOT, "tp @a %s 92 %s -15 0", EYE_X, z));
        context.waitTicks(10);
        float scale =
            frame(context).stream().filter(m -> m.seatId() == b).findFirst().orElseThrow().scale();
        String name = font.replace("builtin:", "");
        context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_11_zoom_" + name + "_" + i);
        expect(scale < previous, "seat B's label shrinks at step " + i + ": " + scale);
        previous = scale;
      }
    }
    context.runOnClient(mc -> {
      RestaurantRusherConfig.labelFontName = RestaurantRusherConfig.MINECRAFT;
      RestaurantRusherConfig.labelBold = true;
      RestaurantRusherConfig.labelRadius = 14;
    });
    context.waitTicks(3);
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_11_zoom_bold");
    context.runOnClient(mc -> {
      RestaurantRusherConfig.labelBold = false;
      RestaurantRusherConfig.labelRadius = 2;
    });
    expect(ArrowHud.INSTANCE.usedOneConfigRenderer(), "zoomed labels draw without failing");
    // Without these glyphs, zoomed Minecraft-font labels silently fall back to text that jumps.
    expect(
        context.computeOnClient(
            mc -> McGlyphs.getSource() != null && McGlyphs.getSource().invoke((int) '5') != null),
        "OneConfig supplies the font's glyphs for smooth labels");
  }

  /**
   * Seat B's label, at twice the size, under the crosshair (for looking at) and then under the
   * hotbar, whose opaque top edge must look the same with and without the label. Spectators have
   * neither, so the player is in creative (still flying) meanwhile.
   */
  private static void checkUnderVanillaHud(
      ClientGameTestContext context, TestServerContext server) {
    context.runOnClient(mc -> RestaurantRusherConfig.labelScale = 2f);
    run(server, "gamemode creative @a");
    Path withLabel = null;
    for (int pitch : new int[] {0, -33}) {
      run(server, String.format(Locale.ROOT, "tp @a %s 92 %s -15 %d", EYE_X, EYE_Z, pitch));
      context.waitTicks(10);
      expect(
          frame(context).stream().anyMatch(ArrowHud.Drawn::onScreen), "a seat label at " + pitch);
      withLabel = context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_12_under_hud_" + pitch);
    }
    context.runOnClient(mc -> RestaurantRusherConfig.showArrows = false);
    context.waitTicks(3);
    Path without = context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_12_hud_alone");
    context.runOnClient(mc -> RestaurantRusherConfig.showArrows = true);
    int guiScale = context.computeOnClient(mc -> mc.getWindow().getGuiScale());
    expect(
        !Arrays.equals(
            hotbarRow(withLabel, guiScale, HOTBAR_HEIGHT + 1),
            hotbarRow(without, guiScale, HOTBAR_HEIGHT + 1)),
        "the label reaches down to the hotbar");
    expect(
        Arrays.equals(
            hotbarRow(withLabel, guiScale, HOTBAR_HEIGHT),
            hotbarRow(without, guiScale, HOTBAR_HEIGHT)),
        "the hotbar covers the label");
    run(server, "gamemode spectator @a");
    context.waitTicks(10);
    context.runOnClient(mc -> RestaurantRusherConfig.labelScale = 1f);
  }

  /** The pixels across the hotbar's width, {@code up} GUI pixels from the screen's bottom. */
  private static int[] hotbarRow(Path screenshot, int guiScale, int up) {
    BufferedImage image = read(screenshot);
    int width = HOTBAR_WIDTH * guiScale;
    int x = (image.getWidth() - width) / 2;
    return image.getRGB(x, image.getHeight() - up * guiScale, width, 1, null, 0, width);
  }

  private static BufferedImage read(Path screenshot) {
    try {
      return ImageIO.read(screenshot.toFile());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Seat A ordered fries. Carrying fries on a plate recolours A's arrow and list row, and can hide
   * B and C; an unplated or wrong dish, or no plate, changes nothing. What you carry rides your
   * chef, or your player in first person; a command can't mount a player, so the client mounts it
   * here.
   */
  private static void checkHeldPlate(ClientGameTestContext context, TestServerContext server) {
    int a = seat(snapshot(context), A).seatId();
    PolyColor before = context.computeOnClient(mc -> RestaurantRusherConfig.matchColor);
    context.runOnClient(mc -> {
      RestaurantRusherConfig.matchColor = new PolyColor(MAGENTA);
      RestaurantRusherConfig.othersShown = new boolean[4];
    });
    for (List<String> carried :
        List.of(List.of("restaurant_fries"), List.of("plate"), List.of("plate", "onion_rings"))) {
      carry(context, server, carried);
      List<ArrowHud.Drawn> frame = frame(context);
      expect(
          frame.size() == 3 && frame.stream().noneMatch(d -> d.argb() == MAGENTA),
          "carrying " + carried + " matches nobody: " + frame);
    }

    carry(context, server, List.of("plate", "restaurant_fries"));
    List<ArrowHud.Drawn> only = frame(context);
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_21_plate_others_hidden");
    expect(
        only.size() == 1 && only.get(0).seatId() == a && only.get(0).argb() == MAGENTA,
        "only the matching customer is left, in the match colour: " + only);

    context.runOnClient(
        mc -> RestaurantRusherConfig.othersShown = new boolean[] {true, true, true, true});
    List<ArrowHud.Drawn> all = frame(context);
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_21_plate_match");
    expect(
        all.size() == 3 && all.stream().allMatch(d -> (d.argb() == MAGENTA) == (d.seatId() == a)),
        "everyone is back and only seat A is recoloured: " + all);

    checkPlateFilters(context, server);

    context.runOnClient(
        mc -> RestaurantRusherConfig.matchColor = new PolyColor(0xFFFFFF55, true, 4));
    int first = drawn(context, a).argb();
    expect(drawn(context, a).argb() != first, "a chroma match colour keeps changing");
    context.runOnClient(mc -> RestaurantRusherConfig.matchColor = new PolyColor(MAGENTA));

    context.runOnClient(mc -> RestaurantRusherConfig.showArrows = false);
    context.waitTicks(5);
    Path list = context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_21_plate_list");
    expect(count(list, MAGENTA) > 0, "the customer list row takes the match colour");
    context.runOnClient(mc -> {
      RestaurantRusherConfig.showArrows = true;
      RestaurantRusherConfig.highlightMatch = false;
    });
    expect(
        frame(context).stream().noneMatch(d -> d.argb() == MAGENTA),
        "nothing is recoloured with the highlight off");

    context.runOnClient(mc -> RestaurantRusherConfig.highlightMatch = true);
    carry(context, server, List.of());
    expect(
        frame(context).stream().noneMatch(d -> d.argb() == MAGENTA),
        "back to normal once the plate is gone");
    context.runOnClient(mc -> RestaurantRusherConfig.matchColor = before);
  }

  /**
   * While A's order is on the plate: "Matching Orders" alone keeps A's edge arrow, "New Customers"
   * alone C's, and "Show Alongside Matching Order" hides B and C unless New Customers is picked.
   * Ends with the plate held again.
   */
  private static void checkPlateFilters(ClientGameTestContext context, TestServerContext server) {
    int a = seat(snapshot(context), A).seatId();
    int b = seat(snapshot(context), B).seatId();
    pickArrows(context, false, false, false, true, false);
    List<ArrowHud.Drawn> matching = frame(context);
    expect(
        matching.size() == 2
            && matching.stream().allMatch(d -> d.seatId() == (d.onScreen() ? b : a)),
        "only the matching customer keeps an edge arrow, and B its seat label: " + matching);

    pickArrows(context, false, false, false, false, true);
    List<ArrowHud.Drawn> onlyNew = frame(context);
    expect(
        onlyNew.size() == 2 && onlyNew.stream().noneMatch(d -> d.seatId() == a),
        "only new customers are drawn with New Customers alone: " + onlyNew);

    pickArrows(context, true, true, true, true, true);
    context.runOnClient(mc -> RestaurantRusherConfig.othersShown = new boolean[4]);
    List<ArrowHud.Drawn> hidden = frame(context);
    expect(
        hidden.size() == 1 && hidden.get(0).seatId() == a,
        "no others shown hides new customers too: " + hidden);
    context.runOnClient(
        mc -> RestaurantRusherConfig.othersShown = new boolean[] {false, false, false, true});
    List<ArrowHud.Drawn> kept = frame(context);
    expect(kept.size() == 3, "New Customers in Show Alongside Matching Order keeps them: " + kept);
    pickArrows(context, false, false, false, true, false);
    List<ArrowHud.Drawn> bothFilters = frame(context);
    expect(
        bothFilters.size() == 2
            && bothFilters.stream().allMatch(d -> d.seatId() == (d.onScreen() ? b : a)),
        "a shown customer off screen still needs Show Off-Screen Arrows For: " + bothFilters);
    pickArrows(context, true, true, true, true, true);
    context.runOnClient(
        mc -> RestaurantRusherConfig.othersShown = new boolean[] {false, true, true, false});
    List<ArrowHud.Drawn> notGreen = frame(context);
    expect(
        notGreen.size() == 1 && notGreen.get(0).seatId() == a,
        "Yellow and Red hide the others while they are green: " + notGreen);
    context.runOnClient(
        mc -> RestaurantRusherConfig.othersShown = new boolean[] {true, false, false, false});
    List<ArrowHud.Drawn> green = frame(context);
    expect(green.size() == 3, "Green keeps the others while they are green: " + green);
    context.runOnClient(mc -> {
      RestaurantRusherConfig.othersShown = new boolean[] {true, true, true, true};
    });

    pickArrows(context, false, false, false, true, false);
    carry(context, server, List.of());
    List<ArrowHud.Drawn> unmatched = frame(context);
    expect(
        unmatched.size() == 1 && unmatched.get(0).seatId() == b,
        "no edge arrows without a match: " + unmatched);
    pickArrows(context, true, true, true, true, true);
    carry(context, server, List.of("plate", "restaurant_fries"));
  }

  private static ArrowHud.Drawn drawn(ClientGameTestContext context, int seatId) {
    return frame(context).stream().filter(d -> d.seatId() == seatId).findFirst().orElseThrow();
  }

  /** In first person there is no chef, so what you carry rides your player. */
  private static void checkCarriedInFirstPerson(
      ClientGameTestContext context, TestServerContext server) {
    carry(context, server, List.of("plate", "hot_chocolate"));
    expect(
        context.computeOnClient(mc -> PlateReader.read(mc)).equals(List.of(Dish.HOT_CHOCOLATE)),
        "the plate is read in first person");
    carry(context, server, List.of());
  }

  private static void carry(
      ClientGameTestContext context, TestServerContext server, List<String> models) {
    run(server, "kill @e[tag=rr_carried]");
    context.waitTicks(3);
    for (String model : models) {
      run(
          server,
          String.format(
              Locale.ROOT,
              "summon minecraft:item_display %s %d %s {Tags:[\"rr_carried\"],item:{id:"
                  + "\"minecraft:paper\",count:1,components:{\"minecraft:item_model\":\"rr:%s\"}}}",
              EYE_X,
              FEET_Y,
              EYE_Z,
              model));
    }
    context.waitTicks(3);
    context.runOnClient(mc -> {
      for (Entity e : mc.level.entitiesForRendering()) {
        if (e instanceof Display.ItemDisplay d) {
          Identifier id = d.getItemStack().get(DataComponents.ITEM_MODEL);
          if (id != null && models.contains(id.getPath())) {
            Entity chef = ChefLocator.ownChef(mc);
            d.startRiding(chef != null ? chef : mc.player, true, false);
          }
        }
      }
    });
    context.waitTicks(2);
    expect(
        context.computeOnClient(
            mc -> mc.getCameraEntity() == mc.player || ChefLocator.ownChef(mc) != null),
        "the chef is still found while carrying " + models);
  }

  private static void checkOrdered(ClientGameTestContext context) {
    TrackerSnapshot snap = snapshot(context);
    CustomerView a = seat(snap, A);
    expect(a.phase() == Phase.ORDERED, "seat A ordered: " + a);
    // The real client's text component yields the tag glyphs through getString().
    List<Indicator> tags =
        context.computeOnClient(mc -> IndicatorScanner.scan(mc.level)).stream()
            .filter(i -> i.kind() == IndicatorKind.ORDER_TAG)
            .toList();
    expect(tags.size() == 1 && tags.get(0).number() == 1, "seat A's tag reads #1: " + tags);
    expect(a.number() == 1, "seat A is #1: " + a);
    List<ArrowHud.Drawn> frame = frame(context);
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_01_ordered");
    // The scene's card never drains, so the seconds stay "..." (they show after the first drop).
    expect(
        frame.stream().anyMatch(d -> !d.onScreen() && d.text().equals("#1 ...")),
        "arrow labelled #1, its seconds still being measured: " + frame);
  }

  /**
   * The labels and the smooth arrow go through OneConfig's renderer, and each "Label Style" option
   * shows. Options are set on the static fields directly (nothing is saved) and restored.
   */
  private static void checkStyles(ClientGameTestContext context) {
    expect(
        context.computeOnClient(mc -> ArrowHud.INSTANCE.usedOneConfigRenderer()),
        "labels drawn with OneConfig's renderer (InlinePolyCanvas)");

    checkShadowOverride(context);
    checkPadding(context);
    checkLabelHeight(context);

    context.runOnClient(mc -> RestaurantRusherConfig.labelEffect = TextEffect.OUTLINE);
    styleShot(context, RestaurantRusherClient.MOD_ID + "_03_outline");

    context.runOnClient(mc -> {
      RestaurantRusherConfig.labelEffect = TextEffect.SHADOW;
      RestaurantRusherConfig.labelFontName = RestaurantRusherConfig.POPPINS;
      RestaurantRusherConfig.labelRadius = 4;
      RestaurantRusherConfig.labelScale = 1.2f;
    });
    styleShot(context, RestaurantRusherClient.MOD_ID + "_04_poppins");
    checkCustomFont(context);

    context.runOnClient(mc -> {
      RestaurantRusherConfig.labelFontName = RestaurantRusherConfig.MINECRAFT;
      RestaurantRusherConfig.labelBold = true;
      RestaurantRusherConfig.labelBackground = false;
      RestaurantRusherConfig.labelScale = 1f;
      RestaurantRusherConfig.arrowStyle = ArrowStyle.PIXEL;
    });
    styleShot(context, RestaurantRusherClient.MOD_ID + "_05_pixel_bold");

    context.runOnClient(mc -> {
      RestaurantRusherConfig.labelEffect = TextEffect.SHADOW;
      RestaurantRusherConfig.labelBold = false;
      RestaurantRusherConfig.labelBackground = true;
      RestaurantRusherConfig.labelRadius = 2;
      RestaurantRusherConfig.arrowStyle = ArrowStyle.SMOOTH;
    });
    expect(
        context.computeOnClient(mc -> ArrowHud.INSTANCE.usedOneConfigRenderer()),
        "OneConfig's renderer survived every style");
  }

  /** The list's text shadows are the game's, and so are the labels' until their override is on. */
  private static void checkShadowOverride(ClientGameTestContext context) {
    PolyColor before = context.computeOnClient(mc -> RestaurantRusherConfig.labelEffectColor);
    int listBefore = context.computeOnClient(mc -> customerList().getShadowColor());
    context.runOnClient(mc -> {
      RestaurantRusherConfig.labelEffectColor = new PolyColor(MAGENTA);
      customerList().setShadowColor(MAGENTA);
      customerList().setTextItalic(true);
      customerList().setTextUnderline(true);
    });
    context.waitTicks(3);
    Path off = context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_16_game_shadow");
    expect(count(off, MAGENTA) == 0, "the override colours stay unused while off");

    context.runOnClient(mc -> RestaurantRusherConfig.labelOverrideShadow = true);
    context.waitTicks(3);
    int labels =
        count(
            context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_17_override_labels"), MAGENTA);
    expect(labels > 0, "the labels' shadows take the override colour");

    context.runOnClient(mc -> {
      RestaurantRusherConfig.labelOverrideShadow = false;
      RestaurantRusherConfig.labelEffectColor = before;
      customerList().setShadowColor(listBefore);
      customerList().setTextItalic(false);
      customerList().setTextUnderline(false);
    });
  }

  private static int count(Path screenshot, int argb) {
    BufferedImage image = read(screenshot);
    int[] pixels =
        image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    return (int) Arrays.stream(pixels).filter(p -> p == argb).count();
  }

  /** Each padding option widens the label's box by its own amount. */
  private static void checkPadding(ClientGameTestContext context) {
    float[] before = context.computeOnClient(mc -> halfs());
    context.runOnClient(mc -> {
      RestaurantRusherConfig.labelPadLeft += 8;
      RestaurantRusherConfig.labelPadBottom += 4;
    });
    float[] after = context.computeOnClient(mc -> halfs());
    expect(
        after[0] == before[0] + 4 && after[1] == before[1] + 2,
        "padding grows the box: " + Arrays.toString(before) + " " + Arrays.toString(after));
    styleShot(context, RestaurantRusherClient.MOD_ID + "_18_padding");
    context.runOnClient(mc -> {
      RestaurantRusherConfig.labelPadLeft -= 8;
      RestaurantRusherConfig.labelPadBottom -= 4;
    });
  }

  private static void checkLabelHeight(ClientGameTestContext context) {
    float before = onScreenLabelY(context);
    context.runOnClient(mc -> RestaurantRusherConfig.labelHeight += 0.5f);
    context.waitTicks(20);
    float raised = onScreenLabelY(context);
    expect(raised < before - 2, "a higher label is further up: " + before + " to " + raised);
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_19_label_height");
    context.runOnClient(mc -> RestaurantRusherConfig.labelHeight -= 0.5f);
    context.waitTicks(20);
  }

  private static float onScreenLabelY(ClientGameTestContext context) {
    return frame(context).stream().filter(ArrowHud.Drawn::onScreen).findFirst().orElseThrow().y();
  }

  private static float[] halfs() {
    return MarkerPainter.labelHalfs("30s", LabelStyle.fromConfig());
  }

  /**
   * Fonts put in OneConfig's fonts folder, as its font installer does, reach the labels and the
   * customer list, without one called "Minecraft" replacing the game's. They stay installed for
   * {@link #checkOverlap}.
   */
  private static void checkCustomFont(ClientGameTestContext context) {
    context.runOnClient(mc -> {
      installFont("unifont/unifont.otf");
      installFont("minecraft/Minecraft-Regular.otf");
      PlayerFonts.rescan();
    });
    context.waitFor(mc -> PlayerFonts.families().size() == 2);
    expect(
        fontOptions(context, "options")
            .equals(List.of("Minecraft", "Poppins", "Minecraft", "Unifont")),
        "the font dropdown lists OneConfig's fonts: " + fontOptions(context, "options"));
    expect(
        fontOptions(context, "optionValues")
            .equals(
                List.of(
                    RestaurantRusherConfig.MINECRAFT,
                    RestaurantRusherConfig.POPPINS,
                    "Minecraft",
                    "Unifont")),
        "the two Minecraft entries differ: " + fontOptions(context, "optionValues"));

    context.runOnClient(mc -> RestaurantRusherConfig.labelFontName = "Minecraft");
    context.waitFor(mc -> LabelStyle.fromConfig().face() != null);
    context.runOnClient(
        mc -> RestaurantRusherConfig.labelFontName = RestaurantRusherConfig.MINECRAFT);
    expect(
        context.computeOnClient(mc -> LabelStyle.fromConfig().face() == null),
        "the built-in choice stays the game's font");

    context.runOnClient(mc -> {
      RestaurantRusherConfig.labelFontName = "Unifont";
      customerList().setFontFamily("Unifont");
    });
    context.waitFor(mc -> LabelStyle.fromConfig().face() != null);
    styleShot(context, RestaurantRusherClient.MOD_ID + "_15_custom_font");
    context.runOnClient(mc -> {
      RestaurantRusherConfig.labelFontName = "No Such Font";
      customerList().setFontFamily("");
    });
    context.waitTicks(20);
    expect(
        context.computeOnClient(mc -> LabelStyle.fromConfig().face() == null),
        "an unknown font falls back to Minecraft's");
    expect(
        fontOptions(context, "options").getLast().equals("No Such Font"),
        "a picked font whose file is gone stays listed");
  }

  private static void installFont(String bundled) {
    Path target = ConfigManager.core().getFolder().resolve("OneConfig/fonts");
    try (InputStream font =
        HudManager.class.getResourceAsStream("/assets/oneconfig/fonts/" + bundled)) {
      Files.createDirectories(target);
      Files.copy(
          font,
          target.resolve(Path.of(bundled).getFileName()),
          StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static List<String> fontOptions(ClientGameTestContext context, String key) {
    return context.computeOnClient(mc -> {
      Iterable<String> listed =
          RestaurantRusherConfig.INSTANCE.getTree().getProp("labelFontName").getMetadata(key);
      List<String> options = new ArrayList<>();
      listed.forEach(options::add);
      return options;
    });
  }

  private static CustomerListHud customerList() {
    return HudManager.instances().stream()
        .filter(CustomerListHud.class::isInstance)
        .map(CustomerListHud.class::cast)
        .findFirst()
        .orElseThrow();
  }

  private static void styleShot(ClientGameTestContext context, String name) {
    List<ArrowHud.Drawn> frame = frame(context);
    expect(frame.size() == 3, "three markers in " + name + ": " + frame);
    context.takeScreenshot(name);
  }

  private static void checkHiddenUnderF1(ClientGameTestContext context) {
    context.runOnClient(mc -> mc.gui.hud.toggle());
    context.waitTicks(3);
    expect(nothingDrawn(context), "nothing drawn under F1");
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_02_f1");
    context.runOnClient(mc -> mc.gui.hud.toggle());
    context.waitTicks(3);
    expect(!frame(context).isEmpty(), "markers back after F1");
  }

  private static void checkCommandToggle(ClientGameTestContext context) {
    typeCommand(context, RestaurantRusherClient.MOD_ID);
    context.waitTicks(3);
    expect(
        !RestaurantRusherConfig.showArrows,
        "/" + RestaurantRusherClient.MOD_ID + " turns arrows off");
    expect(nothingDrawn(context), "nothing drawn with arrows off");
    typeCommand(context, RestaurantRusherClient.MOD_ID);
    context.waitTicks(3);
    expect(
        RestaurantRusherConfig.showArrows,
        "/" + RestaurantRusherClient.MOD_ID + " turns arrows back on");
    expect(!frame(context).isEmpty(), "markers back on");
  }

  /**
   * The master toggle is the one OneConfig's card shows. Off, it hides the markers and the customer
   * list and the arrows command changes nothing; on again, both are back mid-round.
   */
  private static void checkMasterToggle(ClientGameTestContext context) {
    expect(
        Boolean.TRUE.equals(
            context.computeOnClient(mc ->
                RestaurantRusherConfig.INSTANCE
                    .getTree()
                    .getProp("modEnabled")
                    .getMetadata("masterToggle"))),
        "OneConfig sees the master toggle");
    expect(listShown(context), "the customer list shows while the mod is on");
    context.runOnClient(mc -> RestaurantRusherConfig.modEnabled = false);
    context.waitTicks(3);
    expect(nothingDrawn(context), "nothing drawn with the mod off");
    expect(!listShown(context), "no customer list with the mod off");
    typeCommand(context, RestaurantRusherClient.MOD_ID);
    context.waitTicks(3);
    expect(RestaurantRusherConfig.showArrows, "the arrows switch stays put with the mod off");
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_13_mod_off");
    context.runOnClient(mc -> RestaurantRusherConfig.modEnabled = true);
    context.waitTicks(3);
    expect(!frame(context).isEmpty() && listShown(context), "everything back with the mod on");
  }

  /**
   * Seat D's customer has ordered, with no card on the bar, so its mood sets its colour. Turning
   * red plays the urgency sound once with the mod on and not at all with it off.
   */
  private static void checkSilentWhileOff(ClientGameTestContext context, TestServerContext server) {
    run(server, "kill @e[tag=" + B.tag + "]");
    run(server, "kill @e[tag=" + C.tag + "]");
    setScale(server, D, "alert", 0);
    setScale(server, D, "mood", 0.26f);
    summonOrderTag(server, D, 2);
    AtomicInteger played = new AtomicInteger();
    Identifier pling = Identifier.parse(AlertSound.PLING.id);
    SoundEventListener listener =
        (sound, events, range) -> {
          if (sound.getIdentifier().equals(pling)) {
            played.incrementAndGet();
          }
        };
    context.runOnClient(mc -> {
      mc.getSoundManager().addListener(listener);
      RestaurantRusherConfig.playUrgencySound = true;
    });
    for (boolean on : new boolean[] {true, false}) {
      context.runOnClient(mc -> RestaurantRusherConfig.modEnabled = on);
      setMood(context, server, D, 0xE003, Urgency.GREEN);
      played.set(0);
      setMood(context, server, D, 0xE005, Urgency.RED);
      expect(played.get() == (on ? 1 : 0), "mod on: " + on + ", sounds played: " + played);
    }
    context.runOnClient(mc -> {
      mc.getSoundManager().removeListener(listener);
      RestaurantRusherConfig.playUrgencySound = false;
      RestaurantRusherConfig.modEnabled = true;
    });
  }

  /**
   * Each "Customer Icons" switch takes its own indicator off the screen, and only while the mod is
   * on, and the tracker still sees what is hidden. A dish goes with the bubble it is in; the same
   * glyph elsewhere stays. F1 keeps the mod's own labels out of the pixel counts.
   */
  private static void checkHiddenIcons(ClientGameTestContext context, TestServerContext server) {
    run(server, "kill @e[tag=" + D.tag + "]");
    run(server, String.format(Locale.ROOT, "tp @a %s 92 %s 0 0", EYE_X, EYE_Z));
    context.runOnClient(mc -> mc.gui.hud.toggle());
    Consumer<Boolean> alerts = on -> RestaurantRusherConfig.hideAlerts = on;
    Consumer<Boolean> moods = on -> RestaurantRusherConfig.hideMoods = on;
    Consumer<Boolean> numbers = on -> RestaurantRusherConfig.hideOrderNumbers = on;
    Consumer<Boolean> seconds = on -> RestaurantRusherConfig.hideAddedSeconds = on;
    Consumer<Boolean> bubbles = on -> RestaurantRusherConfig.hideBubbles = on;
    List<Consumer<Boolean>> all = List.of(alerts, bubbles, moods, numbers, seconds);

    // The missing model Minecraft draws for rr:alert is magenta too.
    checkHiddenIcon(
        context,
        server,
        "alert_item",
        "item_display",
        "item:{id:\"minecraft:paper\",count:1,components:{\"minecraft:item_model\":\"rr:alert\"}}",
        0.55f,
        alerts,
        all);
    checkHiddenText(context, server, "alert", "\uE000", 0.55f, alerts, all);
    checkHiddenText(context, server, "happy", "\uE003", 0.26f, moods, all);
    checkHiddenText(context, server, "neutral", "\uE004", 0.26f, moods, all);
    checkHiddenText(context, server, "angry", "\uE005", 0.26f, moods, all);
    checkHiddenText(context, server, "number", "\uE02C\uE02F", 1.7f, numbers, all);
    checkHiddenText(context, server, "seconds", "+17s", 1.2f, seconds, all);
    checkHiddenText(context, server, "bubble", "\uE001", 0.75f, bubbles, all);
    checkHiddenText(context, server, "lone_dish", "\uE049", 0.5f, null, all);
    // The bubble itself is scaled to 0, so only the dish is counted.
    run(
        server,
        String.format(
            Locale.ROOT,
            "summon minecraft:text_display %s 93.5 3.5 {Tags:[\"rr_bubble\"],text:\"\uE001\",%s}",
            EYE_X,
            transformation(0)));
    checkHiddenText(context, server, "dish", "\uE049", 0.5f, bubbles, all);
    checkHiddenText(context, server, "two_dishes", "\uE049 \uE10F", 0.5f, bubbles, all);
    checkHiddenText(context, server, "burn_warning", "\u26A0", 0.5f, null, all);
    run(server, "kill @e[tag=rr_bubble]");

    context.runOnClient(mc -> mc.gui.hud.toggle());
    context.waitTicks(3);
  }

  private static void checkHiddenText(
      ClientGameTestContext context,
      TestServerContext server,
      String name,
      String text,
      float scale,
      Consumer<Boolean> own,
      List<Consumer<Boolean>> all) {
    String data = "text:\"" + text + "\",background:" + MAGENTA;
    checkHiddenIcon(context, server, name, "text_display", data, scale, own, all);
  }

  /** {@code own} is the switch that hides this indicator, or {@code null} if none does. */
  private static void checkHiddenIcon(
      ClientGameTestContext context,
      TestServerContext server,
      String name,
      String entity,
      String data,
      float scale,
      Consumer<Boolean> own,
      List<Consumer<Boolean>> all) {
    // Keeps the round recognised while the indicator under test can't show it by itself.
    server.runOnServer(srv ->
        srv.getPlayerList()
            .broadcastSystemMessage(
                Component.literal("Take orders, cook food, and serve customers"), false));
    run(
        server,
        String.format(
            Locale.ROOT,
            "summon minecraft:%s %s 93.5 3.5 {Tags:[\"rr_icon\"],billboard:\"center\","
                + "brightness:{sky:15,block:15},%s,%s}",
            entity,
            EYE_X,
            data,
            transformation(scale)));
    context.waitTicks(10);
    expect(iconPixels(context, name + "_shown") > 0, name + " shows by default");

    context.runOnClient(mc -> all.forEach(s -> s.accept(s != own)));
    context.waitTicks(3);
    expect(iconPixels(context, name + "_others") > 0, "the other switches leave " + name);

    if (own != null) {
      context.runOnClient(mc -> all.forEach(s -> s.accept(s == own)));
      context.waitTicks(3);
      expect(iconPixels(context, name + "_hidden") == 0, "its own switch hides " + name);
      expect(
          !context.computeOnClient(mc -> IndicatorScanner.scan(mc.level)).isEmpty(),
          "the tracker still sees the hidden " + name);
      context.runOnClient(mc -> RestaurantRusherConfig.modEnabled = false);
      context.waitTicks(3);
      expect(iconPixels(context, name + "_mod_off") > 0, name + " shows with the mod off");
      context.runOnClient(mc -> RestaurantRusherConfig.modEnabled = true);
    }
    context.runOnClient(mc -> all.forEach(s -> s.accept(false)));
    run(server, "kill @e[tag=rr_icon]");
    context.waitTicks(3);
  }

  private static long iconPixels(ClientGameTestContext context, String name) {
    BufferedImage image =
        read(context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_20_icon_" + name));
    int[] pixels =
        image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    return Arrays.stream(pixels)
        .filter(p -> (p >> 16 & 0xFF) > 180 && (p >> 8 & 0xFF) < 60 && (p & 0xFF) > 180)
        .count();
  }

  private static void setMood(
      ClientGameTestContext context, TestServerContext server, Seat s, int glyph, Urgency urgency) {
    setMoodGlyph(server, s, glyph);
    context.waitTicks(10);
    CustomerView c = seat(snapshot(context), s);
    Urgency now = context.computeOnClient(mc -> c.urgency(RestaurantRusherClient.now()));
    expect(now == urgency, "seat " + s.tag + " is " + urgency + ": " + c);
  }

  private static boolean listShown(ClientGameTestContext context) {
    return context.computeOnClient(mc -> customerList().shouldShow());
  }

  private static void checkConfigCommand(ClientGameTestContext context) {
    typeCommand(context, RestaurantRusherClient.MOD_ID + " config");
    context.waitTicks(5);
    String screen =
        context.computeOnClient(
            mc -> mc.gui.screen() == null ? "no screen" : mc.gui.screen().getClass().getName());
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_06_config");
    context
        .getInput()
        .setCursorPos(
            context.computeOnClient(mc -> mc.getWindow().getScreenWidth() * 0.6),
            context.computeOnClient(mc -> mc.getWindow().getScreenHeight() * 0.6));
    for (int i = 0; i < 3; i++) {
      context.getInput().scroll(-3);
      context.waitTicks(12);
    }
    context.takeScreenshot(RestaurantRusherClient.MOD_ID + "_06b_config_held_plate");
    expect(
        screen.startsWith("org.polyfrost."),
        "/" + RestaurantRusherClient.MOD_ID + " config opens OneConfig: " + screen);
    context.runOnClient(mc -> mc.gui.setScreen(null));
    context.waitTicks(2);
  }

  // --- scene ---------------------------------------------------------------------------------

  /**
   * The overhead camera rig, then the chef root with its 7 parts: one entity apart, as Mineplex
   * spawns them ({@link ChefLocator} looks for the rig's id + 1). The rig looks +z at pitch 62, so
   * the chef 8 blocks below and 4.25 ahead sits at the screen centre.
   */
  private static void summonRig(TestServerContext server) {
    double eyeY = FEET_Y + 1.62;
    run(
        server,
        String.format(
            Locale.ROOT,
            "summon minecraft:item_display %s %s %s {Tags:[\"rr_rig\"],Rotation:[0f,62f]}",
            EYE_X,
            eyeY,
            EYE_Z));
    StringBuilder parts = new StringBuilder();
    for (int i = 0; i < 7; i++) {
      parts.append(i == 0 ? "" : ",").append("{id:\"minecraft:item_display\"}");
    }
    run(
        server,
        String.format(
            Locale.ROOT,
            "summon minecraft:item_display %s %s %s {Tags:[\"rr_chef\"],Passengers:[%s]}",
            EYE_X,
            eyeY - 8,
            EYE_Z + 4.25,
            parts));
  }

  /** A seat's alert, bubble and mood: text-display glyphs ({@code glyph}) or item models. */
  private static void summonSeat(TestServerContext server, Seat s, boolean glyph) {
    if (glyph) {
      summonGlyph(server, s, "alert", 0xE000, SEAT_Y, 0.55f);
      summonGlyph(server, s, "speech", 0xE001, SEAT_Y, 0);
      summonGlyph(server, s, "mood", 0xE003, SEAT_Y + 0.05, 0);
    } else {
      summonIndicator(server, s, "alert", "rr:alert", SEAT_Y, 0.55f);
      summonIndicator(server, s, "speech", "rr:speech", SEAT_Y, 0);
      summonIndicator(server, s, "mood", "rr:happy", SEAT_Y - 0.05, 0);
    }
  }

  /** One indicator glyph, as the December 2026 update spawns them. */
  private static void summonGlyph(
      TestServerContext server, Seat s, String part, int glyph, double y, float scale) {
    run(
        server,
        String.format(
            Locale.ROOT,
            "summon minecraft:text_display %s %s %s {Tags:[\"%s_%s\",\"%s\"],text:\"%s\",%s}",
            s.x,
            y,
            s.z,
            s.tag,
            part,
            s.tag,
            new String(Character.toChars(glyph)),
            transformation(scale)));
  }

  private static void summonIndicator(
      TestServerContext server, Seat s, String part, String model, double y, float scale) {
    run(
        server,
        String.format(
            Locale.ROOT,
            "summon minecraft:item_display %s %s %s {Tags:[\"%s_%s\",\"%s\"],"
                + "item:{id:\"minecraft:paper\",count:1,"
                + "components:{\"minecraft:item_model\":\"%s\"}},%s}",
            s.x,
            y,
            s.z,
            s.tag,
            part,
            s.tag,
            model,
            transformation(scale)));
  }

  /** The order tag under the mood: {@code #} then the digits, in the server pack's tag glyphs. */
  private static void summonOrderTag(TestServerContext server, Seat s, int number) {
    StringBuilder text = new StringBuilder().appendCodePoint(0xE02C);
    for (char ch : Integer.toString(number).toCharArray()) {
      text.appendCodePoint(0xE02D + (ch - '0'));
    }
    run(
        server,
        String.format(
            Locale.ROOT,
            "summon minecraft:text_display %s %s %s {Tags:[\"%s_tag\",\"%s\"],text:\"%s\",%s}",
            s.x,
            SEAT_Y - 0.05,
            s.z,
            s.tag,
            s.tag,
            text,
            transformation(1.7f)));
  }

  private static void setScale(TestServerContext server, Seat s, String part, float scale) {
    run(
        server,
        "data merge entity @e[tag="
            + s.tag
            + "_"
            + part
            + ",limit=1] {"
            + transformation(scale)
            + "}");
  }

  private static void setMoodGlyph(TestServerContext server, Seat s, int glyph) {
    run(
        server,
        "data merge entity @e[tag="
            + s.tag
            + "_mood,limit=1] {text:\""
            + new String(Character.toChars(glyph))
            + "\"}");
  }

  private static String transformation(float scale) {
    return String.format(
        Locale.ROOT,
        "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],"
            + "translation:[0f,0f,0f],scale:[%sf,%sf,%sf]}",
        scale,
        scale,
        scale);
  }

  /** One 1-dish (fries) card #number, in the server pack's glyphs, as the game builds it. */
  private static Component orderBar(int number, int fillPx) {
    Style font = Style.EMPTY.withFont(new FontDescription.Resource(OrderBarReader.HUD_LEFT));
    // Card start (1 dish), then spacers.
    MutableComponent card = Component.literal("\uE011\uF085\uF082\uF081");
    // Grey track: 32 px + join + 4 px = 36 px.
    card.append(
        Component.literal("\uE01C").withStyle(st -> st.withColor(OrderBarParser.TRACK_COLOUR)));
    card.append("\uF080");
    card.append(
        Component.literal("\uE019").withStyle(st -> st.withColor(OrderBarParser.TRACK_COLOUR)));
    card.append("\uF085\uF082\uF080");
    // Green fill: one bar piece per set bit of fillPx, joined.
    StringBuilder fill = new StringBuilder();
    for (int bit = 6; bit >= 0; bit--) {
      if ((fillPx & (1 << bit)) != 0) {
        if (!fill.isEmpty()) {
          fill.append('\uF080');
        }
        fill.appendCodePoint(0xE017 + bit);
      }
    }
    card.append(
        Component.literal(fill.toString()).withStyle(st -> st.withColor(Urgency.GREEN.cardRgb)));
    // Spacers, "#", the digits, spacers, then the fries glyph (U+E048).
    StringBuilder digits = new StringBuilder("\uF085\uF080\uE021");
    for (char ch : Integer.toString(number).toCharArray()) {
      digits.appendCodePoint(0xE022 + (ch - '0'));
    }
    digits.append("\uF083\uF082\uF081\uE048\uF003\uF002");
    card.append(digits.toString());
    return Component.literal("\uF003")
        .withStyle(font.withColor(0xFFFFFF))
        .append(card)
        .append("\uF085\uF083\uF082\uF081");
  }

  // --- helpers -------------------------------------------------------------------------------

  private static void run(TestServerContext server, String command) {
    LOGGER.info("/{}", command);
    server.runCommand(command);
  }

  private static TrackerSnapshot snapshot(ClientGameTestContext context) {
    return context.computeOnClient(mc -> RestaurantRusherClient.tracker().snapshot());
  }

  /** Markers from a frame drawn after this call (wait a couple of ticks so one is rendered). */
  private static List<ArrowHud.Drawn> frame(ClientGameTestContext context) {
    context.waitTicks(2);
    List<ArrowHud.Drawn> frame = context.computeOnClient(mc -> ArrowHud.INSTANCE.lastFrame());
    LOGGER.info("frame: {}", frame);
    return frame;
  }

  /** Either the element did not run (vanilla skips it under F1) or it ran and drew nothing. */
  private static boolean nothingDrawn(ClientGameTestContext context) {
    long before = context.computeOnClient(mc -> ArrowHud.INSTANCE.calls());
    context.waitTicks(3);
    long after = context.computeOnClient(mc -> ArrowHud.INSTANCE.calls());
    List<ArrowHud.Drawn> frame = context.computeOnClient(mc -> ArrowHud.INSTANCE.lastFrame());
    LOGGER.info("calls {} -> {}, frame: {}", before, after, frame);
    return after == before || frame.isEmpty();
  }

  private static void typeCommand(ClientGameTestContext context, String command) {
    context.getInput().pressKey(options -> options.keyChat);
    context.waitTicks(2);
    context.getInput().typeChars("/" + command);
    context.getInput().pressKey(InputConstants.KEY_RETURN);
    context.waitTicks(3);
  }

  private static void expect(boolean ok, String what) {
    if (!ok) {
      throw new AssertionError(what);
    }
    LOGGER.info("ok: {}", what);
  }
}
