# Camps

A Paper plugin for Minecraft 1.21.11: a camp you carry in your pocket. Set it up anywhere, build in it, and pack it
up again with everything inside. It's a port of the [Camps](https://gitlab.com/ApolloX939/camps) mod for Luanti.

## Playing

- **Set up a camp** by placing a Camp item. The land is saved and replaced by a 9x9 camp floor with a camp node (a
  lodestone) in the middle, and you're moved into it.
- **Right-click the camp node** to manage the camp: its name, whether anyone can build in it, its members (up to
  12), its color, whether its air shield shows, and its upgrades.
- **Give a packed camp its own look**: click the look button in the manage window with any item, and the packed camp
  item looks like that item (it's only copied; you keep it). Click it with nothing to go back to the lodestone. Set up,
  it's a normal camp node.
- **Punch the camp node** to see the camp's area for a minute (punch it again to hide it).
- **Sneak-punch the camp node** (or dig it) to pack the camp up. Everything in it, chests and all, goes into the camp
  item, and the land comes back as it was: ladders, doors, beds, torches, plants, paintings, item frames and armor
  stands included. The same goes for the ring of land that comes back when you take out a Size Upgrade.
- **Sneak-punch a floor block** to swap it between base (concrete) and stained glass.
- **Right-click a floor block with a dye** to give it its own color; a water bucket washes it off.

There used to be a Camp Cube Upgrade (walls and a ceiling of camp base). Camps that had it keep those blocks, which are
ordinary blocks now; an unused upgrade does nothing.

Only the owner, members, and (if it's open) anyone can build in a camp. The camp's own blocks can't be broken, and
liquids can't flow in through its walls and ceiling (the air shield).

## Items

| Item | Base item | Recipe |
| --- | --- | --- |
| Camp Frame (2) | Iron bars | Iron ingots in an X |
| Spatial Core | Heart of the sea | Gold and diamonds around redstone |
| Air Shield Emitter | End rod | Glass over iron and redstone |
| Dimensional Anchor | Crying obsidian | Obsidian, ender eyes and a frame |
| Camp | Lodestone | Frames around an emitter, a core and an anchor |
| Camp Size Upgrade | Amethyst shard | Four frames around a core: the camp grows by 3 on each side (up to 4 upgrades, 33x33) |
| Camp Data Tool | Recovery compass | No recipe (admins give it) |

The Camp Data Tool copies a packed camp as a short code, lists a camp's blocks, and (with `camps.paste`) pastes a
code into an empty camp. Codes are kept on the server; `/camps export` makes a file of one to take to another server.

## Commands

| Command | Who | What |
| --- | --- | --- |
| `/camp_recover [id]` | Everyone | Lists your packed camps, or gives you one's item back |
| `/camp_recover <id> <player>` | Admins | The same for someone else |
| `/camp-transfer <player>` | Everyone | Offers the camp you're standing in to an online player. If they accept within a minute it's theirs, and you become a member |
| `/camp_give <id> [player]` | Admins | A camp's item |
| `/camps_admin` | Admins | Every camp: go there, repair its node, manage it, pack it up, get its item |
| `/camps give <item> [player] [amount]` | Admins | Camp items: `frame`, `core`, `emitter`, `anchor`, `camp`, `size`, `tool` |
| `/camps export <code>` | Admins | Writes `plugins/Camps/exports/<code>.camp` |
| `/camps import <file>` | Admins | Reads a file from `plugins/Camps/exports/` as a new code |
| `/camps reload` | Admins | Reloads `config.yml` |

Permissions: `camps.use` (everyone), `camps.admin` and `camps.paste` (ops).

## Settings

`plugins/Camps/config.yml`:

```yaml
disabled-worlds: []       # worlds camps can't be set up in
gap: 1                    # blocks kept free between camps
air-shield: true          # keep water and lava out of camps
individual-colors: true   # dye single camp blocks
craft: true               # the crafting recipes
```

Camps also respect GriefPrevention claims, WorldGuard regions and BentoBox islands: you can only set up a camp (or
grow one) where you could build.

## Building

Needs Docker (Gradle and Java 21 run in a container):

```sh
./build.sh build
```

The plugin is `build/libs/camps-mc-<version>.jar`.

## License

MIT; see [LICENSE](LICENSE).
