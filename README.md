# Wither's Requiem

Forge 1.20.1 mod: Wither-themed death screen, other-player death banner and Last Man Standing cinematic.

## Ghost abilities

Choose Spectate after a hardcore death, or use `/gamemode spectator` in a test world. The four diamonds show your bound keys and independent recharge times. Right click (Use) cycles the rescue target without moving the camera. The selected survivor in your dimension glows for you, and the target panel shows their hearts. The arrow keys still change the spectator camera. Move clear of solid blocks to cast. You can rebind each ability in Controls.

| Default key | Ability | Effect | Recharge |
| --- | --- | --- | --- |
| 1 | Dead Hard | The selected survivor gains Fortified for 1.5 seconds followed by 20 seconds of No Target. Three larger orange shields orbit for 5 seconds, with 50% slowness for 60 seconds. | 5 min |
| 2 | Ghostly Possession | Aim at a non-boss mob within 50 blocks or watch it directly. Move with the movement keys and steer with the mouse. Jump ascends and Sprint descends in water or flight. Attack strikes a nearby mob. The purple diamond drains over 3 minutes and shows the remaining time. Press 2 again to release. The mob hunts players after release and drops no death loot or experience. | 10 min |
| 3 | Spectral Decoy | Copy the selected survivor and draw hostiles within 50 blocks to the copy. The survivor gains No Target for 12 seconds. When the copy disappears, Darkness and Weakness start and last 30 seconds. | 10 min |
| 4 | Neuralized | Aim the rotating green chevrons at the landing spot and lob the orb. It travels in an arc, bursts on terrain or liquid, and can strike a creature on the way down. The splash infects mobs, bosses and players within 4 blocks for 15 seconds. Infected entities take 15% more damage and attract hostile mobs. An infected player takes targeting priority. | 3 min |

While possessing a mob, press Use (right click by default) to trigger the action shown on screen. Creepers ignite their fuse. Endermen blink onto a visible block with enough room within 32 blocks (3-second recharge). Blazes and ghasts launch fireballs (2 seconds). Mobs with a native ranged attack, including bow-equipped skeletons, armed drowned, snow golems and llamas, attack the mob under your crosshair within 32 blocks (1.5 seconds).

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

Both `reset` and `set` accept `all`, `dead_hard`, `possession`, `decoy` and `neuralized`. Setting a timer to zero makes the ability ready. The next successful cast starts its normal cooldown. Active effects and possession durations run on their own timers.

## End battle

Players in the End hear Vocatis Inanis while a living Ender Dragon is present. At the beginning of the encounter the dragon's words appear on screen. The soundtrack loops during long fights and fades when the dragon dies or the listener leaves the End.

Install the same version of Wither Requiem on the server and every client. Each player can choose English or Spanish in Minecraft's language settings.

## Music credits
- "Shadowlands 1 - Horizon" (death screen) — Kevin MacLeod (incompetech.com), CC BY 4.0
- "SCP-x6x (Hopes)" (Last Man Standing) — Kevin MacLeod (incompetech.com), CC BY 4.0
  https://creativecommons.org/licenses/by/4.0/

- "Vocatis Inanis" (End battle), Tower Defense Simulator OST. Audio supplied for this event.
