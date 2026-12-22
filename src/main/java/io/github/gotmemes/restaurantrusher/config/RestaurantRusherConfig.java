package io.github.gotmemes.restaurantrusher.config;

import io.github.gotmemes.restaurantrusher.RestaurantRusherClient;
import io.github.gotmemes.restaurantrusher.core.Urgency;
import io.github.gotmemes.restaurantrusher.core.UrgencyColours;
import io.github.gotmemes.restaurantrusher.util.AlertSounds;
import io.github.gotmemes.restaurantrusher.util.Messages;
import org.polyfrost.compose.render.PolyColor;
import org.polyfrost.oneconfig.api.config.v1.Config;
import org.polyfrost.oneconfig.api.config.v1.Property;
import org.polyfrost.oneconfig.api.config.v1.Tree;
import org.polyfrost.oneconfig.api.config.v1.annotations.Button;
import org.polyfrost.oneconfig.api.config.v1.annotations.Color;
import org.polyfrost.oneconfig.api.config.v1.annotations.Dropdown;
import org.polyfrost.oneconfig.api.config.v1.annotations.Keybind;
import org.polyfrost.oneconfig.api.config.v1.annotations.MasterToggle;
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

  @Dropdown(
      title = "Off-Screen Arrows",
      options = {"Always", "Yellow And Red", "Red Only", "Never"},
      category = GENERAL,
      subcategory = "Arrows",
      description =
          "Which customers you can't see get an arrow: at the screen edge, or on the ring around"
              + " the crosshair in first person. The labels over the seats you can see stay.")
  public static OffScreenArrows offScreenArrows = OffScreenArrows.ALWAYS;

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
  // ("Off-Screen Arrows" picks which customers get one).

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
      description = "15 % of the time left or less (the card's red).")
  public static PolyColor redColor = new PolyColor(0xFF000000 | Urgency.RED.cardRgb);

  // --- Urgency Sound: once when a customer turns red (UrgencyAlarm). Independent of the arrows.

  @Switch(
      title = "Play Sound When Red",
      category = GENERAL,
      subcategory = SOUND,
      description =
          "A sound when a customer turns red: 4.5 s left to take their order, or their card at"
              + " 15 %. Not for customers already red when you join.")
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

  @Dropdown(
      title = "Font",
      options = {"Minecraft", "Poppins"},
      category = GENERAL,
      subcategory = LABELS)
  public static LabelFont labelFont = LabelFont.MINECRAFT;

  @Dropdown(
      title = "Text Effect",
      options = {"None", "Shadow", "Outline"},
      category = GENERAL,
      subcategory = LABELS,
      description =
          "Drawn behind the text and the smooth arrow. Outline is OneConfig's full shadow.")
  public static TextEffect labelEffect = TextEffect.SHADOW;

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
              + " on labels scaled by distance. Poppins takes any size.")
  public static float labelScale = 1f;

  @Switch(title = "Label Background", category = GENERAL, subcategory = LABELS)
  public static boolean labelBackground = true;

  @Color(title = "Background Colour", category = GENERAL, subcategory = LABELS)
  public static PolyColor labelBackgroundColor = new PolyColor(0x90000000);

  @Slider(
      title = "Corner Radius (px)",
      min = 0,
      max = 6,
      step = 1,
      category = GENERAL,
      subcategory = LABELS)
  public static int labelRadius = 2;

  // --- Customer List: its position and text style are in the HUD editor.

  @Switch(
      title = "Show Customer List HUD",
      category = GENERAL,
      subcategory = "Customer List",
      description =
          "A movable list of every waiting customer, most urgent first."
              + " Place it in the HUD editor.")
  public static boolean showCustomerList = true;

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
          "offScreenArrows",
          "showOrderSeconds",
          "arrowScale",
          "edgeMargin",
          "arrowStyle",
          "arrowSmoothing",
          "labelFont",
          "labelEffect",
          "labelEffectColor",
          "labelBold",
          "labelScale",
          "labelBackground",
          "labelBackgroundColor",
          "labelRadius",
          "ringRadius",
          "scaleLabelsByDistance"
        }) {
      addDependency(option, "showArrows");
    }
    for (String option :
        new String[] {"arrowScale", "arrowStyle", "arrowSmoothing", "ringRadius"}) {
      hideIf(option, () -> offScreenArrows == OffScreenArrows.NEVER);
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
    hideIf("customSoundId", () -> urgencySound != AlertSound.CUSTOM);
    addDependency("labelBackgroundColor", "labelBackground");
    addDependency("labelRadius", "labelBackground");
    hideIf("labelEffectColor", () -> labelEffect == TextEffect.NONE);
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

  /** The colour pickers' current values (ARGB). */
  public static UrgencyColours urgencyColours() {
    return new UrgencyColours(greenColor.getArgb(), yellowColor.getArgb(), redColor.getArgb());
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
