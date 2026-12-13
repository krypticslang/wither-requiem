# Wither Requiem 1.29.0 — documentación completa

Forge 1.20.1 (47.x), Java 17. La **misma versión** va en el servidor y en todos los jugadores.
Historial: [CHANGELOG.md](CHANGELOG.md) · Habilidades por mob: [HABILIDADES.md](HABILIDADES.md) · Parte técnica: [CHANGELOG_TECNICO.md](CHANGELOG_TECNICO.md)

## 1. Instalación
| Pieza | ¿Obligatoria? | Sin ella |
| --- | --- | --- |
| `witherrequiem-1.29.0.jar` (lleva dentro Woodwalkers y Crafted Core) | Sí | — |
| El mod de la Tormenta | Para la partida | No hay fases ni final de victoria automático |
| Simple Voice Chat | Para la voz y la radio | La radio no transmite |
| Player Animator | No | En los finales y cinemáticas los personajes no hacen emotes |

El jar lleva la dirección del servidor y arte y música de terceros: **compartirlo solo en privado**.

## 2. El evento
El mod mira una "pizarra" en internet. Se editan solo los valores:

| Clave | Ejemplo | Qué hace |
| --- | --- | --- |
| `evento` | `2026-12-13 16:00`, `ahora`, `ninguno` | Cuándo se abre (hora -05:00) |
| `duracion` | `4` | Horas que dura |
| `intento` | `1` | Número que sale en el menú |
| `cabezas` | nombres separados por comas | Cabezas de la pantalla de carga |

- **Fuera del horario no se puede entrar al servidor del grupo**: la conexión falla como si estuviera apagado. Para probar antes, pon `evento: ahora`.
- El bloqueo vuelve al acabar la duración: quien cierre el juego después no podrá volver a entrar. Si van a jugar más, sube `duracion` antes.
- El juego lee la pizarra cada medio minuto como mucho; sin internet usa la última que vio (`config/witherfall-evento.txt`), pero `ahora` solo vale recién leído.

## 3. Cómo es una partida
- **Muerte:** pantalla propia con la causa; los demás ven un aviso. En hardcore se pasa a espectador.
- **Último en pie:** cuando queda uno vivo (con al menos dos conectados) sale su cinemática.
- **Fantasmas:** cuatro habilidades (teclas 1–4): escudo (5 min), posesión de un animal (10 min), clon (10 min) y toxina (3 min). Ver [HABILIDADES.md](HABILIDADES.md). Un fantasma dentro de un animal sigue contando como muerto.
- **Voz:** vivos y muertos no se oyen, salvo que el vivo tenga una radio encendida. Receta: amatista o cuarzo arriba al centro; abajo hierro, redstone, hierro.
- **Dragón:** entrada con los jugadores conectados, contador de cristales y muerte del dragón. Saltar (espacio) omite la entrada. Sus créditos no se pueden saltar y acaban en un corte.
- **Mango:** la cacatúa (`/mango <jugador>`).

## 4. Finales
### Victoria (muere la Tormenta)
15 segundos después, a todos: logos, créditos con notas, despedida de los personajes y tabla de estadísticas. Nadie recibe daño durante 2 minutos y nadie es expulsado. Botón **VOLVER**.

### Derrota (mueren todos)
- El botón de la pantalla de muerte pasa a ser **VER CRÉDITOS**.
- El servidor se cierra en ese instante, sea hardcore o no.
- A quien no pulse, los créditos le salen solos a los 3 minutos.
- Acaban como un disco quemado, sale la tabla y unos 3 minutos después de empezar los créditos se expulsa al jugador (o antes con **SALIR**).
- Se reabre con `requiem reabrir`.

### Estadísticas
Bloques minados, colocados y recorridos, saltos, mobs eliminados, muertes, daño hecho y recibido, objetos fabricados y minutos. Salen de las estadísticas del mundo (no se ponen en cero con `reiniciar`); la nota y el daño a la Tormenta sí son solo de la partida y se pierden si el servidor se reinicia.

## 5. Comandos
En la consola se escriben sin `/`.

### Administración
| Comando | Nivel op | Qué hace |
| --- | --- | --- |
| `/requiem estado` | 2 | Abierto o cerrado, Tormenta, jugadores (vivo/muerto, modo, posición), rendimiento |
| `/requiem revivir <jugadores>` | 2 | Supervivencia, vida y comida llenas, y reabre |
| `/requiem reabrir` (o `/reabrir`) | 3 | Deja entrar tras una derrota |
| `/requiem reiniciar` | 3 | Reabre y pone en cero las cuentas de la partida |
| `/requiem limpiar` | 2 | Borra **todos** los objetos y orbes del suelo cargado. No se puede deshacer |
| `/mango <jugador>` · `/mango quitar` | 2 | Pone o quita a Mango |

### Pruebas (nivel 2)
| Comando | Qué hace |
| --- | --- |
| `/cdtest final bueno` · `malo` | Ver un final sin cerrar ni expulsar |
| `/cdtest victory` | Solo el cartel de victoria, para todos |
| `/cdtest gameover` | Pantalla de estadísticas de muerte, con datos de ejemplo |
| `/cdtest phase [1-12]` | Cartel de fase |
| `/cdtest chat` | Prueba de mensajes |
| `/lastman` · `/bannertest` | Cinemática de último en pie · aviso de muerte |
| `/cdtest cooldown reset\|set <habilidad> [segundos] [jugadores]` · `status` | Recargas (`all`, `dead_hard`, `possession`, `decoy`, `neuralized`) |
| `/cdtest fx decoy\|shield\|toxin` | Ver efectos |
| `/cdtest voice ghost\|radio\|off\|status\|plugin\|debug` | Probar la voz |

## 6. Encadenar comandos
Minecraft no une varios comandos en una línea. Se pegan uno por línea en la consola, o se guardan como función.

**Antes de empezar (tras ensayar)**
```
requiem reiniciar
requiem limpiar
requiem estado
```
**Rescatar a todos tras una derrota por error**
```
requiem reabrir
requiem revivir @a
requiem estado
```
(los jugadores tienen que entrar de nuevo y pulsar "Espectar" antes de `revivir`)

**La Tormenta cayó y no salió el final**
```
execute as @a run cdtest final bueno
```
**Se fue el último vivo y la partida quedó colgada**
```
execute as @a run cdtest final malo
```
Estos dos solo muestran el final: no cierran el servidor ni protegen del daño.

**Como función:** en `world/datapacks/admin/pack.mcmeta` pon `{"pack":{"pack_format":15,"description":"admin"}}` y crea `data/admin/functions/preparar.mcfunction` (dentro de esa carpeta `admin`) con un comando por línea, sin `/`:
```
requiem limpiar
requiem estado
```
Luego `reload` y `function admin:preparar`. Las funciones tienen nivel 2: `reabrir` y `reiniciar` van a mano.

## 7. Escenarios previstos
| Pasa esto | El mod hace |
| --- | --- |
| Alguien muerto sale y vuelve | Sigue muerto (espectador) |
| Mueren todos y se salen para saltarse los créditos | El servidor ya está cerrado |
| Nadie pulsa "Ver créditos" | Salen solos a los 3 minutos |
| Reinicio del servidor tras la derrota | Sigue cerrado |
| Caen dos cabezas o "Tormentas" seguidas | El final de victoria no se repite |
| Alguien revivido vuelve a morir | Se le ofrece espectar otra vez |
| Un cuerpo poseído muere o el fantasma se desconecta | Vuelve a ser fantasma; el animal no se pierde |

## 8. Escenarios no previstos o sin probar
| Pasa esto | Qué ocurre | Qué hacer |
| --- | --- | --- |
| El último vivo se desconecta (no muere) | No hay derrota: la partida queda abierta | Esperarlo o usar el comando de la sección 6 |
| El servidor se reinicia a mitad de partida | La tabla solo trae a quienes entren después; se pierden tiempos y daño | Evitar reinicios |
| La Tormenta desaparece sin morir (borrada o por un fallo) | No hay final de victoria | `execute as @a run cdtest final bueno` |
| Mueren todos en una prueba | El servidor se cierra de verdad | `requiem reabrir` |
| Se cae el servidor durante el final de victoria | Alguien podría quedar invulnerable | `requiem revivir <jugador>` lo quita |
| Sin GitHub | Vale la última pizarra guardada | Entrar al juego una vez con internet antes |
| Más de 8 jugadores | La tabla se ve apretada y en la despedida salen 8 | — |

**Sin probar:** servidor real con varios jugadores (expulsión, cierre, voz entre varios) y el sonido de los finales. Las pruebas automáticas cubren la posesión y las habilidades.

## 9. Problemas comunes
| Síntoma | Causa probable |
| --- | --- |
| "Connection timed out" | Aún no es la hora, o ya pasó la duración |
| Expulsado al entrar | El servidor quedó cerrado por una derrota: `requiem reabrir` |
| No deja unirse por versión | Jar distinto entre servidor y jugador |
| `revivir` dice que sigue en la pantalla de muerte | El jugador debe pulsar "Espectar" primero |
| Va lento | `requiem estado` muestra ms por tick (más de 50 es lag); `requiem limpiar` |

## 10. Créditos y licencia
Creado por **Just_Cryptic** y **Tiberius_Gh**. GPLv3 (ver [LICENSE](LICENSE) y [NOTICE.md](NOTICE.md)). Música de Kevin MacLeod (CC BY 4.0).
