# Yutnori (Paper + Kotlin plugin)

This workspace is set up for **Minecraft Paper plugin development using Kotlin**.

## Requirements

- Java 21 (recommended: Temurin)
- Gradle (wrapper will be generated on first run)

## Build

Build a distributable plugin jar (shaded output):

```bash
./gradlew build
```

The output will be:

- `build/libs/yutnori-plugin-<version>.jar`

## Local server run (dev)

1) Put a Paper server jar for **Minecraft 1.21.1** into `server/` as `paper.jar`.

2) Start the server:

```bash
cd server
./run.sh
```

3) Build + deploy the plugin into `server/plugins/`:

```bash
./gradlew devBuild
```

4) For fast iteration, do build+deploy+server restart in one go:

```bash
./gradlew devCycle
```

Stop the server:
```bash
./gradlew devStop
```

## Test command

In-game:

- `/yut`

## Notes

- Main plugin class: `com.mathrabbit1028.yutnori.YutnoriPlugin`
- Plugin descriptor: `src/main/resources/plugin.yml`
