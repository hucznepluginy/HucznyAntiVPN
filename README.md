<div align="center">

# HucznyAntiVPN

### An anti-VPN / anti-proxy shield that you can set however you want!

<img src="https://img.shields.io/badge/VERSION-2.0-blue?style=for-the-badge" alt="Version" /> <img src="https://img.shields.io/badge/MINECRAFT-1.21%2B-yellow?style=for-the-badge" alt="Minecraft" /> <img src="https://img.shields.io/badge/PAPER%20%7C%20SPIGOT%20%7C%20VELOCITY-ONE%20JAR-brightgreen?style=for-the-badge" alt="One jar" /> <img src="https://img.shields.io/badge/JAVA-21%2B-orange?style=for-the-badge" alt="Java" />

<a href="https://bstats.org/plugin/bukkit/HucznyAntiVPN/35901"><img src="https://img.shields.io/badge/BSTATS-LIVE-009688?style=for-the-badge" alt="bStats" /></a> <a href="https://discord.gg/JpbpRBqSjV"><img src="https://img.shields.io/badge/DISCORD-JOIN%20SERVER-5865F2?style=for-the-badge&logo=discord&logoColor=white" alt="Discord" /></a> <a href="LICENSE"><img src="https://img.shields.io/badge/LICENSE-GPL--3.0--or--later-blue?style=for-the-badge" alt="License" /></a>

---

</div>

<div align="center">

# Install

</div>

1. **Download** the jar from the Download tab (or build it yourself).
2. **Drop** the **same** jar into the server's `plugins/` folder - on **Paper/Spigot** and/or on **Velocity** (it detects the platform by itself).
3. **Restart** the server (do not use `/reload` in production) - `config.yml`, `database.yml`, `webhooks.yml`, `motd.yml`, `whitelist.yml` and the `lang/` folder are generated.
4. **Paste** your free [ProxyCheck.io](https://proxycheck.io/) key into `plugins/HucznyAntiVPN/config.yml` (`settings.api-key`).
5. Run `/antivpn reload`, then check `/antivpn status` and the console - `API key: configured` and no `Could not connect to …` warning means you are protected.

<div align="center">

# The purpose of Proxy / VPN 

</div>

### Why even use **this plugin** or any other that does **the same**?

First, and for most servers the most important:
- You can't change your IP address just by downloading some random software.
- If you ban someone's IP address and they come back using a free VPN with lots of locations, then an IP ban is useless.

Second, and for some servers THAT will be even more important:
- It works like a basic Antibot - why? - imagine someone tries to flood your server with bots:
- Every bot needs a different IP - otherwise you can ban all of them with one command, AND the server simply won't let that many accounts join at the same time from the same IP address.
- Without an AntiVPN/AntiProxy, someone can get 100 working IPs for even $2 - with our AntiProxy, those IPs will be detected as a PROXY and get kicked right away!
- *(Note: Keep in mind this isn't a full replacement for a dedicated AntiBot, it blocks cheap proxies and VPNs, though advanced residential IPs might still get through).*

### Why use **our** plugin instead of **another** one?

We checked some other plugins, for example: KauriVPN - it's paid (it has a free plan, but with VERY strict limits), and even though it worked, when I tested a lot of bots at the same time, they weren't kicked instantly.

Meanwhile, HucznyAntiVPN is Free and Open Source, so you can modify it however you want without any issues. 
It even works directly on your Proxy, so before any bot can even reach your lobby or sub-servers, it gets kicked!
It uses proxycheck.io, which gives you 1k requests per day FOR FREE so as long as you don't exceed 1k unique joins in a single day, you're good. 
And if you REALLY need more, you can easily upgrade your plan there.
*(DISCLAIMER: We are NOT affiliated with them in any way, we just saw that it works great and keeps things free for most servers).*

<div align="center">

# Key features

</div>

- **Every connection is verified** before the player joins (Paper pre-login, Velocity pre-login) - no client mod, no resource pack
- **Block VPN, Proxy, Tor and Datacenter/Hosting** - everything ProxyCheck flags as `proxy: yes` is blocked, the datacenter `type` list (`Hosting`, `Datacenter`, `VPS`, `Business`, ...) is fully configurable and an optional `block-risk` threshold blocks anything with a high risk score
- **One JAR for Paper/Spigot and Velocity** - same file everywhere, nothing extra to download
- **Choose what happens when the API dies** - `fail-mode: OPEN` lets players in, `CLOSED` keeps them out
- **Your API quota is safe** - one request per IP (parallel logins share it), a JSON/MySQL cache and a backoff after the rate limit
- **Whitelist IPs, players and whole ASNs** (mobile carriers) straight from the game
- **Staff alerts + Discord webhooks** with embeds, placeholders and multiple URLs
- **Custom MOTD** shown to addresses already known as VPN

<div align="center">

# Compatibility

</div>

- **Standalone** - no other plugins are required (a permissions plugin is recommended though). The only external piece is a **free ProxyCheck.io API key** (1000 checks/day with a key, 100 without).
- **Paper** is recommended (full MOTD support: `version-name`, `max-players`, `hide-players`). **Spigot** works too, just without the version-name part of the MOTD.
- Built on **Java 21**, targeting **Paper/Spigot 1.21.x** and **Velocity 3.3+** (Java 21 or newer is required).
- **Behind a proxy, run the jar on the proxy** (Velocity) - that is the only setup where the check sees the player's real address instead of the proxy's.
- **Never set `settings.bungeecord: true` in the backend's `spigot.yml`** - that is legacy BungeeCord forwarding and the plugin then only sees the proxy address (`127.0.0.1`), so nothing gets blocked. With **Velocity `player-info-forwarding-mode = "modern"`** keep `settings.bungeecord: false` on the backend and enable `proxies.velocity.enabled: true` in `config/paper-global.yml`.
- You can also look at our [bStats](https://bstats.org/plugin/bukkit/HucznyAntiVPN/35901) page to see where the plugin is used.

<div align="center">

# Additional features

</div>

- **Try the check without waiting for a player** - `/antivpn check <ip|player>` prints country, ASN and the verdict instantly
- **See what the plugin is doing** - `/antivpn status` shows cache size, TTL, cache hits, API errors, in-flight checks and fail-mode
- **Inspect and clean the cache** - `/antivpn cache info <ip|player>` and `/antivpn clearcache <ip|all>`
- Use **JSON (default) or MySQL** - the MySQL JDBC driver is **bundled**, nothing else to install
- **Shared cache** - when both Paper and Velocity point at the same MySQL database they never check the same address twice
- API failures are **never cached as "clean"**, so an outage cannot create a permanent hole in your protection
- **Backoff** after a rate limit (`backoff-seconds`), so you stop hammering the API and recover on your own
- Easily **reload the whole configuration** (config, messages, whitelist, webhooks, MOTD) with one command, no restart required
- Fully **translated messages** in `lang/` (`en`, `pl`) with **in-game switching** - `/antivpn lang pl`
- bStats is working but you can always disable it in `plugins/bStats/config.yml`
- **Tab completion** on every sub-command, including `/antivpn` → `whitelist` → `asn` → `add`

<div align="center">

# Commands

</div>

| Command | Description |
| --- | --- |
| `/antivpn` | Shows the help screen |
| `/antivpn status` | Verification status, cache, fail-mode and API errors |
| `/antivpn check <ip\|player>` | Looks an address (or an online player's address) up right now |
| `/antivpn cache info <ip\|player>` | Details of a cached entry (verdict, ASN, country, remaining TTL) |
| `/antivpn clearcache <ip\|all>` | Clears one address or the whole cache |
| `/antivpn whitelist list` | Lists whitelisted addresses, players and ASNs |
| `/antivpn whitelist add <ip\|player>` | Adds an address or a player name to the whitelist (type detected automatically) |
| `/antivpn whitelist remove <ip\|player>` | Removes an address or a player name from the whitelist |
| `/antivpn whitelist asn list` | Lists whitelisted ASNs (mobile carriers) |
| `/antivpn whitelist asn remove <AS12345>` | Removes an ASN from the whitelist (adding one is done in `whitelist.yml`) |
| `/antivpn testwebhook [event]` | Sends a test Discord webhook (e.g. `vpn-block`) |
| `/antivpn lang [code]` | Shows the language list or switches it (`en`, `pl`) and saves the choice |
| `/antivpn reload` | Reloads config, messages, whitelist, webhooks and storage |

Aliases: `/avpn`, `/hucznyantivpn` (Paper/Spigot) & `/velocityantivpn`, `/hucznyantivpn` (Velocity)

Every message above (including the help lines) is editable in `lang/<code>.yml`.

<div align="center">

# Permissions

</div>

| Permission | Description | Default |
| --- | --- | --- |
| `antivpn.admin` | Access to `/antivpn` and all sub-commands | OP |
| `antivpn.notify` | Receives chat alerts about blocked connections | OP |
| `antivpn.bypass` | Skips the verification completely | Nobody |

<div align="center">

# How a connection is checked

</div>

1. **Whitelist first** - a whitelisted address, player name, ASN or the `antivpn.bypass` permission ends the check with a pass (the ASN list even wins over a positive VPN verdict).
2. **Cache second** - a fresh entry (younger than `api.keep-cached-for`) is used, so the API is not touched at all.
3. **Coalescing** - parallel logins from the same address wait for the **one** request that is already in flight.
4. **API** - ProxyCheck returns `proxy`, `type`, `risk`, `country` and `asn`. The verdict is blocked when **any** of these is true: `proxy: yes`, the `type` is listed in `block-types` (only while `block-datacenter` is on), or the `risk` score reaches `block-risk`. The verdict is then cached.
5. **Failure** - timeouts, network errors and rate limits are handled by `fail-mode` and are **not** written to the cache.

<div align="center">

# Configuration

</div>

```yaml
settings:
  # The language used in messages
  # You can create custom languages in 'lang' folder
  # or edit existing files
  language: "en"

  # Chat notifications for staff (requires antivpn.notify permission)
  staff-alerts: true

  # ProxyCheck API key (register for free at https://proxycheck.io)
  api-key: "YOUR_API_KEY"

  # You can disable bStats in plugins/bStats/config.yml

api:
  # Timeout of a single ProxyCheck request (seconds)
  timeout-seconds: 3

  # Maximum amount of parallel API requests
  max-concurrent-checks: 4

  # What to do when the API is unreachable / rate limited / network error:
  # OPEN   - let the player in (default, never blocks by accident)
  # CLOSED - deny the player (safer, but an API outage keeps everyone out)
  fail-mode: "OPEN"

  # After hitting the rate limit (warning/deny) pause all requests for N seconds
  backoff-seconds: 60

  # How many minutes to remember uncertain results (error/timeout), 0 = never
  unknown-cache-minutes: 0

  # How long should the data be cached for? (in hours)
  keep-cached-for: "24"

detection:
  # Master switch for the "type" check below: with false the whole block-types
  # list is ignored (proxy: yes and block-risk keep working on their own).
  block-datacenter: true
  # ProxyCheck "type" values treated as datacenter / unwanted networks
  #
  # "Business" is here on purpose: corporate and business-class ranges are
  # reported by ProxyCheck as  proxy: no, type: Business, risk: 0  - so neither
  # the VPN flag nor the risk score catches them. Remove "Business" if players
  # behind a company network should be allowed in.
  block-types:
    - "Hosting"
    - "Datacenter"
    - "VPS"
    - "Business"

  # Extra safety net: block when the ProxyCheck risk score is at least this value.
  # 0 disables the rule (only proxy:yes and the block-types list above are used,
  # and that list only while block-datacenter is true).
  # Range: 0-100. A sane value is 33-66; anything low starts blocking real players.
  # Remember that addresses behind VPN providers rarely have a high risk score,
  # which is why block-types has to cover them as well.
  block-risk: 0
```

### `block-datacenter` vs `block-types`

`block-datacenter` is the **master switch** for the `type` field: with `false` the whole `block-types` list is ignored, as there is nothing to match against. The `proxy: yes` flag and `block-risk` do **not** depend on it.

So if one category should be allowed - corporate players showing up as `Business`, for example - remove that entry from `block-types`. Turning `block-datacenter` off instead would also stop blocking `Hosting`, `Datacenter` and `VPS`.

### Business and datacenter addresses (`risk: 0`)

Some of the most common VPN exits are sold as **business** or hosting space, and ProxyCheck reports them as:

```json
{ "proxy": "no", "type": "Business", "risk": 0 }
```

A check that only looks at `proxy` (or only at the risk score) would let such an address in - the VPN flag is `no` and the risk is `0`. That is why `type` is compared with `block-types` and `Business` ships in the default list. If players behind a company network should be allowed, remove `Business` from the list (or whitelist their ASN).

`block-risk` is the second safety net and works independently of the VPN flag: with `block-risk: 33` every address whose score is **33 or higher** is refused, `0` disables the rule, and an address with an unknown score is never blocked by it.

> Changing `detection` settings only affects **new** lookups - cached verdicts live for `api.keep-cached-for`. Run `/antivpn clearcache all` (or `/antivpn reload`, which also reloads the config) after editing them, otherwise an address that was allowed before stays allowed until its entry expires.

### Fail mode

| Situation | `OPEN` (default) | `CLOSED` |
| --- | --- | --- |
| Address verified as clean | lets the player in | lets the player in |
| Address verified as VPN/Proxy | kicks the player | kicks the player |
| API limit / error / timeout | lets the player in | kicks the player |

API errors are **never** saved as a clean result, so they cannot create a lasting hole.

<div align="center">

# Storage

</div>

- **JSON (default)** - `plugins/HucznyAntiVPN/cache/cache.json`, written atomically (`.tmp` → rename) and saved every 5 minutes. Zero setup.
- **MySQL** - set `storage.type: MYSQL` in **`database.yml`**. The **JDBC driver is bundled** in the JAR, the `vpn_cache` table is created automatically, and if the connection fails the plugin logs the reason and falls back to JSON instead of breaking logins. The **database itself must exist** (`CREATE DATABASE hucznyantivpn;`) - the plugin only creates the table inside it. TLS and MySQL 8/9 authentication (`caching_sha2_password`) are handled for you, so no extra JDBC parameters are needed in the config.
- **Shared cache** - point Paper and Velocity at the same database and one verdict serves both (e.g. proxy and backend).

<div align="center">

# Whitelist

</div>

Everything lives in `whitelist.yml` and every entry carries its type, so a player name can never be mistaken for an address:

```yaml
whitelist:
  - "ip:127.0.0.1"
  - "player:Notch"
  - "asn:AS5617"   # Orange Polska
```

- `/antivpn whitelist add <value>` detects the type itself: a valid address becomes `ip:...`, a player name `player:...`. The file is rewritten in place, so every comment, inline note and the order of the entries is kept.
- ASNs are added by hand (`asn:AS5617`) - they are compared case-insensitively and always win over a positive VPN verdict. `/antivpn whitelist asn remove AS5617` removes them again.
- Old, unprefixed entries are still read and auto-detected, so upgrading cannot silently un-whitelist anybody.

<div align="center">

# Discord webhooks

</div>

Everything lives in `webhooks.yml`: enable/disable, server name, bot name and avatar, multiple URLs, and one embed per event. Available placeholders: `{PLAYER}`, `{IP}`, `{COUNTRY}`, `{ASN}`, `{SERVER}`, `{DATE}`, `{TIME}`.

Per event you can configure: `title`, `description`, `color` (name or hex), `thumbnail`, `image`, `footer`, `footer-icon`, `fields` (name/value/inline) and `ping`. Test it with `/antivpn testwebhook vpn-block` - the placeholder URL (`PASTE_YOUR_WEBHOOK_HERE`) is ignored until you replace it, so a fresh install never spams anything.

<div align="center">

# Custom MOTD

</div>

When the ping comes from an address that is already known as VPN, `motd.yml` replaces your normal MOTD (only addresses that were verified before, so unknown addresses still see the real MOTD). Options: `enabled`, `description.line-1`, `description.line-2`, `players.enabled`, `players.online`, `players.max`, `version-name.enabled`, `version-name.text`, `version-name.custom-protocol`, `favicon.enabled`, `favicon.type` and `hover.type`/`hover.text`. Lines support `&a` codes, `&#RRGGBB` hex colours and `<center>`. The icon is read from `plugins/HucznyAntiVPN/favicon/` (64x64 PNG). Paper cannot change the hover text or the real online count - only Velocity can.

<div align="center">

# Languages

</div>

```text
plugins/HucznyAntiVPN/
└─ lang/
   ├─ en.yml   -> English (default, fallback for missing keys)
   └─ pl.yml   -> Polski
```

- Switch in game with `/antivpn lang pl` - the choice is saved into `config.yml` (`settings.language`) **without destroying your comments**, or set `settings.language: "pl"` by hand.
- A missing key in the chosen file is taken from `en.yml`, so a translation does not have to be complete.
- Want another language? Copy `en.yml` as e.g. `de.yml`, translate it and register the code in `LanguageCatalog` (`pl.hukalan.antivpn.universal.lang`). The list is shared by Paper and Velocity.

<div align="center">

# Metrics

</div>

Anonymous statistics (version, platform, server count) are sent through [bStats](https://bstats.org/plugin/bukkit/HucznyAntiVPN/35901) - ID `35901`. The library is shaded into `pl.hukalan.antivpn.universal.libs.bstats` and works on Paper and Velocity. Custom charts: `databaseType` (`MySQL` / `JSON file`) and `languageUsed` (`en` / `pl`).

Opt out any time: `plugins/bStats/config.yml` → `enabled: false`. The plugin works perfectly without internet - metrics are fully optional and never block a login.

<div align="center">

# Troubleshooting

</div>

- **Nothing is blocked behind a proxy** - the plugin sees the proxy address (`127.0.0.1`), not the player's. Install the jar on the **Velocity** proxy. If you keep it on the backend, `settings.bungeecord: true` in `spigot.yml` (legacy BungeeCord forwarding) has to stay `false`, while Velocity uses `player-info-forwarding-mode = "modern"` and the backend enables `proxies.velocity.enabled: true` in `config/paper-global.yml`.
- **Upgrading from 1.x** - your old `messages.yml` is moved into `lang/` automatically and a copy is kept as `messages.yml.old`, so nothing you translated is lost.
- **`API key: MISSING!` in `/antivpn status`** - the placeholder key was not replaced or `/antivpn reload` was not run.
- **A player on a "business"/corporate IP gets through** - ProxyCheck reports those as `proxy: no`, `type: Business`, `risk: 0`. Keep `Business` in `detection.block-types` (default) and/or set `detection.block-risk`; whitelist the ASN of a company you trust instead of dropping the whole rule.
- **Mobile players (LTE/5G, CGNAT) get kicked** - add their ASN (`asn:AS12345` in `whitelist.yml`) instead of disabling the protection.
- **A legit player is blocked once** - `/antivpn whitelist add <player>` or give `antivpn.bypass`; the cached verdict can also be cleared with `/antivpn clearcache <ip>`.
- **`Could not connect to MySQL … falling back to JSON`** - logins keep working on the JSON cache, but the shared cache is off. The console line now contains the real cause together with the `user@host:port/database` it tried: `Unknown database` → create it (`CREATE DATABASE hucznyantivpn;`), `Access denied` → wrong user/password or missing privileges, `Communications link failure` / `Connection refused` → nothing is listening there (service down, wrong port, firewall). Fix `storage.mysql` in `database.yml` and run `/antivpn reload` - it reconnects immediately; `/antivpn status` shows `JSON (MySQL unavailable)` until then.
- **Logins feel slow** - lower `api.timeout-seconds` and/or raise `max-concurrent-checks`; with a warm cache no request is made at all.

<div align="center">

# Build from source

</div>

1. **Requirements:** JDK 21+ and Maven 3.9+.
2. `mvn -B clean verify -f universal/pom.xml` - runs the unit tests and produces `universal/target/HucznyAntiVPN-<version>.jar` (~2.9 MB, MySQL driver + bStats shaded in).
3. `mvn -B test -f universal/pom.xml` alone runs only the unit tests (no server and no API key required).

The code is split into `api/`, `cache/`, `check/`, `lang/` and `platform/` (no Bukkit/Velocity imports, fully unit tested) plus thin `paper/` and `velocity/` adapters. A GitHub Actions workflow builds and tests every push, and the same JAR goes to Paper **and** Velocity.

<div align="center">

# Authors

</div>

HucznyAntiVPN is part of the **HucznePluginy** organization - feel free to check out our other plugins!
