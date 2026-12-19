# Permisos de IoriCore

Lista generada desde `plugin.yml` (servidores) y `permissions.yml` (proxy). Los nombres del proxy se pueden cambiar en su `permissions.yml`.

## Paquetes (dan varios permisos de golpe)

| Permiso | Qué da | Nº de permisos |
|---|---|---|
| `ioricore.admin` | Full IoriCore access (/ioricore, every node and bypass). | 193 |
| `ioricore.staff` | Staff marker (alerts, vanish view, logs, moderation tools). | 43 |
| `ioricore.staffmode` | Toggle staff mode with /staff. | 7 |
| `ioricore.tags.*` | Every tag from tags.yml. | 22 |
| `ioricore.*` | Everything in IoriCore (same as ioricore.admin). | 1 |
| `ioricore.essentials.*` | Every essentials command, on yourself and on others. | 79 |
| `ioricore.essentials.others` | Use the essentials commands on other players (every .others node). | 16 |
| `ioricore.punish.*` | Every punishment command. | 10 |
| `ioricore.staffmode.*` | Every staff mode tool. | 8 |
| `ioricore.ranks.*` | Full rank management. | 11 |
| `ioricore.disguise.*` | Every disguise feature. | 4 |
| `ioricore.chat.*` | Chat control (clear, mute, slow, colour, bypass). | 7 |
| `ioricore.fly` | Short name of ioricore.essentials.fly. | 1 |
| `ioricore.fly.others` | Short name of ioricore.essentials.fly.others. | 2 |
| `ioricore.gamemode` | Short name of ioricore.essentials.gamemode. | 1 |
| `ioricore.gamemode.others` | Short name of ioricore.essentials.gamemode.others. | 2 |
| `ioricore.god` | Short name of ioricore.essentials.god. | 1 |
| `ioricore.god.others` | Short name of ioricore.essentials.god.others. | 2 |
| `ioricore.heal` | Short name of ioricore.essentials.heal. | 1 |
| `ioricore.heal.others` | Short name of ioricore.essentials.heal.others. | 2 |
| `ioricore.feed` | Short name of ioricore.essentials.feed. | 1 |
| `ioricore.feed.others` | Short name of ioricore.essentials.feed.others. | 2 |
| `ioricore.speed` | Short name of ioricore.essentials.speed. | 1 |
| `ioricore.speed.others` | Short name of ioricore.essentials.speed.others. | 2 |
| `ioricore.vanish` | Short name of ioricore.essentials.vanish. | 1 |
| `ioricore.vanish.others` | Short name of ioricore.essentials.vanish.others. | 2 |

## Servidores (Spigot)

### chat

| Permiso | Descripción |
|---|---|
| `ioricore.chat.color` | Use color codes in chat and private messages. |
| `ioricore.chat.format.owner` | Owner chat format. |
| `ioricore.chat.format.staff` | Staff chat format. |
| `ioricore.chat.clear` | Use /clearchat. |
| `ioricore.chat.mute` | Use /mutechat. |
| `ioricore.chat.slow` | Use /slowchat. |
| `ioricore.chat.bypass` | Talk while the chat is closed or slowed. |

### chatcolor

| Permiso | Descripción |
|---|---|
| `ioricore.chatcolor.*` | Use every chat colour (single colours are ioricore.chatcolor.<color>). |

### chatfilter

| Permiso | Descripción |
|---|---|
| `ioricore.chatfilter.bypass` | Skip the chat filter. |
| `ioricore.chatfilter.alerts` | See the messages caught by the chat filter. |

### chatgames

| Permiso | Descripción |
|---|---|
| `ioricore.chatgames.admin` | Force/skip ChatGames rounds. |

### commandfilter

| Permiso | Descripción |
|---|---|
| `ioricore.commandfilter.bypass` | Use and tab-complete blocked commands. |
| `ioricore.commandfilter.tab.*` | See every tab group of command-filter.yml. |

### discord

| Permiso | Descripción |
|---|---|
| `ioricore.discord.sync` | Use /sync to link Discord. |
| `ioricore.discord.unsync` | Use /unsync to unlink Discord. |

### disguise

| Permiso | Descripción |
|---|---|
| `ioricore.disguise.check` | Use /checkdisguise. |
| `ioricore.disguise.custom` | Pick any disguise name. |
| `ioricore.disguise.see` | Use the real name of disguised players. |
| `ioricore.disguise.vip` | Unlock the VIP disguises of disguise.yml. |

### economy

| Permiso | Descripción |
|---|---|
| `ioricore.economy.balance` | View your balance. |
| `ioricore.economy.balance.others` | View other players balance. |
| `ioricore.economy.pay` | Pay players. |
| `ioricore.economy.eco` | Economy admin give/take/set. |

### essentials

| Permiso | Descripción |
|---|---|
| `ioricore.essentials.heal` | Use /heal. |
| `ioricore.essentials.feed` | Use /feed. |
| `ioricore.essentials.fly` | Use /fly. |
| `ioricore.essentials.god` | Use /god. |
| `ioricore.essentials.gamemode` | Use /gamemode. |
| `ioricore.essentials.speed` | Use /speed. |
| `ioricore.essentials.kill` | Use /kill. |
| `ioricore.essentials.weather` | Use /weather. |
| `ioricore.essentials.time` | Use /time. |
| `ioricore.essentials.top` | Use /top. |
| `ioricore.essentials.world` | Use /world. |
| `ioricore.essentials.tp` | Use /tp. |
| `ioricore.essentials.tphere` | Use /tphere. |
| `ioricore.essentials.back` | Use /back. |
| `ioricore.essentials.nick` | Use /nick. |
| `ioricore.essentials.repair` | Use /repair. |
| `ioricore.essentials.enderchest` | Use /enderchest. |
| `ioricore.essentials.spawn` | Use /spawn. |
| `ioricore.essentials.setspawn` | Use /setspawn. |
| `ioricore.essentials.home` | Use /home. |
| `ioricore.essentials.sethome` | Use /sethome. |
| `ioricore.essentials.delhome` | Use /delhome. |
| `ioricore.essentials.homes` | Use /homes. |
| `ioricore.essentials.warp` | Use /warp. |
| `ioricore.essentials.setwarp` | Use /setwarp. |
| `ioricore.essentials.delwarp` | Use /delwarp. |
| `ioricore.essentials.tpa` | Use /tpa. |
| `ioricore.essentials.tpahere` | Use /tpahere. |
| `ioricore.essentials.tpaccept` | Use /tpaccept. |
| `ioricore.essentials.tpdeny` | Use /tpdeny. |
| `ioricore.essentials.msg` | Use /msg. |
| `ioricore.essentials.reply` | Use /reply. |
| `ioricore.essentials.vanish` | Use /vanish. |
| `ioricore.essentials.invsee` | Use /invsee. |
| `ioricore.essentials.clear` | Use /clear. |
| `ioricore.essentials.broadcast` | Use /broadcast. |
| `ioricore.essentials.healall` | Use /healall. |
| `ioricore.essentials.tpall` | Use /tpall. |
| `ioricore.essentials.give` | Use /give. |
| `ioricore.essentials.getpos` | Use /getpos. |
| `ioricore.essentials.disposal` | Use /disposal. |
| `ioricore.essentials.kit` | Use /kit. |
| `ioricore.essentials.createkit` | Use /createkit. |
| `ioricore.essentials.deletekit` | Use /deletekit. |
| `ioricore.essentials.workbench` | Use /workbench. |
| `ioricore.essentials.hat` | Use /hat. |
| `ioricore.essentials.socialspy` | Use /socialspy. |
| `ioricore.essentials.sudo` | Use /sudo. |
| `ioricore.essentials.list` | Use /list. |
| `ioricore.essentials.rename` | Use /rename. |
| `ioricore.essentials.lore` | Use /lore. |
| `ioricore.essentials.enchant` | Use /enchant. |
| `ioricore.essentials.more` | Use /more. |
| `ioricore.essentials.autofeed` | Use /autofeed. |
| `ioricore.essentials.masssay` | Use /masssay. |
| `ioricore.essentials.sudo.exempt` | Cannot be targeted by /sudo. |
| `ioricore.essentials.near` | Use /near. |
| `ioricore.essentials.ping` | Use /ping. |
| `ioricore.essentials.realname` | Use /realname. |
| `ioricore.essentials.tpcancel` | Use /tpcancel. |
| `ioricore.essentials.tppos` | Use /tppos. |
| `ioricore.essentials.me` | Use /me. |
| `ioricore.essentials.ignore` | Use /ignore. |
| `ioricore.essentials.skull` | Use /skull. |
| `ioricore.essentials.clear.others` | Use /clear on other players. |
| `ioricore.essentials.enderchest.others` | Use /enderchest on other players. |
| `ioricore.essentials.feed.others` | Use /feed on other players. |
| `ioricore.essentials.fly.others` | Use /fly on other players. |
| `ioricore.essentials.gamemode.others` | Use /gamemode on other players. |
| `ioricore.essentials.getpos.others` | Use /getpos on other players. |
| `ioricore.essentials.god.others` | Use /god on other players. |
| `ioricore.essentials.heal.others` | Use /heal on other players. |
| `ioricore.essentials.kill.others` | Use /kill on other players. |
| `ioricore.essentials.ping.others` | Use /ping on other players. |
| `ioricore.essentials.spawn.others` | Use /spawn on other players. |
| `ioricore.essentials.speed.others` | Use /speed on other players. |
| `ioricore.essentials.tp.others` | Use /tp on other players. |
| `ioricore.essentials.vanish.others` | Use /vanish on other players. |
| `ioricore.essentials.repair.all` | Repair every item with /repair all. |
| `ioricore.essentials.sethome.unlimited` | No home limit. |

### general

| Permiso | Descripción |
|---|---|
| `ioricore.ranks` | Open /ranks menu and use rank commands. |
| `ioricore.joineffects` | Preview join effects with /joineffects. |
| `ioricore.whitelist` | Use /whitelist. |
| `ioricore.staffreg` | Register for staff auth (/staffreg). |
| `ioricore.settings` | Open /settings. |
| `ioricore.scoreboard` | Toggle sidebar scoreboard. |
| `ioricore.help` | See the player help (/help). |
| `ioricore.tags` | Use /tag. |
| `ioricore.coinshop` | Open /coinshop. |
| `ioricore.chatgames` | Use /chatgames help. |
| `ioricore.gender` | Use /gender. |
| `ioricore.welcome` | Use the welcome button and /welcome. |
| `ioricore.chatcolor` | Use /chatcolor. |
| `ioricore.disguise` | Use /disguise. |

### join

| Permiso | Descripción |
|---|---|
| `ioricore.join.brand` | See join brand alerts (premium/cracked/bedrock). |

### joineffect

| Permiso | Descripción |
|---|---|
| `ioricore.joineffect.*` | Use every join effect. |

### joineffects

| Permiso | Descripción |
|---|---|
| `ioricore.joineffects.vip` | Get the VIP join sequences. |
| `ioricore.joineffects.staff` | Get the staff join sequence. |
| `ioricore.joineffects.menu` | Open the join effects menu. |

### kit

| Permiso | Descripción |
|---|---|
| `ioricore.kit.*` | Claim every kit (per kit: ioricore.kit.<name>). |

### logs

| Permiso | Descripción |
|---|---|
| `ioricore.logs.staff` | Chat logs staff label. |
| `ioricore.logs.donor` | Chat logs donor label. |

### punish

| Permiso | Descripción |
|---|---|
| `ioricore.punish.bypass` | Punish anyone regardless of rank weight or exemption. |
| `ioricore.punish.exempt` | Cannot be punished by staff without ioricore.punish.bypass. |
| `ioricore.punish.ban` | Use /ban and /tempban. |
| `ioricore.punish.banip` | Use /banip and /tempbanip. |
| `ioricore.punish.mute` | Use /mute and /tempmute. |
| `ioricore.punish.warn` | Use /warn. |
| `ioricore.punish.kick` | Use /kick. |
| `ioricore.punish.unban` | Use /unban and /pardon. |
| `ioricore.punish.unmute` | Use /unmute. |
| `ioricore.punish.unwarn` | Use /unwarn. |
| `ioricore.punish.history` | Use /history. |
| `ioricore.punish.menu` | Open /punish menu. |

### rank

| Permiso | Descripción |
|---|---|
| `ioricore.rank.owner` | Owner rank marker. |
| `ioricore.rank.staff` | Staff rank marker. |
| `ioricore.rank.donor` | Donor rank marker. |

### ranks

| Permiso | Descripción |
|---|---|
| `ioricore.ranks.create` | Create ranks. |
| `ioricore.ranks.delete` | Delete ranks. |
| `ioricore.ranks.info` | View rank info. |
| `ioricore.ranks.edit` | Edit rank fields, parents and flags. |
| `ioricore.ranks.permissions` | Edit rank permissions. |
| `ioricore.ranks.grant` | Grant ranks to players. |
| `ioricore.ranks.ungrant` | Remove rank grants. |
| `ioricore.ranks.demote` | Use /demote. |
| `ioricore.ranks.grants` | View grant history. |
| `ioricore.ranks.edit.flags` | Edit rank flags in the rank editor. |
| `ioricore.ranks.grant.any` | Grant or remove ranks of any weight. |

### staff

| Permiso | Descripción |
|---|---|
| `ioricore.staff.note` | Use /note. |

### staffchat

| Permiso | Descripción |
|---|---|
| `ioricore.staffchat.send` | Send messages to staff chat. |
| `ioricore.staffchat.receive` | Receive staff chat messages. |

### staffmode

| Permiso | Descripción |
|---|---|
| `ioricore.staffmode.freeze` | Freeze players via /freeze, /staff freeze or hotbar. |
| `ioricore.staffmode.freeze.bypass` | Cannot be frozen by staff. |
| `ioricore.staffmode.vanish` | Toggle vanish while in staff mode. |
| `ioricore.staffmode.inspect` | Inspect inventories in staff mode. |
| `ioricore.staffmode.randomtp` | Random teleport hotbar in staff mode. |
| `ioricore.staffmode.players` | Open the online players staff menu. |
| `ioricore.staffmode.thru` | Phase through walls with the staff hotbar. |
| `ioricore.staffmode.teleport` | Teleport to a player from staff menus. |
| `ioricore.staffmode.build` | Bypass block/entity interaction lock in staff mode. |

### tags

| Permiso | Descripción |
|---|---|
| `ioricore.tags.equip` | Equip/unequip tags. |
| `ioricore.tags.heart` | Tag heart. |
| `ioricore.tags.star` | Tag star. |
| `ioricore.tags.crown` | Tag crown. |
| `ioricore.tags.verified` | Tag verified. |
| `ioricore.tags.dollar` | Tag dollar. |
| `ioricore.tags.fire` | Tag fire. |
| `ioricore.tags.ice` | Tag ice. |
| `ioricore.tags.lightning` | Tag lightning. |
| `ioricore.tags.flower` | Tag flower. |
| `ioricore.tags.moon` | Tag moon. |
| `ioricore.tags.sun` | Tag sun. |
| `ioricore.tags.skull` | Tag skull. |
| `ioricore.tags.sword` | Tag sword. |
| `ioricore.tags.bow` | Tag bow. |
| `ioricore.tags.music` | Tag music. |
| `ioricore.tags.king` | Tag king. |
| `ioricore.tags.queen` | Tag queen. |
| `ioricore.tags.vip` | Tag vip. |
| `ioricore.tags.elite` | Tag elite. |
| `ioricore.tags.ultra` | Tag ultra. |
| `ioricore.tags.christmas` | Tag christmas. |
| `ioricore.tags.halloween` | Tag halloween. |

### vanish

| Permiso | Descripción |
|---|---|
| `ioricore.vanish.see` | See vanished players. |

### world

| Permiso | Descripción |
|---|---|
| `ioricore.world.bypass` | Bypass world management block flags. |

## Proxy (Velocity / Bungee)

Con LuckPerms, `ioriproxy.*` da todos.

| Permiso | Para qué |
|---|---|
| `ioriproxy.reload` | Comando principal /ioriproxy (incluye recargar) |
| `ioriproxy.redistest` | /redistest |
| `ioriproxy.send` | /send |
| `ioriproxy.send.other` | Enviar a otros jugadores con /send |
| `ioriproxy.goto` | /goto |
| `ioriproxy.find` | /find |
| `ioriproxy.servers` | /servers |
| `ioriproxy.playtime.others` | /playtime de otros jugadores |
| `ioriproxy.ping.other` | /ping de otros jugadores |
| `ioriproxy.announce` | /announce |
| `ioriproxy.alert` | /alert |
| `ioriproxy.seen` | /seen |
| `ioriproxy.seen.ipaddress` | Ver la IP en /seen |
| `ioriproxy.profile.other` | /profile de otros jugadores |
| `ioriproxy.alts` | /alts |
| `ioriproxy.transfer` | /transfer |
| `ioriproxy.server.health` | Recibir avisos de servidores caídos o recuperados |
| `ioriproxy.staff` | Marca al jugador como staff |
| `ioriproxy.stafflist` | /stafflist |
| `ioriproxy.alerts` | Recibir avisos de entradas, salidas, cambios de servidor, /send, mantenimiento y multicuentas |
| `ioriproxy.staffchat.send` | Escribir en el chat del staff |
| `ioriproxy.staffchat.receive` | Leer el chat del staff |
| `ioriproxy.adminchat.send` | Escribir en el chat de administración |
| `ioriproxy.adminchat.receive` | Leer el chat de administración |
| `ioriproxy.analytics` | /analytics |
| `ioriproxy.friends.spy` | Ver los mensajes privados entre amigos |
| `ioriproxy.friends.broadcast` | /friend broadcast |
| `ioriproxy.maintenance` | /maintenance, incluida su whitelist |
| `ioriproxy.blacklist` | /blacklist y /unblacklist |
| `ioriproxy.report.receive` | Recibir los reportes y usar /reports |
| `ioriproxy.report.resolve` | Resolver reportes: /reports resolve |
| `ioriproxy.report.title.bypass` | No mostrar el título en pantalla al llegar un reporte |
| `ioriproxy.request.receive` | Recibir las peticiones de ayuda |
| `ioriproxy.request.reply` | Responder peticiones: /request reply (también permite move) |
| `ioriproxy.request.move` | /request move |
| `ioriproxy.stream` | /stream |
| `ioriproxy.youtube` | /youtube |
| `ioriproxy.donations` | /donation y /ggwave |
| `ioriproxy.commandwhitelist.bypass` | Saltarse el filtro de comandos de settings.yml |
| `ioriproxy.commandwhitelist.notify` | Recibir un aviso cuando alguien intenta usar un comando bloqueado |
| `ioriproxy.staff.admin` | Solo se usan si STAFF.GROUPS (abajo) está vacío. |
| `ioriproxy.staff.mod` |  |
| `ioriproxy.staff.helper` |  |
| `ioriproxy.staff.admin` |  |
| `ioriproxy.staff.mod` |  |
| `ioriproxy.staff.helper` |  |
