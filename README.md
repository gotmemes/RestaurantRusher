# Restaurant Rusher

A client-side only Fabric mod for Mineplex's Restaurant Rush (Minecraft 26.3)
that provides a helper HUD in tracking orders and customers.

- Arrows at the screen edge point at every seated customer.
  - Before the order is taken, an arrow shows the seconds left to take it.
  - Once it's taken, it shows the order number and the seconds left on it (`#7 41s`).
- In first person (Mineplex's "First Person" preference), the arrows sit on a ring around your
  crosshair instead: top means ahead, bottom means behind you, and the sides mean turn that way.
  They follow the way you face, so they stay right while you look down at a station.
- You can pick who gets an arrow, in any combination: customers at green, yellow or red, and
  customers the plate you hold matches. The labels over the customers you can see stay either way.
- Customers on screen get the same label over their seat. In first person, nearer customers' labels
  are bigger.
- A movable HUD lists all of them.
- Green, yellow and red follow the order card's colours. You can pick your own colours for all
  three in the settings, and for the `...` shown while an order is being taken.
- While you hold a customer's whole order, that customer's arrow, label and list row change colour.
  If several customers ordered the same, it is the one with the least time left. You can also hide
  the arrows and labels of everyone else until you serve it.
- "Always Show New Customers" keeps the customers waiting to order visible, whichever of these
  options hide other customers, arrows or exclamation marks.
- You can hide what the game itself shows over customers: the exclamation mark, the bubble
  with their order, the satisfaction face, the order number and the added seconds (`+17s`). Each has
  its own switch.
- An optional sound plays when a customer turns red. Pick it from a short list of Minecraft sounds,
  or type any sound id, including one from a resource pack.

Supports Mineplex's December 2026 update, including the new Peppermint Parlor map.

Open the settings through OneConfig or with `/restaurantrusher config`. Move the customer list in
the OneConfig HUD editor. `/restaurantrusher` turns the arrows on and off. So does the "Toggle
Customer Arrows" key, which has no default key. The switch on the mod's OneConfig card turns the
whole mod on and off.

[ko-fi](https://ko-fi.com/gotmemes)

## Installing

Put the jar in your `mods` folder along with:

- [Fabric Loader](https://fabricmc.net/use/) and [Fabric API](https://modrinth.com/mod/fabric-api)
- [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin)
- [OneConfig](https://polyfrost.org/projects/oneconfig/) 1.11.1 or newer

## Building

```
./gradlew build   # jar in build/libs/
./gradlew format  # format the Java sources (Google Java Style)
```

Gradle has to run on **Java 25**. This project can set it up automatically if not already installed.

## Testing

```
./gradlew test                                   # unit tests
./gradlew runClientGameTest [-Pbackend=vulkan]   # starts a real client, about a minute
```

- **Replay tests** check the customer tracker against recorded Restaurant Rush rounds. 
- **Game test** screenshots go to `build/run/clientGameTest/screenshots/`.

## License

Copyright (C) 2026 gotmemes

This mod is free software under the GNU Lesser General Public License, version 3 only. See
[COPYING.LESSER](COPYING.LESSER), and [COPYING](COPYING) for the GNU General Public License it
builds on.
