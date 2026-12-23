package io.github.gotmemes.restaurantrusher.config;

import io.github.gotmemes.restaurantrusher.RestaurantRusherClient;
import io.github.gotmemes.restaurantrusher.core.IndicatorKind;
import io.github.gotmemes.restaurantrusher.core.Labels;
import io.github.gotmemes.restaurantrusher.core.PlateMatch;
import io.github.gotmemes.restaurantrusher.core.Urgency;
import io.github.gotmemes.restaurantrusher.core.UrgencyColours;
import io.github.gotmemes.restaurantrusher.util.AlertSounds;
import io.github.gotmemes.restaurantrusher.util.Messages;
import io.github.gotmemes.restaurantrusher.util.PlayerFonts;
import java.util.ArrayList;
import java.util.List;
import org.polyfrost.compose.render.PolyColor;
import org.polyfrost.oneconfig.api.config.v1.Config;
import org.polyfrost.oneconfig.api.config.v1.Property;
import org.polyfrost.oneconfig.api.config.v1.Tree;
import org.polyfrost.oneconfig.api.config.v1.annotations.Button;
import org.polyfrost.oneconfig.api.config.v1.annotations.Color;
import org.polyfrost.oneconfig.api.config.v1.annotations.Dropdown;
import org.polyfrost.oneconfig.api.config.v1.annotations.Include;
import org.polyfrost.oneconfig.api.config.v1.annotations.Keybind;
import org.polyfrost.oneconfig.api.config.v1.annotations.MasterToggle;
import org.polyfrost.oneconfig.api.config.v1.annotations.MultiSelectDropdown;
import org.polyfrost.oneconfig.api.config.v1.annotations.Slider;
import org.polyfrost.oneconfig.api.config.v1.annotations.Switch;
import org.polyfrost.oneconfig.api.config.v1.annotations.Text;
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeybindHelper;
import org.polyfrost.oneconfig.api.ui.v1.keybind.KeybindManager;
import org.polyfrost.oneconfig.api.ui.v1.keybind.OneConfigKeybind;

/** OneConfig page. {@code INSTANCE} is declared after the option fields so they are set first. */
public final class RestaurantRusherConfig extends Config {

  public static final String GENERAL = "General";
  public static final String LABELS = "Label Style";
  public static final String COLOURS = "Urgency Colours";
  public static final String FIRST_PERSON = "First Person";
  public static final String SOUND = "Urgency Sound";
  public static final String HELD_PLATE = "Held Plate";
  public static final String CUSTOMER_ICONS = "Customer Icons";

  /**
   * The switch on the mod's OneConfig card: off hides the arrows, labels and customer list and
   * silences the urgency sound. Customers are still tracked, so switching it on mid-round works.
   */
  @MasterToggle public static boolean modEnabled = true;

  // Not named "enabled": that clashed with a base-class field in OneConfig v0.
  @Switch(
      title = "Show Customer Arrows",
      category = GENERAL,
      subcategory = "Arrows",
      description = "Arrows at the screen edge pointing at every waiting customer.")
  public static boolean showArrows = true;

  @Switch(
      title = "Label Customers On Screen",
      category = GENERAL,
      subcategory = "Arrows",
      description = "Customers you can see get their label over the seat instead of an edge arrow.")
  public static boolean showOnScreenLabels = true;

  /** Flags for {@link ArrowFilter}, in its order. */
  @MultiSelectDropdown(
      title = "Off-Screen Arrows For",
      options = {"Green", "Yellow", "Red", "Matching Orders"},
      category = GENERAL,
      subcategory = "Arrows",
      description =
          "Which customers you can't see get an arrow: at the screen edge, or on the ring around"
              + " the crosshair in first person. Pick any combination, or none. Customers with no"
              + " time to show (...) need Green, Yellow and Red. Matching Orders: whoever ordered"
              + " exactly what is on the plate you hold, at any colour. The labels over the seats"
              + " you can see stay.")
  public static boolean[] arrowsFor = {true, true, true, true};

  /** Only read from files saved before {@link #arrowsFor} replaced it, then moved there. */
  @Include public static OffScreenArrows offScreenArrows;

  @Switch(
      title = "Always Show New Customers",
      category = GENERAL,
      subcategory = "Arrows",
      description =
          "Customers waiting to order keep their label, arrow and exclamation mark, whatever"
              + " Off-Screen Arrows For, Hide Other Customers and Hide Exclamation Marks would"
              + " hide.")
  public static boolean alwaysShowNew = false;

  @Switch(
      title = "Show Seconds Left On Orders",
      category = GENERAL,
      subcategory = "Arrows",
      description =
          "#7 41s instead of #7 once an order is taken. Estimated from how fast its card"
              + " drains (about ±2 s).")
  public static boolean showOrderSeconds = true;

  @Slider(
      title = "Arrow Size",
      min = 0.5f,
      max = 2f,
      step = 0.1f,
      category = GENERAL,
      subcategory = "Arrows")
  public static float arrowScale = 1f;

  @Slider(
      title = "Edge Margin (px)",
      min = 4,
      max = 40,
      step = 1,
      category = GENERAL,
      subcategory = "Arrows")
  public static int edgeMargin = 12;

  @Dropdown(
      title = "Arrow Style",
      options = {"Smooth", "Pixel"},
      category = GENERAL,
      subcategory = "Arrows",
      description =
          "Smooth: an anti-aliased arrow that takes the label's shadow or outline."
              + " Pixel: the original sprite.")
  public static ArrowStyle arrowStyle = ArrowStyle.SMOOTH;

  @Slider(
      title = "Arrow Smoothing (ms)",
      min = 0,
      max = 200,
      step = 10,
      category = GENERAL,
      subcategory = "Arrows",
      description = "How long an arrow takes to glide to a new spot on the edge. 0 = no smoothing.")
  public static int arrowSmoothing = 80;

  // Unbound by default: Restaurant Rush uses WASD and 1–5, and other keys aren't known to be free.
  @Keybind(title = "Toggle Customer Arrows", category = GENERAL, subcategory = "Arrows")
  public static OneConfigKeybind toggleKey =
      KeybindHelper.builder()
          .name("Toggle Customer Arrows")
          .category(RestaurantRusherClient.MOD_NAME)
          .action((Runnable) RestaurantRusherConfig::toggleArrows)
          .register();

  // --- First Person: Mineplex's first-person preference puts the camera on your own player, so
  // the arrows point from the crosshair on a ring instead of from your chef to the screen edge
  // ("Off-Screen Arrows For" picks which customers get one).

  @Slider(
      title = "Ring Radius (px)",
      min = 30,
      max = 120,
      step = 2,
      category = GENERAL,
      subcategory = FIRST_PERSON,
      description =
          "In first person, customers you can't see get an arrow on a ring this far around the"
              + " crosshair: top = ahead, bottom = behind you.")
  public static int ringRadius = 56;

  @Switch(
      title = "Scale Labels By Distance",
      category = GENERAL,
      subcategory = FIRST_PERSON,
      description =
          "In first person, labels over the customers you can see get smaller the farther away"
              + " they are: Label Size at 12 blocks, up to 1.5x close up, down to 0.6x far away.")
  public static boolean scaleLabelsByDistance = true;

  @Switch(
      title = "Highlight Matching Order",
      category = GENERAL,
      subcategory = HELD_PLATE,
      description =
          "Recolours the customer whose whole order you are holding, in the arrows, labels and"
              + " customer list. If several match, the one with the least time left.")
  public static boolean highlightMatch = true;

  @Color(title = "Match Colour", category = GENERAL, subcategory = HELD_PLATE)
  public static PolyColor matchColor = new PolyColor(0xFFFFFF55, true, 4f);

  @Switch(
      title = "Hide Other Customers",
      category = GENERAL,
      subcategory = HELD_PLATE,
      description =
          "While you hold a customer's whole order, hides the arrows and labels of everyone it"
              + " doesn't match. The customer list still shows them.")
  public static boolean hideNonMatching = false;

  @Switch(
      title = "Hide Exclamation Marks",
      category = GENERAL,
      subcategory = CUSTOMER_ICONS,
      description = "The game's mark over customers waiting to order.")
  public static boolean hideAlerts = false;

  @Switch(
      title = "Hide Order Bubbles",
      category = GENERAL,
      subcategory = CUSTOMER_ICONS,
      description = "The game's bubble with what a customer ordered.")
  public static boolean hideBubbles = false;

  @Switch(
      title = "Hide Satisfaction Faces",
      category = GENERAL,
      subcategory = CUSTOMER_ICONS,
      description = "The game's happy, neutral and angry faces.")
  public static boolean hideMoods = false;

  @Switch(
      title = "Hide Order Numbers",
      category = GENERAL,
      subcategory = CUSTOMER_ICONS,
      description = "The game's #7 over customers. The mod's own labels keep theirs.")
  public static boolean hideOrderNumbers = false;

  @Switch(
      title = "Hide Added Seconds",
      category = GENERAL,
      subcategory = CUSTOMER_ICONS,
      description = "The game's +17s over customers you just served.")
  public static boolean hideAddedSeconds = false;

  // --- Urgency Colours: the arrows, labels and customer list. They default to the order card's
  // own colours; the take-order countdown uses the same three for 30 s.

  @Color(
      title = "Plenty Of Time",
      category = GENERAL,
      subcategory = COLOURS,
      description = "More than half the time left (the card's green).")
  public static PolyColor greenColor = new PolyColor(0xFF000000 | Urgency.GREEN.cardRgb);

  @Color(
      title = "Running Low",
      category = GENERAL,
      subcategory = COLOURS,
      description = "Half the time left or less (the card's yellow).")
  public static PolyColor yellowColor = new PolyColor(0xFF000000 | Urgency.YELLOW.cardRgb);

  @Color(
      title = "About To Expire",
      category = GENERAL,
      subcategory = COLOURS,
      description = "15% of the time left or less (the card's red).")
  public static PolyColor redColor = new PolyColor(0xFF000000 | Urgency.RED.cardRgb);

  @Color(
      title = "Ordering",
      category = GENERAL,
      subcategory = COLOURS,
      description = "The ... shown while a customer's order is being taken.")
  public static PolyColor orderingColor = new PolyColor(UrgencyColours.DEFAULT.ordering());

  // --- Urgency Sound: once when a customer turns red (UrgencyAlarm). Independent of the arrows.

  @Switch(
      title = "Play Sound When Red",
      category = GENERAL,
      subcategory = SOUND,
      description =
          "A sound when a customer turns red: 4.5 s left to take their order, or their card at"
              + " 15%. Not for customers already red when you join.")
  public static boolean playUrgencySound = false;

  @Dropdown(
      title = "Sound",
      options = {
        "Pling",
        "Bell",
        "Chime",
        "Bit",
        "Ding",
        "Villager No",
        "Level Up",
        "Anvil",
        "Cat Meow",
        "Custom"
      },
      category = GENERAL,
      subcategory = SOUND,
      description = "Resource packs can replace these. Custom plays any sound id you type below.")
  public static AlertSound urgencySound = AlertSound.PLING;

  @Text(
      title = "Custom Sound ID",
      placeholder = "minecraft:block.note_block.pling",
      category = GENERAL,
      subcategory = SOUND,
      description =
          "Any sound event, vanilla or from a resource pack, as in /playsound. Without a"
              + " namespace it is minecraft:.")
  public static String customSoundId = "";

  @Slider(
      title = "Volume (%)",
      min = 0,
      max = 100,
      step = 5,
      category = GENERAL,
      subcategory = SOUND)
  public static int urgencySoundVolume = 100;

  @Slider(
      title = "Pitch",
      min = 0.5f,
      max = 2f,
      step = 0.1f,
      category = GENERAL,
      subcategory = SOUND)
  public static float urgencySoundPitch = 1f;

  // --- Label Style: the arrow labels and the labels over seats. They move with the customers, so
  // they can't be styled in the HUD editor like the customer list; these mirror its text options.

  // Not plain names: a player can add their own font family called "Minecraft" or "Poppins".
  public static final String MINECRAFT = "builtin:minecraft";
  public static final String POPPINS = "builtin:poppins";

  /** {@link #MINECRAFT}, {@link #POPPINS} or a font family the player added to OneConfig. */
  @Dropdown(
      title = "Font",
      category = GENERAL,
      subcategory = LABELS,
      description = "Includes the fonts you added to OneConfig.")
  public static String labelFontName = MINECRAFT;

  /** Only read from files saved up to 1.5.0, then moved to {@link #labelFontName}. */
  @Include public static LabelFont labelFont;

  @Dropdown(
      title = "Text Effect",
      options = {"None", "Shadow", "Outline"},
      category = GENERAL,
      subcategory = LABELS,
      description =
          "Drawn behind the text and the smooth arrow. Outline is OneConfig's full shadow.")
  public static TextEffect labelEffect = TextEffect.SHADOW;

  @Switch(
      title = "Override Shadow Colour",
      category = GENERAL,
      subcategory = LABELS,
      description =
          "Off: Minecraft's own shadow colours, with any changes other mods make to them. On: the"
              + " colour below.")
  public static boolean labelOverrideShadow = false;

  @Color(title = "Shadow / Outline Colour", category = GENERAL, subcategory = LABELS)
  public static PolyColor labelEffectColor = new PolyColor(0xFF000000);

  @Switch(title = "Bold Text", category = GENERAL, subcategory = LABELS)
  public static boolean labelBold = false;

  @Slider(
      title = "Label Size",
      min = 0.5f,
      max = 2f,
      step = 0.1f,
      category = GENERAL,
      subcategory = LABELS,
      description =
          "The Minecraft font snaps to the nearest size that stays sharp at your GUI scale, except"
              + " on labels scaled by distance. Other fonts take any size.")
  public static float labelScale = 1f;

  @Slider(
      title = "Label Height (blocks)",
      min = -6f,
      max = 6f,
      step = 0.1f,
      category = GENERAL,
      subcategory = LABELS,
      description = "How far labels float above the customers you can see.")
  public static float labelHeight = 0.6f;

  @Switch(title = "Label Background", category = GENERAL, subcategory = LABELS)
  public static boolean labelBackground = true;

  @Color(title = "Background Colour", category = GENERAL, subcategory = LABELS)
  public static PolyColor labelBackgroundColor = new PolyColor(0x80000000);

  @Slider(
      title = "Corner Radius (px)",
      min = 0,
      max = 14,
      step = 1,
      category = GENERAL,
      subcategory = LABELS)
  public static int labelRadius = 2;

  @Slider(
      title = "Left Padding (px)",
      min = 0,
      max = 10,
      step = 1,
      category = GENERAL,
      subcategory = LABELS)
  public static int labelPadLeft = 2;

  @Slider(
      title = "Right Padding (px)",
      min = 0,
      max = 10,
      step = 1,
      category = GENERAL,
      subcategory = LABELS)
  public static int labelPadRight = 2;

  @Slider(
      title = "Top Padding (px)",
      min = 0,
      max = 10,
      step = 1,
      category = GENERAL,
      subcategory = LABELS)
  public static int labelPadTop = 2;

  @Slider(
      title = "Bottom Padding (px)",
      min = 0,
      max = 10,
      step = 1,
      category = GENERAL,
      subcategory = LABELS)
  public static int labelPadBottom = 1;

  public static final RestaurantRusherConfig INSTANCE = new RestaurantRusherConfig();

  private RestaurantRusherConfig() {
    super(
        RestaurantRusherClient.MOD_ID + ".json",
        null,
        RestaurantRusherClient.MOD_NAME,
        Category.UTILITY);
    for (String option :
        new String[] {
          "showOnScreenLabels",
          "arrowsFor",
          "showOrderSeconds",
          "arrowScale",
          "edgeMargin",
          "arrowStyle",
          "arrowSmoothing",
          "labelFontName",
          "labelEffect",
          "labelOverrideShadow",
          "labelEffectColor",
          "labelBold",
          "labelScale",
          "labelHeight",
          "labelBackground",
          "labelBackgroundColor",
          "labelRadius",
          "labelPadLeft",
          "labelPadRight",
          "labelPadTop",
          "labelPadBottom",
          "ringRadius",
          "scaleLabelsByDistance",
          "hideNonMatching"
        }) {
      addDependency(option, "showArrows");
    }
    for (String option :
        new String[] {"arrowScale", "arrowStyle", "arrowSmoothing", "ringRadius"}) {
      hideIf(option, () -> !alwaysShowNew && !ArrowFilter.of(arrowsFor).any());
    }
    for (String option :
        new String[] {
          "urgencySound",
          "customSoundId",
          "urgencySoundVolume",
          "urgencySoundPitch",
          "testUrgencySound"
        }) {
      addDependency(option, "playUrgencySound");
    }
    addDependency("matchColor", "highlightMatch");
    hideIf("customSoundId", () -> urgencySound != AlertSound.CUSTOM);
    for (String option :
        new String[] {
          "labelBackgroundColor",
          "labelRadius",
          "labelPadLeft",
          "labelPadRight",
          "labelPadTop",
          "labelPadBottom"
        }) {
      addDependency(option, "labelBackground");
    }
    hideIf("labelOverrideShadow", () -> labelEffect != TextEffect.SHADOW);
    hideIf(
        "labelEffectColor",
        () ->
            labelEffect == TextEffect.NONE
                || (labelEffect == TextEffect.SHADOW && !labelOverrideShadow));
  }

  /**
   * The bind was registered (field initializer) while still unbound, so OneConfig's hidden vanilla
   * Controls mirror was created with no key. Loading the saved key writes it into the bind but not
   * into that mirror, and the first screen Minecraft opens runs OneConfig's reconcile, which sees
   * an unbound mirror, clears the bind and saves it. Push the loaded key to the mirror now, before
   * any screen opens (seen on OneConfig 1.9.5).
   */
  @Override
  protected void onInitialized(Tree tree) {
    KeybindManager.refreshMinecraftBinding(toggleKey);
    if (labelFont == LabelFont.POPPINS) {
      labelFontName = POPPINS;
    }
    labelFont = null;
    if (offScreenArrows != null) {
      arrowsFor = offScreenArrows.picked();
      offScreenArrows = null;
    }
    // Read each time the page opens, so fonts added since then are listed.
    Iterable<String> labels = () -> fontChoices("Minecraft", "Poppins").iterator();
    Iterable<String> values = () -> fontChoices(MINECRAFT, POPPINS).iterator();
    tree.getProp("labelFontName").addMetadata("options", labels);
    tree.getProp("labelFontName").addMetadata("optionValues", values);
  }

  /**
   * The font dropdown's entries, as in OneConfig's HUD editor: the built-in fonts, the added ones,
   * and the picked one even if its file is gone.
   */
  private static List<String> fontChoices(String minecraft, String poppins) {
    List<String> choices = new ArrayList<>(List.of(minecraft, poppins));
    List<String> added = PlayerFonts.families();
    choices.addAll(added);
    if (!List.of(MINECRAFT, POPPINS).contains(labelFontName) && !added.contains(labelFontName)) {
      choices.add(labelFontName);
    }
    return choices;
  }

  /** Plays the urgency sound now, with a OneConfig toast if its id isn't a known sound. */
  @Button(
      title = "Test Sound",
      text = "Play",
      category = GENERAL,
      subcategory = SOUND,
      description = "Plays the sound as it would sound in a round.")
  public static void testUrgencySound() {
    AlertSounds.play(true);
  }

  /** The colour for the customer to serve first, if the player wants one. */
  public static Labels.Highlight highlight(PlateMatch match) {
    return highlightMatch
        ? new Labels.Highlight(match.urgentSeatId(), matchColor.getArgb())
        : Labels.Highlight.NONE;
  }

  /** Whether the player hid the game's own display of this kind. */
  public static boolean hidesIndicator(IndicatorKind kind) {
    return switch (kind) {
      case ALERT -> hideAlerts && !alwaysShowNew;
      case SPEECH -> hideBubbles;
      case MOOD_HAPPY, MOOD_NEUTRAL, MOOD_ANGRY -> hideMoods;
      case ORDER_TAG -> hideOrderNumbers;
      case SERVED_TEXT -> hideAddedSeconds;
    };
  }

  /** The colour pickers' current values (ARGB). */
  public static UrgencyColours urgencyColours() {
    return new UrgencyColours(
        greenColor.getArgb(), yellowColor.getArgb(), redColor.getArgb(), orderingColor.getArgb());
  }

  /**
   * Flips the arrows switch through its property (so an open GUI follows), saves, and reports. Does
   * nothing while the mod is off, where the change would not show.
   */
  public static void toggleArrows() {
    if (!modEnabled) {
      return;
    }
    boolean on = !showArrows;
    Tree tree = INSTANCE.getTree();
    Property<?> property = tree != null ? tree.getProp("showArrows") : null;
    if (property != null) {
      property.setAs(on);
    } else {
      showArrows = on;
    }
    INSTANCE.save();
    Messages.toggled(on);
  }
}
