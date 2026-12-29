# HoloInventory

[![CurseForge downloads](https://cf.way2muchnoise.eu/1899401.svg)](https://www.curseforge.com/minecraft/mc-mods/holoinventory-modern)

Shows what is inside the block or entity you are looking at, as a hologram over it. It works on chests and other
containers, machines, tanks, minecarts, chest boats and villager trades. A port of
[GTNewHorizons/HoloInventory](https://github.com/GTNewHorizons/HoloInventory) (tag `2.6.0-GTNH`), originally by Dries007,
to Minecraft 1.20.1 (Forge, Fabric) and 1.21.1, 26.1.2, 26.2, 26.3 and 26.4 (NeoForge, Fabric). Not affiliated with the
GTNH team.

## Usage
Install it on both the client and the server. The Fabric builds also need Fabric API. Look at a container and its contents appear over it. **Numpad 5**
(Controls > Holo Inventory > HoloGlasses) turns the hologram on and off. On a server without the mod nothing is shown.

Unopened loot chests and containers locked with a key you don't hold show nothing. A claim or protection mod that only
cancels the click to keep a container shut is not detected, so the hologram still shows what is inside.

With HBM's Nuclear Tech Mod (NTM Continuum or NTM NEXT), looking at any part of a multiblock machine shows what the
machine holds. NTM is not required.

## Commands
- `/holoinventory reset`: clear the client's cache.
- `/holoinventory reload`: clear the client's cache. For operators it also reloads the server's config file. On a
  server, edit your own client's settings with the game closed.
- `/holoinventory overrideName <name>`: give a hologram name to the next inventory you right click (names show only
  with `renderName=true`).
- `/holoinventory ban`: no hologram for the next inventory you right click (operators only on a server).
- `/holoinventory unban [name]`: list the banned ones, or take one off the list (operators only on a server).

## Config
Settings are in `config/holoinventory.properties`, with the same names as the original. The defaults are the original's,
except `renderName` and `rotateItems`, which are off as in the GTNH pack:

- `keyMode` (`1`): `0` always shown, `1` the key toggles, `2` shown while held, `3` hidden while held.
- `renderScaling` (`1.0`): size of the hologram.
- `colorEnable` (`false`), `colorAlpha`, `colorRed`, `colorGreen`, `colorBlue`: a background behind the hologram.
- `renderName` (`false`), `renderText`, `renderSuffixDarkened`: the name, the stack sizes, grey size letters.
- `renderThirdPerson` (`false`): show the hologram in third person too.
- `renderMultiple` (`true`): draw several copies of an item for larger stacks.
- `rotateItems` (`false`): spin the items.
- `enableEntities` (`true`), `syncFreq` (`2`): holograms on entities, and seconds between their updates.
- `enableStacking` (`true`): show equal stacks as one.
- `mode` (`0`): `0` everything, `1` sorted by count, `2` to `6` the 1, 3, 5, 7 or 9 largest stacks.
- `cycle` (`0`): above 0, one stack at a time for that many ticks each.
- `filterItemsByNEI` (`true`): while NEI's inventory search is on (double click its search field), show only the stacks
  that match. Needs NEI Rewrite 1.5.0 or newer; without it the hologram shows everything.

## Differences from the 1.7.10 mod
- No HoloInventory glasses item.
- Screen overlays such as the pumpkin mask and the vignette are drawn over the hologram, not under it.
- `overrideName` also works on minecarts and villagers, and on a double chest it renames double chests only.

## Building
The build compiles against NEI Rewrite (1.5.0 or newer), so set `NEI_DEV_DIR` to a folder holding its jars, named
`notenoughitems-DEV-<version>-<loader>.jar` (renamed release jars work). Then, for one version:

```
python3 tools/sync.py 26.2
cd Versions/26.2
./gradlew build
```

License: LGPL-3.0-or-later. The original mod is MIT, see `THIRD_PARTY_NOTICES.md`.
