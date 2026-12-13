# Wither's Requiem

**Documentación completa: [DOCUMENTACION.md](DOCUMENTACION.md)**

Forge 1.20.1 mod: Wither-themed death screen, other-player death banner and Last Man Standing cinematic.

## Ghost abilities

Choose Spectate after a hardcore death, or use `/gamemode spectator` in a test world. The four diamonds show your bound keys and independent recharge times. Right click (Use) cycles the rescue target without moving the camera. The selected survivor in your dimension glows for you, and the bottom spectator bar shows their hearts and frames their head. Every survivor also shows a small name and their vanilla hearts above their head, even through walls. Anyone under an ability gets an outline in that ability's colour (orange shield, green toxin, blue hiding). A toxic creature also gets a glowing pixel-art ring on the floor that stays on the ground when it jumps, green arrows that keep falling around it, and sickly green hearts, and a Fortified survivor's hearts turn golden. Where a toxin lands, a large area marker the size of the splash fades in and out. Every effect fades in when it starts and out when it ends, and a very faint glow in the ability's colour edges your screen while one is on you. The toxin is aimed in two steps: press its key to aim (spinning arrow heads and a skull mark the spot or the creature in the way), then click to throw. Pressing the same key again, or any other ability key, cancels. Every ability works this way: possession highlights every creature around you, even through walls, and a click confirms; the rescue and decoy abilities confirm the selected survivor with a click. The decoy copies the survivor's skin and equipment, but it is pale, see-through, glowing, has no name tag and dances, and it vanishes in a smoke bomb, and each ability has a quiet sound and a few particles; the toxin shows its real 4-block splash ring and a possessed creeper shows its real blast ring. The arrow keys still change the spectator camera. Move clear of solid blocks to cast. You can rebind each ability in Controls.

| Default key | Ability | Effect | Recharge |
| --- | --- | --- | --- |
| 1 | Dead Hard | The selected survivor gains Fortified for 1.5 seconds followed by 20 seconds of No Target. Four golden 3D shields orbit for 5 seconds, with 50% slowness for 60 seconds. | 5 min |
| 2 | Ghostly Possession | Aim at a non-boss mob within 50 blocks or watch it directly. You become that animal: its body, size, health, movement, swimming, flying and attack are yours, and you walk with the normal movement keys. You have no inventory or hotbar and cannot place or break blocks or use items. You can hit players with the animal's own attack, and every blow carries the animal's own strength plus its weapon. Hostile mobs ignore you, and you earn no advancements while inside an animal, and a possessing ghost counts as a spectator for sleeping and for monster spawning. Tamed horses, donkeys, mules and llamas can be borrowed and come back unharmed. Cows and goats can share milk (no bucket, 90 s recharge) to cure nearby survivors. Tamed pets, named animals, villagers, raiders, mounted or leashed mobs, bosses and the creatures of Wither Storm mods cannot be possessed. The animal is also saved with you, so a crash cannot lose it. If the body is destroyed you return as a ghost. The purple diamond drains over 3 minutes and shows the remaining time. Press 2 again to release. The animal hunts players after release and drops no death loot or experience. | 10 min |
| 3 | Spectral Decoy | Copy the selected survivor and draw hostiles within 50 blocks to the copy. The survivor gains No Target for 12 seconds. When the copy disappears, Darkness and Weakness start and last 30 seconds. | 10 min |
| 4 | Neuralized | Aim the rotating green chevrons at the landing spot and lob the orb. It travels in an arc, bursts on terrain or liquid, and can strike a creature on the way down. The splash infects mobs, bosses and players within 4 blocks for 15 seconds. Infected entities take 15% more damage and attract hostile mobs. An infected player takes targeting priority. | 3 min |

While possessing a mob, press Use (right click by default) to trigger the action shown on screen: its icon, name and recharge bar sit under the crosshair. Besides the moves below, many animals have their own (horses charge a jump, chickens lay eggs, evokers summon fangs, llamas spit, shulkers fire bullets, neutral mobs get angry), and animals that would hand out items never do. Creepers ignite their fuse. Endermen blink onto a visible block with enough room within 32 blocks (3-second recharge). Blazes and ghasts launch fireballs (2 seconds). Mobs with a native ranged attack, including bow-equipped skeletons, armed drowned, snow golems and llamas, attack the mob under your crosshair within 32 blocks (1.5 seconds).

World time controls durations and cooldowns (20 ticks per second). Cooldowns survive reconnects. Boss integrations can add entity types to the `witherrequiem:possession_immune` data pack tag.

## Testing ghost cooldowns

With cheats enabled or operator permission level 2, use the following commands in chat. The optional player argument accepts an online name or a selector such as `@a`. Omitting it selects the player running the command. From the server console, specify a player or selector.

| Command | Result |
| --- | --- |
| `/cdtest cooldown reset` | Make all four of your ghost abilities ready immediately. |
| `/cdtest cooldown reset neuralized` | Recharge your aggressive toxins so you can fire again. |
| `/cdtest cooldown reset all @a` | Recharge every online player's ghost abilities. |
| `/cdtest cooldown set possession 5` | Set your current possession cooldown to five seconds to watch it expire on the HUD. |
| `/cdtest cooldown status @a` | List the remaining time for each player and ability. Open chat to read the results while spectating. |
| `/cdtest fx decoy` | Place your own decoy three blocks in front of you to see what other players would see. |
| `/cdtest fx toxin [targets]` | Apply the toxin to yourself or to the selected creatures (for example `@e[type=zombie,limit=1]`). |
| `/cdtest fx shield` | Play the shield effect on yourself. |

Both `reset` and `set` accept `all`, `dead_hard`, `possession`, `decoy` and `neuralized`. Setting a timer to zero makes the ability ready. The next successful cast starts its normal cooldown. Active effects and possession durations run on their own timers.

## End battle

Players in the End hear Vocatis Inanis while a living Ender Dragon is present. At the beginning of the encounter the dragon's words appear on screen. The soundtrack loops during long fights and fades when the dragon dies or the listener leaves the End.

Install the same version of Wither Requiem on the server and every client. The improved animal possession system needs two small support libraries in the same mods folder; the game lists any that are missing when it starts. Each player can choose English or Spanish in Minecraft's language settings.

## Music credits
- "Shadowlands 1 - Horizon" (death screen) — Kevin MacLeod (incompetech.com), CC BY 4.0
- "SCP-x6x (Hopes)" (Last Man Standing) — Kevin MacLeod (incompetech.com), CC BY 4.0
  https://creativecommons.org/licenses/by/4.0/

- "Vocatis Inanis" (End battle), Tower Defense Simulator OST. Audio supplied for this event.


## Bundled libraries

The jar carries its two support mods inside it (Forge Jar-in-Jar), so players only install `witherrequiem-<version>.jar`: Woodwalkers (MIT, by To_Craft) and Crafted Core (LGPL-3.0, by To_Craft). Each keeps its own licence file inside its nested jar and stays a separate mod that can be replaced by a newer version placed in `mods`.
