# Changelog técnico

Detalle para quien toca el código. El resumen para jugadores está en `CHANGELOG.md`.

## 1.13.0

- `client/Home` reemplaza `TitleScreen` (y la lista de servidores si hay uno guardado) en `ScreenEvent.Opening`.
- `Home.corruption()` va de 0 a 1, una vez por sesión: empieza a los 6 s (caída de 3 s) o 0,3 s después de un clic (caída de 1,8 s). Antes de llegar a 1, los botones llaman a `poke` en vez de a su acción.
- Logo: tres capas de 1024×295 sobre el mismo lienzo (`title_minecraft`, `title_name`, `title_hardcore`).
- `client/ButtonStyle` sustituye el `blitNineSliced` de `AbstractButton` cuando `corruption() >= 0.6`; los deslizadores solo se tintan (`PurpleButtonMixin`).
- `client/Backdrop` reemplaza la tierra de `Screen.renderDirtBackground` (`BackdropMixin`); `ClearListMixin` quita los tres blits de tierra de `AbstractSelectionList.render`. `options_background.png` y `light_dirt_background.png` van en negro para lo demás.
- `PurpleLoadingMixin` tiñe `ForgeLoadingOverlay`; la primera ventana de Forge no se puede cambiar.
- Fuera del repositorio, pero dentro del jar: `textures/gui/storm/` (imágenes de terceros, todos los derechos reservados; el jar no se publica) y `server.txt` (dirección del servidor; sin él se usa la primera de `servers.dat`).

## 1.12.0

- `Possession.tick`: la comida del poseído queda en 17 (antes 20). Permite correr, pero no hay regeneración natural (exige 18 o más).
- `Possession.feed` (desde `EntityInteract` sobre el jugador poseído): lingote de hierro cura 25 al gólem; `Animal.isFood` cura la nutrición del alimento, o 2.
- `Possession.ghostKill`: cancela `LivingDropsEvent` y pone en 0 `LivingExperienceDropEvent` cuando mata un poseído o su cuerpo. Excluye el tag `possession_immune` y la Wither Storm.
- Nuevo mixin común `ExperienceOrbMixin`: redirige `isSpectator` en `tick` y `getNearestPlayer` en `scanForEntities`.
- `Possession.wearsBody(Player)`: en servidor usa la posesión activa; en cliente, la forma de Walkers.

## 1.11.4

- Walkers copia el uso de objetos al cuerpo y llama `updatingUsingItem` cada tick, sin detenerlo. `ride()` llama `shape.stopUsingItem()` si el fantasma no está usando nada (bucle de `entity.generic.drink`).

## 1.11.0 a 1.11.3 (voz y Mango)

- `VoicePlugin`: un poseído envía `EntitySoundPacket` con su audio Opus sin tocar, desde su propia entidad, a supervivientes y otros poseídos a menos de 32 bloques (10 susurrando). No usa radio y no recibe a muertos ni radio.
- Los filtros por mob (`MobVoice`) se probaron y se retiraron.
- `MangoKeeper`: Mango se descarta si su dueño muere o es espectador sin poseer, y se olvida al desconectarse.
- `Mango`: sobre un cuerpo de Walkers se posa en la cabeza; sigue a su dueño bajo el agua; sin `FloatGoal`.
- `PossessedPowers.BOTTLES`: la bruja tiene 8 pociones en la barra; `GhostHud` y `ClientEvents` muestran la barra y permiten la rueda solo para ella.
- `recipes/radio.json`: acepta `amethyst_shard` o `quartz`.

## 1.7.0 a 1.10.0

- `MobPower` y `PossessedPowers`: habilidades propias por mob y segundas habilidades; rivalidades por cerebro en `PossessedLife.preys`.
- `client/AimGuide`: apuntar manteniendo clic derecho; al soltar envía `Net.PilotInput`.
- `entity/Mango`, `client/MangoRenderer`, `server/MangoKeeper`: loro propio, `/mango`, sin daño posible, objetivos de loro vanilla.
- `server/MangoEcho` y `server/Mimicry`: con Simple Voice Chat (opcional), repite la última frase de su dueño; solo en memoria.
- Mixins nuevos: `AvoidGoalMixin`, `PhantomSpawnerMixin`, `CameraMixin`, `TeamColorMixin` y los accessors de objetivos.

## Pruebas

`./gradlew clean build` y `./gradlew runGameTestServer`: 37 pruebas en 1.12.0. No cubren audio real ni varios jugadores.
