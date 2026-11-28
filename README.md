# Restaurant Rusher

A client-side Fabric mod for Mineplex's Restaurant Rush (Minecraft 26.3).

- Arrows at the screen edge point at every seated customer.
  - Before the order is taken, an arrow shows the seconds left to take it.
  - Once it's taken, it shows the order number and the seconds left on it (`#7 41s`).
- Customers on screen get the same label over their seat.
- A movable HUD lists all of them.

The mod only reads what the client already sees. It sends nothing to the server.

## Installing

Put the jar in your `mods` folder along with:

- [Fabric Loader](https://fabricmc.net/use/) and [Fabric API](https://modrinth.com/mod/fabric-api)
- [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin)
- [OneConfig](https://polyfrost.org/projects/oneconfig/) 1.9.5 or newer

Open the settings through OneConfig or with `/restaurantrusher config`. Move the customer list in
the OneConfig HUD editor. `/restaurantrusher` turns the arrows on and off. So does the "Toggle
Customer Arrows" key, which has no key until you set one, because Restaurant Rush already uses WASD
and 1–5.

## Building

```
./gradlew build   # jar in build/libs/
./gradlew format  # format the Java sources (Google Java Style)
```

The Java sources follow the Google Java Style Guide, and `build` fails on unformatted Java, so run
`format` before you commit. The Kotlin HUD follows Google's Android Kotlin style guide.

Gradle has to run on **Java 25**. You don't have to set this up yourself, and `JAVA_HOME` can point
at any JDK:

1. Gradle uses an installed JDK 25 from the usual install locations.
2. If your JDK 25 is somewhere else, set the `JDK25_HOME` environment variable to its folder.
3. If it finds none, Gradle downloads one into `~/.gradle/jdks` the first time you build.

To force a specific JDK, add `org.gradle.java.home=/path/to/jdk-25` to your own
`~/.gradle/gradle.properties`. Don't add it to the project's file.

## Testing

```
./gradlew test                                   # unit tests
./gradlew runClientGameTest [-Pbackend=vulkan]   # starts a real client, about a minute
```

- **Replay tests** check the customer tracker against recorded Restaurant Rush rounds. The
  recordings aren't part of this repository, so the replay tests skip themselves when the
  recordings aren't there. If you have them, put the folder at `../rr-data` or set `RR_DATA_DIR`
  (or `-Prr_data_dir=...`).
- **Game test** screenshots go to `build/run/clientGameTest/screenshots/`.

## License

Copyright (C) 2026 gotmemes

This mod is free software under the GNU Lesser General Public License, version 3 only. See
[COPYING.LESSER](COPYING.LESSER), and [COPYING](COPYING) for the GNU General Public License it
builds on.
