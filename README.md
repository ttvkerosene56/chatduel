# Chat Duel

A client-side Fabric mod for Minecraft 1.21.11 that lets Twitch viewers queue up to duel you by typing `!duel TheirIGN` in chat.

## Features

- On-screen queue of viewers waiting to duel
- Send or skip each duel with a keybind
- Optional auto mode with a cooldown
- No Twitch login or token needed

## Law Book

Beat the streamer and you write a law for the stream.

1. After a duel request is sent, your next death counts as a loss and your opponent's death as a win. If the server doesn't really kill players, press **H** (won) or **J** (lost). Set `autoResult=false` to only use the keys.
2. If you lost, that viewer types `!law no golden apples` in Twitch chat.
3. The law stays on screen, and is saved in `config/chatduel-laws.txt`.

There are at most 5 laws (a sixth replaces the oldest). `/laws veto <number>` removes any law. Winning 3 in a row earns a burn: `/laws burn <number>`. Streak and burns reset when the game restarts. Auto mode waits until there is a result; `/laws cancel` clears a duel that never happened.

## Moving the overlay

Type `/laws hud`, drag, then press Esc. You can also set `hudX` and `hudY` in `config/chatduel.properties` (restart after editing). Lunar Client's HUD editor is not supported.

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
| H | Record that you won |
| J | Record that you lost |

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
keyWon=H
keyLost=J
hudX=4
hudY=4
autoResult=true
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
