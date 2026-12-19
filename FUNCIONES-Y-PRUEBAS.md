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
5. Da el rango a A desde la consola de un servidor: `grant A owner`. Con MySQL el rango vale también en el proxy
   (`/sc`, `/seen`, `/alts`...). Si usas LuckPerms en el proxy, lo que diga LuckPerms manda.
6. Todos los módulos vienen activados. Apaga en `settings.yml` (`MODULES`) el que no quieras.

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
| Anuncios por modalidad | Mensajes automáticos según el servidor, centrados, con degradado y enlaces clicables | – | ✅ Velocity · 🟡 Bungee | Baja `ANNOUNCEMENTS.INTERVAL-SECONDS` a 10 y compara lobby y ctw. Los textos están en `messages/` (`ANNOUNCEMENTS`) |
| `/announce` `/alert` | Título en pantalla y alerta a toda la network | – | ✅ Velocity · 🟡 Bungee | `/alert hola`, `/announce all Hola \| Subtítulo` |
| Amigos | Solicitudes, lista, mensajes y avisos de entrada | M | ✅ Velocity · 🟡 Bungee | A: `/friend add B` · B: `/friend accept A` · B sale y entra |
| Tiempo jugado | `/playtime` por network | M | ✅ Velocity · 🟡 Bungee | Juega 2 minutos, `/playtime`, reinicia y repite |
| Perfil | `/profile` con tiempo, amigos y Discord | M | ✅ Velocity · 🟡 Bungee | `/profile` y `/profile B` |
| `/seen` | Estado, servidor, IP, **país**, tipo de cuenta, número de entradas y primera/última conexión. Sirve con el jugador desconectado | M | ✅ Velocity · 🟡 Bungee | `/seen B`. La IP solo sale con `ioriproxy.seen.ipaddress` |
| País y contador | Al entrar se guarda el país, si es la primera vez y qué número de jugador es. El proxy descarga una lista de países (sección `GEO`); las IP no salen de tu máquina | M | ✅ | Entra con una cuenta nueva: sale "se une por primera vez · jugador nº X" |
| Multicuentas | `/alts` (alias `/dupeip`) por IP | M | ✅ Velocity · 🟡 Bungee | Entra con las dos cuentas desde tu casa y usa `/alts B` |
| Pasar datos de cuenta | `/transfer` mueve amigos, tiempo, whitelist e IPs | M | 🟡 | `/transfer B OtraCuenta` y mira `/playtime OtraCuenta` |
| Staff chat | `/sc hola` envía; `/sc` o `/staffchat` sin texto lo deja activado | R con varios proxys | ✅ Velocity · 🟡 Bungee | A: `/sc`, escribe normal, `/sc` otra vez |
| Admin chat | `/ac`; si un jugador lo usa, llega como petición | R con varios proxys | ✅ staff · 🟡 petición de jugador | `/ac hola` con A y con B |
| Lista de staff | `/stafflist`, staff de este proxy | – | ✅ Velocity · 🟡 Bungee | `/stafflist` con A dentro |
| Reportes | `/report`, `/reports list`, `/reports resolve` | M | ✅ crear y listar · 🟡 resolver | B: `/report A hacks` · A: `/reports list` |
| Ayuda | `/request` y `/request reply` | – | ✅ pedir · 🟡 responder | B: `/request ayuda` · A: `/request reply <id> voy` |
| Directos y vídeos | `/stream`, `/youtube` | – | ✅ directo · 🟡 vídeo | `/stream https://twitch.tv/algo` |
| Blacklist | Fuera de la network para siempre | M | ✅ Velocity · 🟡 Bungee | `/blacklist B prueba`: sale y no vuelve. `/unblacklist B` |
| Baneos en el proxy | El baneado, o su IP, no entra a ningún servidor | M | ✅ | `/ban B 5m prueba` en un servidor y entra con B |
| Rangos en el proxy | Los rangos de `/grant` dan sus permisos `ioriproxy.*` también aquí. `MODULES.RANKS` | M | ✅ Velocity · 🟡 Bungee | `grant A mod`: A ya puede usar `/sc`. `demote A` dos veces: deja de poder |
| Filtro de comandos | Bloquea comandos y los esconde del Tab: `/` + Tab, `/algo` + Tab y `/plugin:comando` | – | ✅ | B: `/` + Tab solo enseña lo suyo; `/plugins` y `/bukkit:plugins` bloqueados. Quien tenga el permiso de saltárselo lo ve todo |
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
| Sanciones | `/ban` `/tempban` `/banip` `/tempbanip` `/mute` `/tempmute` `/warn` `/kick` y `/unban` `/unmute` `/unwarn` | M para compartirlas | ✅ | `/mute B 1m prueba` y que B hable; `/unmute B`. `/tempbanip B 5m prueba` y entra con otra cuenta desde la misma IP |
| Menú e historial | `/punish B` y `/history B` | – | ✅ | Sanciona, retira y mira `/history B`: sale quién la quitó |
| Rangos | `/ranks`, `/rank create`, `/grant B vip 1d` (subir), `/demote B` (bajar un escalón), `/ungrant` | M para `/grant` | ✅ dar, bajar y chat · 🟡 editar por menú | Da un rango y mira chat, tab y nametag |
| Mensajes en dos estilos | `messages/<idioma>.yml` (1.13+, degradados) y `messages/legacy/<idioma>.yml` (1.8–1.12.2, estilo clásico: errores en rojo, avisos en blanco con el dato en rojo, líneas `-----`). Cada uno se edita por separado | – | ✅ 1.8 y 1.21 | Usa `/list` o `/pay` con un cliente 1.8 y otro 1.21 |
| Formato de chat | Rango, tag, género, hover y MiniMessage | – | ✅ 1.8, 1.12 y 1.21 · 🟡 hover | Habla con un cliente 1.8 y otro 1.21 |
| Scoreboard, tab y nametag | Diseño para 1.8–1.12 y otro para 1.13+. Cada uno puede tener su versión por idioma: bloques `LEGACY-EN` / `MODERN-EN` en `scoreboard.yml` y `tab.yml` | – | ✅ 1.8 (español e inglés) · 🟡 verlo en pantalla en 1.21 | Entra con las dos versiones. `/sb` lo quita y lo pone. Cambia el idioma en `/settings`: el scoreboard cambia solo |
| Barra de acción | Mensajes que rotan | – | ✅ | Espera 8 segundos |
| Entradas y MOTD | Bienvenida centrada con tu cara y mensaje VIP. En la primera entrada sale un botón para darle la bienvenida (`/welcome`) | – | ✅ bienvenida · 🟡 mensaje VIP | Entra con y sin `ioricore.rank.donor` |
| Tipo de cuenta | Al entrar a la network: "X ha entrado » Premium / No premium / Bedrock" (Geyser y Floodgate). `ACCOUNT-BRAND` | Proxy | ✅ no premium · 🟡 premium y Bedrock | Entra con cada tipo de cuenta |
| Efectos de entrada | Cada jugador elige el suyo en `/joineffects` o en `/settings`: lanas, tesoro, fuegos, partículas... Cada efecto tiene su permiso (`ioricore.joineffect.<nombre>`). La bienvenida de la primera entrada sigue siendo automática. Catálogo en `join-effects.yml` | – | ✅ 1.8 · 🟡 1.21 | `/joineffects`, elige "Lluvia de lanas" y vuelve a entrar |
| Menús | Estilo IoriCTW: cristal negro, líneas, `Etiqueta: valor`, `( Clic para... )` y paginación en todas las listas. El color de un rango se elige en un menú de colores | – | ✅ 1.8 | `/ranks`, entra a un rango y pulsa Color |
| Filtro de chat | Insultos (aunque los disfracen), enlaces, mayúsculas, flood, repetición y velocidad. Cambia el mensaje por uno tuyo, avisa al jugador y sanciona a las 3, 5 y 8 faltas. `chat-filter.yml` | – | ✅ | B escribe un insulto: los demás ven una frase amable y B un aviso. También en `/msg` |
| Filtro de comandos | Archivo propio `command-filter.yml`, al estilo EasyCommandBlocker: lista negra o lista blanca, bloqueo de `/plugin:comando`, grupos de Tab por permiso (`ioricore.commandfilter.tab.<grupo>`) y acciones al bloquear (mensaje, sonido, título, comando de consola). En 1.8 también filtra el Tab. Los OP se lo saltan salvo que pongas `OPS-BYPASS: false`. Con proxy hay dos filtros: este y `COMMAND-WHITELIST` del proxy | – | ✅ 1.8 | Quítate el OP y el rango: `/ver` da aviso y título, `/ver ` + Tab no sugiere nada y `/` + Tab solo enseña tu grupo |
| Modo staff | `/staff` entra y sale; `/staff menu`, `freeze`, `help`. Vanish, congelar, `/invsee` | – | ✅ entrar, vanish e invsee · 🟡 cada ítem | `/staff`, usa cada ítem y `/staff` otra vez: debes recuperar tu inventario |
| Chat logs | Guarda chat y comandos por jugador (`logs/players/<nick>/`) y todos los comandos del servidor (`logs/server/`), con cabecera y contador. Oculta contraseñas | – | ✅ | Habla y usa comandos; abre los archivos. Haz `/login 1234`: no debe salir "1234" |
| Básicos | `/setspawn` `/spawn`, homes, warps, kits, tpa, back, msg, ignore, nick, fly… | – | ✅ los más usados · 🟡 el resto | `/setspawn`, `/spawn`, `/sethome casa`, `/home casa`, `/tpa B`, `/msg B hola`, `/r` |
| Ayuda para jugadores | `/help` propio, sin lista de plugins. Se edita en `messages/` (`ESSENTIALS.HELP`) | – | ✅ | `/help` con B |
| Protecciones de mundo | Sin lluvia, mobs, explosiones, hambre… | – | 🟡 | Activa una en `WORLD` y `/ioricore reload` |
| Ajustes del jugador | `/settings`: idioma, sonidos, mensajes, scoreboard | – | ✅ menú · 🟡 cada opción | Apaga los sonidos y abre menús |
| Género | `/gender`, símbolo en el chat | – | ✅ | Elige uno y habla |
| Economía | `/balance` `/pay` `/eco`, con Vault o propia | – | ✅ propia, compartida entre servidores · 🟡 Vault | `/eco give B 100`, `/pay` |
| Tags y tienda | `/tag` y `/coinshop` | Economía | ✅ | Compra un tag y mira el chat |
| Juegos de chat | Trivia, reacción, letras, cálculo y álgebra, centrados y con degradado. Premio y tiempo del ganador | Economía para dar dinero | ✅ | `/chatgames start math` y responde. Preguntas en `chat-games.yml`, textos en `messages/` |
| Control del chat | `/clearchat` limpia el chat, `/mutechat` lo cierra o lo abre y `/slowchat <segundos|off>` pone modo lento. El staff con `ioricore.chat.bypass` no se ve afectado | – | ✅ 1.8 | `/mutechat` y que B hable; `/slowchat 5` y que B escriba dos veces seguidas |
| Social spy | `/socialspy`: ver los `/msg` de los demás | – | ✅ | Actívalo y que B y C se escriban por `/msg` |
| Sudo y lista | `/sudo B <comando>` o `/sudo B c:<mensaje>`; `/list` muestra los conectados | – | ✅ | `/sudo B c:hola` y `/list` |
| Editar objetos | `/rename`, `/lore add|set|remove|clear`, `/enchant <encantamiento> <nivel>` y `/more` sobre el objeto de la mano | – | 🟡 probado solo el aviso de mano vacía | Coge una espada: `/rename &cEspada`, `/lore add &7Hola`, `/enchant DAMAGE_ALL 5` |
| Enlaces | Un comando por cada entrada de `LINKS` en `settings.yml` (`/discord`, `/store`, `/website`). Al pulsar el texto se abre el enlace | – | ✅ 1.8 | `/discord` y pulsa la línea |
| Disguise | `/disguise` abre el menú de disfraces de `disguise.yml` y después el de rangos: eliges con qué rango de los que existen te ven (nunca uno superior al tuyo; de staff solo si `RANKS.ALLOW-STAFF`). También `/disguise <nombre> [skin] [rango]`, `/undisguise` y `/checkdisguise`. En el chat sale con el nombre falso y el prefijo del rango elegido. Se pierde al salir | Internet para pedir la skin a Mojang | ✅ servidor 1.8: nombre, tab, chat, skin y rango en el chat · 🟡 prefijo sobre la cabeza · 🟡 servidor 1.21 · 🟡 verlo en un cliente real | `/disguise`, elige uno y un rango, habla y que B te mire. `/checkdisguise` desde la consola |
| Notas de staff | `/note <jugador> add <texto>`, `list` y `remove <número>`. Se guardan en este servidor (`data/server/notes.yml`) | – | ✅ añadir y listar | `/note B add sospechoso` y `/note B list` |
| Color de chat | `/chatcolor` lista los colores, `/chatcolor <color>` lo pone y `/chatcolor off` lo quita. Permiso por color: `ioricore.chatcolor.<color>` | – | ✅ | `/chatcolor aqua` y habla |
| Autofeed y masssay | `/autofeed`: no te baja el hambre. `/masssay <mensaje>`: todos lo dicen en el chat | – | ✅ autofeed · 🟡 masssay | `/autofeed` |
| PlaceholderAPI | `%ioricore_balance%`, `%ioricore_rank%`, `%ioricore_playtime%`… | PlaceholderAPI | 🟡 | `/papi parse me %ioricore_rank%` |
| API para plugins | `IoriCoreProvider.get()` | – | 🟡 | Desde otro plugin tuyo |

## 4. Bot de Discord

Antes: crea el bot, activa los intents "Server Members" y "Message Content", dale "Gestionar roles" y "Gestionar canales", y
rellena `TOKEN` y `GUILD-ID` en el `discord.yml` **del proxy** con `ENABLED: true`. Necesita MySQL. Actívalo en un solo proxy.

Nada de esta sección se ha probado contra Discord de verdad (no he usado tu bot). Lo marcado como "simulado" se ha
probado paso a paso con un Discord falso.

| Función | Qué hace | Estado | Cómo probarla |
|---|---|---|---|
| Vincular cuentas | `/link` en el juego da un código para `/link` en Discord | 🟡 | Vincúlate y mira `/profile` en los dos sitios |
| Roles y apodo | Rol al vincularse y según tu rango | 🟡 | Rellena `LINKED-ROLE-ID` y `RANK-ROLES` |
| Staff chat unido | Lo del canal sale en el juego y al revés | 🟡 | Pon `CHANNELS.STAFF-CHAT` y escribe en ambos lados |
| Consultas | `/profile` `/online` `/status` `/find` `/history` | ✅ historial · 🟡 resto | Úsalos en Discord |
| Sancionar desde Discord | `/ban` `/tempban` `/mute` `/tempmute` `/warn` `/kick` y `/unban` `/unmute` `/unwarn`. En `COMMANDS.CHANNELS.PUNISHMENTS` pones los canales o categorías donde se permite | ✅ retirar y canales (simulado) · 🟡 resto | `/tempmute B 1m prueba` con B dentro, dentro y fuera del canal permitido |
| Anuncios y consola | `/announce` y `/execute` (este viene apagado) | 🟡 | `/announce`. Deja `/execute` apagado salvo que lo necesites |
| Tickets | Menú y canal privado. `/ticket claim`, `unclaim`, `add`, `remove` y `close`. Mensaje que menciona al staff (`OPEN-MESSAGE`) y embed de entrada, generales o por categoría. Al cerrar pide de 1 a 5 ⭐ y un comentario. Se guarda la charla en un HTML con las fotos dentro y la valoración | ✅ simulado · 🟡 Discord | Rellena `LOG-CHANNEL-ID`, usa `/ticket-panel`, abre uno, sube una foto y ciérralo |
| Sorteos | `/giveaway start`, `end`, `reroll` | ✅ datos · 🟡 Discord | `/giveaway start 1m 1 VIP` |
| Avisos | Bienvenida, boosts, donaciones, reportes y sanciones | 🟡 | Rellena los canales en `CHANNELS` |

---

## No está hecho

| Función | Detalle |
|---|---|
| ❌ MongoDB | Conecta, pero no guarda sanciones ni el resto de datos. Usa MySQL |
| ❌ Plugin propio para Paper/Folia | El jar de Spigot sirve para Paper. Folia no está soportado |
| ❌ `/grant` sin MySQL | Sin base de datos los rangos se leen de `ranks.yml`, pero no se pueden dar con `/grant` |
| ❌ `/stafflist` entre varios proxys | Solo muestra el staff del proxy donde lo usas |

## Si algo falla

Apunta **qué comando usaste, con qué cuenta y versión**, y copia el error de la consola del proxy y del servidor.
