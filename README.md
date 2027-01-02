# Chat Duel

A client-side Fabric mod for Minecraft 1.21.11 that lets Twitch viewers queue up to duel you by typing `!duel TheirIGN` in chat.

## Features

- On-screen queue of viewers waiting to duel
- Send or skip each duel with a keybind
- Optional auto mode with a cooldown
- No Twitch login or token needed

## Requirements

- Minecraft 1.21.11
- Fabric Loader
- Fabric API

## Install

1. Build the mod (see below), or download the `chatduel` artifact from the **Actions** tab.
2. Put the jar (not the `-sources` one) in your `mods` folder, along with Fabric API.
3. Launch the game.

## Controls

| Key | Action |
| --- | --- |
| Y | Send the duel to the next viewer |
| K | Skip the next viewer |
| U | Toggle auto mode (off by default) |

You can rebind these under Options → Controls → Key Binds.

## Config

Created on first launch at `config/chatduel.properties`. Restart the game after editing it.

```properties
enabled=true
channel=ttvkerosene56
command=duel %s
cooldownSeconds=30
keyAccept=Y
keySkip=K
keyAuto=U
```

- `enabled`: set to `false` to disable the mod
- `channel`: your Twitch channel name
- `command`: the duel command without the `/`, where `%s` is the viewer's IGN
- `cooldownSeconds`: minimum wait between auto duels
- `keyAccept`, `keySkip`, `keyAuto`: keybinds as a key name (`Y`, `K`, `U`, `F6`, `SPACE`, `NONE`) or full Minecraft key (`key.keyboard.y`, `key.mouse.4`)

## Building

Requires JDK 21.

```bash
./gradlew build
```

On Windows, use `gradlew build`. The jar will be in `build/libs`. GitHub Actions also builds it on every push.

## Note

Some servers don't allow automated commands. Check the rules before using auto mode.
