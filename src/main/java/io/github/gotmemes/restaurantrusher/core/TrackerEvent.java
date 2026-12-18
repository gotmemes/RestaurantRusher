package io.github.gotmemes.restaurantrusher.core;

/**
 * Something that happened to a customer, for logging and the replay tests.
 *
 * @param time when it happened (the tracker's clock)
 * @param number the order number, or -1 (an untaken customer has none)
 * @param x seat indicator x
 * @param z seat indicator z
 * @param detail a short note, e.g. the old number for {@link Type#NUMBER_FIXED}
 */
public record TrackerEvent(Type type, double time, int number, double x, double z, String detail) {

  public enum Type {
    /**
     * Mood shown: the order got its number. {@code time} is when the mood showed; {@code detail} is
     * where the number came from: {@code tag}, {@code card} or {@code counter}.
     */
    ORDER_ASSIGNED,
    /**
     * The seat's number was wrong: its order tag ({@code detail} "tag, was #N") or the completion
     * chat ({@code detail} "was #N") named another.
     */
    NUMBER_FIXED,
    /** The order was served; {@code detail} says whether by the {@code +Ns} text or by chat. */
    SERVED,
    /** The expiry chat named this order. */
    EXPIRED,
    /** The alert hid without the order being taken. {@code time} is when it hid. */
    LEFT_UNTAKEN,
    /**
     * A stage line arrived; {@code detail} is the {@link Stage} name. It is not about a seat, so
     * {@code number} is -1 and {@code x}, {@code z} are NaN.
     */
    STAGE
  }
}
