# Obsidian - Flashback Addon

A client-side Fabric addon that adds extra cinematic tools to [Flashback](https://modrinth.com/mod/flashback).

## Requirements

| | Version |
|---|---|
| Minecraft | 1.21.4 |
| Fabric Loader | 0.16+ |
| Fabric API | any for 1.21.4 |
| Flashback | 0.39.9 for Minecraft 1.21.4 (exact) |

Install Flashback separately from Modrinth. Obsidian does not include it.

## Building

```
./gradlew build        # jar in build/libs/
./gradlew test         # unit tests only
./gradlew runClient    # dev client with Flashback loaded
```

Requires Java 21.

## Credits

UI font: [Sora](https://github.com/sora-xor/sora-font) by the Sora Project Authors, licensed under the SIL Open Font License 1.1 (see `src/main/resources/assets/obsidian/font/sora-ofl.txt`; the editor copy in `assets/obsidian/imgui/` is a Medium-weight subset under the same license).

## Status

Early development. See [CHANGELOG.md](CHANGELOG.md).
