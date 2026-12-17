# IoriCore · Funciones y cómo probarlas

**Estado**

- ✅ Comprobada en una network de pruebas (Velocity, dos servidores 1.8.8 y un Paper 1.21.5, con clientes de prueba 1.8, 1.12 y 1.21) o con pruebas automáticas
- 🟡 Hecha y compilada, falta probarla
- ❌ No está hecha

**Necesita:** `M` = MySQL · `R` = Redis (solo con varios proxys o para avisos al instante entre servidores)

---

## 0. Preparar las pruebas

1. Proxy: `IoriVelo-1.1.6.jar` (o `IoriBungee-1.1.6.jar`) en `plugins/`. Servidores: `IoriCore-Bukkit-1.1.6.jar`.
2. Borra las carpetas de configuración antiguas de los dos plugins y arranca para que se creen las nuevas.
3. Pon `TYPE: MYSQL` y los mismos datos de conexión en los dos `database.yml`. Reinicia.
4. Ten 2 servidores detrás del proxy (por ejemplo `lobby-1` y `ctw-1`) y 2 cuentas: **A** (admin) y **B** (jugador sin permisos).
5. Da permisos a A con LuckPerms, en el proxy y en los servidores: `ioriproxy.*` e `ioricore.*`.
6. En los servidores activa en `settings.yml` lo que quieras probar. Vienen apagados: `ECONOMY`, `COINSHOP`, `TAGS`, `CHAT-GAMES`, `DISCORD`.

Orden recomendado: 1 → 2 → 3 → 4. Si falla la base (1), lo demás también fallará.

---

## 1. Proxy (Velocity / Bungee)

| Función | Qué hace | Necesita | Estado | Cómo probarla |
|---|---|---|---|---|
| Arranque y recarga | Carga configs e idioma ES/EN | – | ✅ Velocity · 🟡 Bungee | `ioriproxy reload` en consola: sin errores |
| Servidores | `/send` `/goto` `/find` `/servers` `/glist` | – | ✅ Velocity · 🟡 Bungee | A: `/send B ctw-1`, `/find B`, `/goto B` |
| Lobby y respaldo | `/hub`; si un servidor cae o te expulsa, vas al lobby | – | ✅ Velocity · 🟡 Bungee | B en `ctw-1`: apaga ese servidor. Debe acabar en el lobby |
| Aviso de servidor caído | Avisa al staff cuando un servidor cae o vuelve | – | ✅ vuelve · 🟡 caída (mirar el chat) | Igual que la anterior, mirando el chat de A |
| Mantenimiento | Global o por servidor, con cuenta atrás y whitelist | – | ✅ Velocity · 🟡 Bungee | `/maintenance on`, `/maintenance ctw-1 5m`, `/maintenance ctw-1 off`, `/maintenance countdown 30s` |
| MOTD | Texto de la lista de servidores | – | 🟡 | Refresca la lista normal y con mantenimiento |
| Anuncios por modalidad | Mensajes automáticos según el servidor, distintos para 1.8–1.12 y 1.13+ | – | 🟡 | Baja `ANNOUNCEMENTS.INTERVAL-SECONDS` a 10 y compara lobby y ctw |
| `/announce` `/alert` | Título en pantalla y alerta a toda la network | – | ✅ Velocity · 🟡 Bungee | `/alert hola`, `/announce all Hola \| Subtítulo` |
| Amigos | Solicitudes, lista, mensajes y avisos de entrada | M | ✅ Velocity · 🟡 Bungee | A: `/friend add B` · B: `/friend accept A` · B sale y entra |
| Tiempo jugado | `/playtime` por network | M | ✅ Velocity · 🟡 Bungee | Juega 2 minutos, `/playtime`, reinicia y repite |
| Perfil | `/profile` con tiempo, amigos y Discord | M | ✅ Velocity · 🟡 Bungee | `/profile` y `/profile B` |
| `/seen` | Estado, servidor, IP y primera/última conexión | M | ✅ Velocity · 🟡 Bungee | `/seen B`. La IP solo sale con `ioriproxy.seen.ipaddress` |
| Multicuentas | `/alts` por IP | M | 🟡 | Entra con las dos cuentas desde tu casa y usa `/alts B` |
| Pasar datos de cuenta | `/transfer` mueve amigos, tiempo, whitelist e IPs | M | 🟡 | `/transfer B OtraCuenta` y mira `/playtime OtraCuenta` |
| Staff chat | `/sc`, entre servidores | R con varios proxys | ✅ Velocity · 🟡 Bungee | A en lobby y otro staff en ctw: `/sc hola` |
| Admin chat | `/ac`; si un jugador lo usa, llega como petición | R con varios proxys | ✅ staff · 🟡 petición de jugador | `/ac hola` con A y con B |
| Lista de staff | `/stafflist`, staff de este proxy | – | ✅ Velocity · 🟡 Bungee | `/stafflist` con A dentro |
| Reportes | `/report`, `/reports list`, `/reports resolve` | M | ✅ crear y listar · 🟡 resolver | B: `/report A hacks` · A: `/reports list` |
| Ayuda | `/request` y `/request reply` | – | ✅ pedir · 🟡 responder | B: `/request ayuda` · A: `/request reply <id> voy` |
| Directos y vídeos | `/stream`, `/youtube` | – | ✅ directo · 🟡 vídeo | `/stream https://twitch.tv/algo` |
| Blacklist | Fuera de la network para siempre | M | ✅ Velocity · 🟡 Bungee | `/blacklist B prueba`: sale y no vuelve. `/unblacklist B` |
| Baneos en el proxy | El baneado no entra a ningún servidor | M | ✅ | `/ban B 5m prueba` en un servidor y entra con B |
| Filtro de comandos | Oculta y bloquea comandos a quien no toca | – | ✅ | B: `/plugins` bloqueado, `/link` y `/ping` permitidos |
| Estadísticas | `/analytics` diario | M | ✅ Velocity · 🟡 Bungee | `/analytics` |
| Donaciones | Anuncio, meta mensual y oleada de GG | M para la meta | ✅ | `/donation announce B SkyBlock 9.99 VIP`, luego `/donation goal` |
| Tebex | Anuncia solo las compras | M | ✅ lectura · 🟡 tienda real | Pon `SECRET`, activa `TEBEX` y haz una compra de prueba |
| Webhooks | Copia avisos a Discord sin bot | – | 🟡 | Pon la URL en `webhooks/reports.yml` y usa `/report` |

## 2. Login de staff (2FA)

| Función | Qué hace | Necesita | Estado | Cómo probarla |
|---|---|---|---|---|
| Registrar staff | Crea la cuenta y **expulsa al jugador** para que entre y se identifique | M para guardarla | ✅ | Con B dentro, en la consola del proxy: `staffreg create B ClaveTemporal1`. Debe salir con un aviso |
| Primer login | Pide la temporal y obliga a cambiarla | M | ✅ | B entra: `/staffauth password ClaveTemporal1 MiClaveNueva99` |
| Bloqueo | Sin identificarse no puede usar comandos, permisos ni cambiar de servidor | – | ✅ | Antes de identificarte prueba `/send`, moverte y hablar. `MODULES.STAFF-AUTH` ya viene activado |
| IP recordada | Desde la misma IP no vuelve a pedirla en 14 días | M | ✅ | Sal y entra. `/staffauth logout` para olvidarla |
| Botón de Discord | Aprobar con "Sí, soy yo" o bloquear con "No fui yo" | M + bot | ✅ lógica · 🟡 Discord | Vincula la cuenta, `/staffauth logout`, vuelve a entrar y pulsa el botón |
| Comandos peligrosos | Pide confirmar antes de `/lp`, `/op`, `/stop`… | – | ✅ | Entra con IP recordada y usa `/lp info` |
| Fallos | 5 contraseñas malas = cuenta bloqueada 60 min | – | ✅ | Falla 5 veces. Se quita con `staffreg unlock B` |
| Administrar | `/staffreg reset`, `lock`, `unlock`, `info` | – | ✅ | `staffreg info B` |

## 3. Servidores (Spigot, 1.8 – 26.x)

| Función | Qué hace | Necesita | Estado | Cómo probarla |
|---|---|---|---|---|
| Sanciones | `/ban` `/tempban` `/mute` `/tempmute` `/warn` `/kick` y retirarlas | M para compartirlas | ✅ | `/mute B 1m prueba` y que B hable; `/unmute B`. Funciona aunque B esté en otro servidor |
| Menú e historial | `/punish B` y `/history B` | – | ✅ | Sanciona, retira y mira `/history B`: sale quién la quitó |
| Rangos | `/ranks`, `/rank create`, `/grant B vip 1d` | – | ✅ dar, quitar y chat · 🟡 editar por menú | Da un rango y mira chat, tab y nametag |
| Formato de chat | Rango, tag, género, hover y MiniMessage | – | ✅ 1.8, 1.12 y 1.21 · 🟡 hover | Habla con un cliente 1.8 y otro 1.21 |
| Scoreboard, tab y nametag | Diseño para 1.8–1.12 y otro para 1.13+ | – | ✅ 1.8 · 🟡 verlo en pantalla en 1.21 | Entra con las dos versiones. `/sb` lo quita y lo pone |
| Barra de acción | Mensajes que rotan | – | ✅ | Espera 8 segundos |
| Entradas y MOTD | Bienvenida con tu cara y mensaje VIP | – | ✅ bienvenida · 🟡 mensaje VIP | Entra con y sin `ioricore.rank.donor` |
| Modo staff | `/staffmode`, vanish, congelar, `/invsee` | – | ✅ entrar, vanish e invsee · 🟡 cada ítem | `/sm`, usa cada ítem y sal: debes recuperar tu inventario |
| Chat logs | Guarda chat y comandos, ocultando contraseñas | – | 🟡 | Haz `/login 1234` y busca el archivo: no debe salir "1234" |
| Básicos | spawn, homes, warps, kits, tpa, back, msg, ignore, nick, fly… | – | ✅ los más usados · 🟡 el resto | `/sethome casa`, `/home casa`, `/tpa B`, `/msg B hola`, `/r` |
| Ayuda para jugadores | `/help` propio, sin lista de plugins. Se edita en `messages/` (`ESSENTIALS.HELP`) | – | ✅ | `/help` con B |
| Protecciones de mundo | Sin lluvia, mobs, explosiones, hambre… | – | 🟡 | Activa una en `WORLD` y `/ioricore reload` |
| Ajustes del jugador | `/settings`: idioma, sonidos, mensajes, scoreboard | – | ✅ menú · 🟡 cada opción | Apaga los sonidos y abre menús |
| Género | `/gender`, símbolo en el chat | – | ✅ | Elige uno y habla |
| Economía | `/balance` `/pay` `/eco`, con Vault o propia | – | ✅ propia, compartida entre servidores · 🟡 Vault | `ECONOMY: true`, `/eco give B 100`, `/pay` |
| Tags y tienda | `/tag` y `/coinshop` | Economía | ✅ | Actívalos, compra un tag y mira el chat |
| Juegos de chat | Cálculo, palabras… con premio | Economía para dar dinero | ✅ lanzar · 🟡 acertar y premio | `CHAT-GAMES: true`, `/chatgames start` |
| PlaceholderAPI | `%ioricore_balance%`, `%ioricore_rank%`, `%ioricore_playtime%`… | PlaceholderAPI | 🟡 | `/papi parse me %ioricore_rank%` |
| API para plugins | `IoriCoreProvider.get()` | – | 🟡 | Desde otro plugin tuyo |

## 4. Bot de Discord

Antes: crea el bot, activa los intents "Server Members" y "Message Content", dale "Gestionar roles" y "Gestionar canales", y
rellena `TOKEN` y `GUILD-ID` en el `discord.yml` **del proxy**. Necesita MySQL. Actívalo en un solo proxy.

| Función | Qué hace | Estado | Cómo probarla |
|---|---|---|---|
| Vincular cuentas | `/link` en el juego da un código para `/link` en Discord | 🟡 | Vincúlate y mira `/profile` en los dos sitios |
| Roles y apodo | Rol al vincularse y según tu rango | 🟡 | Rellena `LINKED-ROLE-ID` y `RANK-ROLES` |
| Staff chat unido | Lo del canal sale en el juego y al revés | 🟡 | Pon `CHANNELS.STAFF-CHAT` y escribe en ambos lados |
| Consultas | `/profile` `/online` `/status` `/find` `/history` | ✅ historial · 🟡 resto | Úsalos en Discord |
| Sancionar desde Discord | `/ban` `/tempban` `/mute` `/tempmute` `/warn` `/kick` y retirarlas | ✅ retirar · 🟡 resto | `/tempmute B 1m prueba` con B dentro |
| Anuncios y consola | `/announce` y `/execute` (este viene apagado) | 🟡 | `/announce`. Deja `/execute` apagado salvo que lo necesites |
| Tickets | Menú, canal privado, atender, cerrar y copia de la charla | ✅ datos · 🟡 Discord | `TICKETS.ENABLED: true` en `discord-community.yml`, reinicia y usa `/ticket-panel` |
| Sorteos | `/giveaway start`, `end`, `reroll` | ✅ datos · 🟡 Discord | `GIVEAWAYS.ENABLED: true`, reinicia y usa `/giveaway start 1m 1 VIP` |
| Avisos | Bienvenida, boosts, donaciones, reportes y sanciones | 🟡 | Rellena los canales en `CHANNELS` |

---

## No está hecho

| Función | Detalle |
|---|---|
| ❌ Efectos de entrada (rayo, fuegos…) | Solo existían los textos; los he quitado |
| ❌ País en `/seen` | Siempre salía "—"; lo he quitado. Haría falta una base de datos de IPs |
| ❌ MongoDB | Conecta, pero no guarda sanciones ni el resto de datos. Usa MySQL |
| ❌ Plugin propio para Paper/Folia | El jar de Spigot sirve para Paper. Folia no está soportado |
| ❌ `/stafflist` entre varios proxys | Solo muestra el staff del proxy donde lo usas |

## Si algo falla

Apunta **qué comando usaste, con qué cuenta y versión**, y copia el error de la consola del proxy y del servidor.
