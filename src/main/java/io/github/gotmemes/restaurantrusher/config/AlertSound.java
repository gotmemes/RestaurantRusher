package io.github.gotmemes.restaurantrusher.config;

/**
 * The urgency sound's choices: vanilla sound events (a resource pack can replace any of them), or
 * {@link #CUSTOM}, which plays the sound id typed in {@link RestaurantRusherConfig#customSoundId}.
 * OneConfig labels each choice with the entry at its ordinal in the {@code options} of {@link
 * RestaurantRusherConfig#urgencySound}'s {@code @Dropdown}, so keep the two in the same order.
 */
public enum AlertSound {
  PLING("minecraft:block.note_block.pling"),
  BELL("minecraft:block.note_block.bell"),
  CHIME("minecraft:block.note_block.chime"),
  BIT("minecraft:block.note_block.bit"),
  /** The arrow-hit "ding" other mods use for alerts. */
  DING("minecraft:entity.arrow.hit_player"),
  VILLAGER_NO("minecraft:entity.villager.no"),
  LEVEL_UP("minecraft:entity.player.levelup"),
  ANVIL("minecraft:block.anvil.land"),
  CAT_MEOW("minecraft:entity.cat.ambient"),
  CUSTOM(null);

  /** The sound event id, or {@code null} for {@link #CUSTOM}. */
  public final String id;

  AlertSound(String id) {
    this.id = id;
  }
}
