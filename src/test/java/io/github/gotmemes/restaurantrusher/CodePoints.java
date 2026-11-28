package io.github.gotmemes.restaurantrusher;

/** Strings written as code points: the resource pack's glyphs are invisible in source. */
public final class CodePoints {

  private CodePoints() {}

  /** The string of {@code codePoints}, in order. */
  public static String of(int... codePoints) {
    return new String(codePoints, 0, codePoints.length);
  }
}
