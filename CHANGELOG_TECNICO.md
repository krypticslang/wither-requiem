# Changelog técnico

Detalle para quien toca el código. El resumen para jugadores está en `CHANGELOG.md`.

## 1.29.1

- Orden de dibujo de los logos en FinaleScreen igual al del menú.
- `nestMods` empaqueta además tres jars de `libs/`.

## 1.29.0

- `server/AdminCommand`; `ServerEvents.rearm/revive`; guardia en `Finale.stormFell`.

## 1.28.0

- Listas de créditos en FinaleScreen; ROLL 80, STICKS 38, invulnerabilidad de victoria 120 s.

## 1.27.0

- FinaleScreen reescrita: dibujo de personajes con partialTick, física de sprint-salto, tarjetas de estadísticas.

## 1.26.0

- El servidor se cierra al instante del wipe; CreditsMsg, números de ServerStatsCounter, protocolo nuevo.

## 1.25.0

- Glitch.freeze/fall, EndSong, WinScreenMixin (sin pausa).

## 1.24.0

- server/Finale (reloj y cierre en SavedData), FinaleMsg, FinaleScreen, Finales, WinScreenAccessor.

## 1.23.0

- Sin crystal.png; dragon_skip.ogg recortado de la canción; FadingMusic.skip.

## 1.22.0

- Equipo y skin leídos del jugador en el cliente; StormSong con deriva al volumen MUSIC; WrongSong tras la muerte; sin emblema wither.png.

## 1.21.0

- Reparto por lista de jugadores; sorteo con el UUID del dragón; rastro del dragón escrito por fotograma y leído en partial=1.

## 1.20.0

- Emotes `shield`, `meme`, `spin`.

## 1.19.0

- `client/Emotes`: Player Animator opcional sobre los actores; emotes convertidos a JSON (fuera del repo).

## 1.18.0

- `DragonCinema.introduce/second/burst`; probado con Oculus + Complementary.

## 1.17.0

- `DragonActors.act`: comportamiento aleatorio por actor, anclado a la plataforma (100,48,0). Títulos en `textures/gui/names/`.

## 1.16.0

- `client/DragonActors`: jugadores y dragón dibujados sin entrar al mundo; `CinemaHideMixin` oculta los reales.

## 1.15.0

- `client/Heap` reescrito: ragdolls Verlet de 7 puntos, ratón por GLFW; espera a que nadie juegue (máx. 40 s).

## 1.14.0

- `client/DragonCinema` + `CinemaCameraMixin`: solo cliente, sin paquetes nuevos. `Home.Door.arrived` para la llegada del evento.

## 1.13.22

- `Heap.pending()` ya no depende de `Schedule.live()`.

## 1.13.21

- `HeapMixin` retiene `LoadingOverlay` (renueva `fadeOutStart`) hasta que `Heap.full()`; el derrumbe dibuja solo la pantalla de detrás. Solo en la primera carga.

## 1.13.20

- `client/Heap` + `HeapMixin` sobre la carga de Mojang; `client/Skins` vuelve. Nombres en la línea `cabezas:` de la pizarra.

## 1.13.19

- Fuera `Curtain`, `CurtainMixin`, `Cast` y `Skins`. `Front.waiting` vuelve a depender de `Home.dressed()`.

## 1.13.18

- `Curtain.frame` y `Curtain.line` compartidos con `Front.waiting`.

## 1.13.17

- `client/Dancers` pasa a `client/Cast` (`loading`, `roster`, `walker`). `Status.online()` usa la muestra de jugadores del ping. `Front.waiting` cubre `ConnectScreen` y `ReceivingLevelScreen` con evento activo.

## 1.13.16

- `Curtain` reescrita: marca de Mojang y barra como vanilla sobre fondo oscuro, `Dancers` encima y fundido simple. Fuera logo, chispas y bloques.

## 1.13.15

- `Dancers` usa los ángulos de `HumanoidModel` y la caída del salto vanilla, a escala pequeña y de perfil.

## 1.13.14

- `client/Heads` pasa a `client/Skins` (solo skins y cajas 3D); se quitaron las físicas.

## 1.13.13

- `client/Dancers`: modelos 3D desde las skins (normal/delgado/antiguo) bailando sobre la barra. `Heads.box` dibuja cualquier caja de una skin. Cada capa del logo entra con su propia animación.

## 1.13.12

- `Curtain` toma el fundido final (cabezas caen, logo se desvanece, fondo en bloques). `Heads.jolt()` a mitad de carga. Se quitó la bestia de fondo.

## 1.13.8

- `client/Heads`: cabezas 3D con físicas en la pantalla de carga. Nombres en la línea `cabezas:` de la pizarra; skins de Mojang guardadas en `config/witherfall-skins/`.
- Logo animado en `Curtain` (cae, rebota, respira, tiembla).

## 1.13.7

- `CurtainMixin` + `client/Curtain`: pantalla de carga propia sobre `LoadingOverlay`, solo con evento activo.
- En cliente se pone `earlyWindowControl = false` en `config/fml.toml` (vale desde el siguiente arranque).

## 1.13.6

- La voz quemada del narrador suena siempre al salir de la pregunta del narrador, ya sin el límite de 6 s.

## 1.13.5

- Fuera `PurpleLoadingMixin`: la pantalla de carga de Forge se queda como la original.

## 1.13.4

- `client/Locked.refuse` (desde `LockMixin`): deja la pantalla de conexión 4 s y muestra el error de vainilla.

## 1.13.2

- `client/Locked` y `LockMixin` (`ConnectScreen.connect`): bloquean y borran el servidor del grupo mientras hay un evento pendiente.
- `client/HiddenClock`; MOTD neutral `Witherfall|D<día>|<vivos>/<total>`; textos en `lang/`.
- `client/Front.waiting/stage`: pinta `ConnectScreen` y `ReceivingLevelScreen`; `Home.logo` con filtrado lineal.

## 1.13.1

- `client/Home` reemplaza `TitleScreen` (y la lista de servidores si hay uno guardado) en `ScreenEvent.Opening`.
- `Home.corruption()` va de 0 a 1, una vez por sesión: empieza a los 6 s (caída de 3 s) o 0,3 s después de un clic (caída de 1,8 s). Antes de llegar a 1, los botones llaman a `poke` en vez de a su acción.
- La cuenta se reinicia en `Home.tick()` si la ventana pierde el foco antes de empezar la corrupción. `menu_calm` suena por el volumen general, no el de música.
- Música: `menu_calm` (`sounds/menu_calm.ogg`: Sweden desde el segundo 40, con volumen subido; en `.gitignore`) hasta que `corruption() > 0`; `music.menu` se cancela en `PlaySoundEvent`.
- `org.gradle.caching=false`: una compilación sacada de la caché llega sin refmap y el juego real crashea.
- Transición: caída de 2 s, 1,4 s en negro y 0,4 s de fundido. `menu_storm` (`sounds/storm_menu.ogg`) en bucle; `storm_beat.bin` guarda 30 golpes por segundo y escala el logo. Los dos archivos están en `.gitignore`.
- La caída dura 4,5 s. `Door` abre `AccessibilityOnboardingScreen` antes del primer menú; `narrator_dead` suena si se pulsa Continuar en los primeros 6 s de esa pantalla.
- Tiempos desde el final de la caída: negro 1,4 s, fundido 1,6 s, nombre a 1,9 s (dura 2,2 s), HARDCORE a 4,4 s. `narrator_dead.ogg` se generó con `say` y se deformó; está en `.gitignore`.
- `client/Glitch` copia el framebuffer y redibuja filas desplazadas y separadas por color; `Home.bleed` recorta ventanas del menú nuevo sobre el viejo.
- `Home` tiene dos grupos de botones: `fake` (copia del menú de vanilla, inertes) y `real` (Play, Options, Quit), que se intercambian en el negro. `title_java.png` es la cuarta capa.
- `NarratorMixin` calla al narrador real mientras suena `narrator_dead`; los botones usan `Home.dressed()`, no `corruption()`.
- `server/RunStatus`: MOTD con día y vivos cada 5 s en servidor dedicado; `client/Status` lo lee con un ping.
- `client/Schedule`: lee la pizarra (URL en `evento.url`, fuera del repo) cada 60 s, copia en `config/witherfall-evento.txt`; `live()` queda activo hasta cerrar el juego.
- `client/Front`: GLFW flotante y aviso hasta `showOver()`, icono y título (`TitleMixin`), pantalla de conexión y `client/Asleep`.
- Logo: tres capas de 1024×295 sobre el mismo lienzo (`title_minecraft`, `title_name`, `title_hardcore`).
- `client/ButtonStyle` sustituye el `blitNineSliced` de `AbstractButton` cuando `corruption() >= 0.6`; los deslizadores solo se tintan (`PurpleButtonMixin`).
- `client/Backdrop` reemplaza la tierra de `Screen.renderDirtBackground` (`BackdropMixin`); `ClearListMixin` quita los tres blits de tierra de `AbstractSelectionList.render`. Fuera de un evento ambos dejan la tierra original.
- Fuera del repositorio, pero dentro del jar: `textures/gui/storm/` (imágenes de terceros, todos los derechos reservados; el jar no se publica) y `server.txt` (dirección del servidor; sin él se usa la primera de `servers.dat`).

## 1.13.0

- `client/Home` reemplaza `TitleScreen` (y la lista de servidores si hay uno guardado) en `ScreenEvent.Opening`.
- `Home.corruption()` va de 0 a 1, una vez por sesión: empieza a los 6 s (caída de 3 s) o 0,3 s después de un clic (caída de 1,8 s). Antes de llegar a 1, los botones llaman a `poke` en vez de a su acción.
- Logo: tres capas de 1024×295 sobre el mismo lienzo (`title_minecraft`, `title_name`, `title_hardcore`).
- `client/ButtonStyle` sustituye el `blitNineSliced` de `AbstractButton` cuando `corruption() >= 0.6`; los deslizadores solo se tintan (`PurpleButtonMixin`).
- `client/Backdrop` reemplaza la tierra de `Screen.renderDirtBackground` (`BackdropMixin`); `ClearListMixin` quita los tres blits de tierra de `AbstractSelectionList.render`. `options_background.png` y `light_dirt_background.png` van en negro para lo demás.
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
