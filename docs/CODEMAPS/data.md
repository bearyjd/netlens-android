# Data Layer

## Database

`NetLensDatabase` — Room with exported schemas. v1.7.0 ships schema v20. Schema v21 (saved-scan
evidence), v22 (device alert history), v23 (LAN throughput history) and v24 (watched-network identity keys) are
merged and in the v1.8.0 release candidate (not tagged, not published).

Forward migrations: `MIGRATION_4_5` … `MIGRATION_23_24` in `DataModule`.
Recent: v13 = device inventory (`WatchedNetworkEntity`, `KnownDeviceEntity.customName/
networkId`); v14 = `SpeedTestHistoryEntry.latencyMethod` (distinguishes old full-HTTPS
latency rows from new TCP-connect-RTT rows); v15 = Wi-Fi coverage survey
(`WifiSurveySessionEntity`, `WifiSurveyPointEntity`); v16 = `LanScanInventoryEntry`
(saved LAN scan collections); v17 = fingerprint confidence/evidence; v18 = `model` + user
override columns; v19 = device identity (see below); v20 = merge log; v21 = network key, label and
completeness on LAN scan history and saved inventories; v22 = device alert history; v23 = LAN throughput
history (`history_lan_throughput`: host, port, direction, requested and measured seconds, bytes, Mbps); v24 =
`watched_networks` rebuilt around `identityKey`, so a network can be recognised by its router's certificate key.

**Every schema change needs a `Migration`** — the builder falls back destructively only on
*downgrade*. Keep exported schema JSON in [`core/data/schemas/`](../../core/data/schemas/).

Migrations and real `@Query` SQL are covered by Robolectric tests (`MigrationTest`,
`KnownDeviceDaoTest` — via the opt-in `netlens.android.robolectric` plugin, PR #155).
Room stays pinned to 2.6.1 deliberately: the tests use the classic `MigrationTestHelper`
constructor that Room 2.7's KMP release removed.

```
core/data/src/main/kotlin/com/ventouxlabs/netlens/core/data/
├── NetLensDatabase.kt              (RoomDatabase and entity registry)
├── dao/                            (Room queries and transactions)
├── model/                          (entity + UI projection classes)
├── repository/                     (HistoryRepository interface + Impl over 13 DAOs)
├── preferences/                    (UserPreferencesRepository — injectable DataStore)
├── secure/                         (KeyValueStore, EncryptedKeyValueStore)
└── di/
    ├── DataModule.kt               (Room provider + migrations, SingletonComponent)
    ├── RepositoryModule.kt         (@Binds HistoryRepositoryImpl → HistoryRepository)
    └── PreferencesModule.kt        (DataStore / SharedPreferences providers)
```

## Entities & DAOs

| Entity | DAO | Used By |
|--------|-----|---------|
| SavedHost | — | LanScan (inline) |
| WolTarget | WolTargetDao | WoL |
| NetworkEvent | NetworkEventDao | NetLog |
| MonitoredEndpoint | EndpointDao | Monitor |
| EndpointCheck | EndpointDao | Monitor |
| PingHistoryEntry | PingHistoryDao | Ping, History |
| LanScanHistoryEntry | LanScanHistoryDao | LanScan, History |
| PortScanHistoryEntry | PortScanHistoryDao | PortScan, History |
| DnsHistoryEntry | DnsHistoryDao | DNS, History |
| WhoisHistoryEntry | WhoisHistoryDao | WHOIS, History |
| IpInfoHistoryEntry | IpInfoHistoryDao | IpInfo, History |
| TracerouteHistoryEntry | TracerouteHistoryDao | Traceroute, History |
| TlsHistoryEntry | TlsHistoryDao | TLS, History |
| HttpTesterHistoryEntry | HttpTesterHistoryDao | HttpTester, History |
| MdnsHistoryEntry | MdnsHistoryDao | mDNS, History |
| WolHistoryEntry | WolHistoryDao | WoL, History |
| SpeedTestHistoryEntry | SpeedTestHistoryDao | SpeedTest, History (+ latencyMethod tag; latencyMs -1 = not measured, read via `measuredLatencyMs`) |
| LanThroughputHistoryEntry | LanThroughputHistoryDao | LAN Throughput, History. Completed runs only: a cancelled, failed or refused run is never stored |
| KnownDeviceEntity | KnownDeviceDao | LanScan + Devices (inventory, custom names, new-device alerts) |
| DeviceAlertEntity | KnownDeviceDao | Device alert history (v22): newest 200, retargeted on merge and removed on device deletion |
| WatchedNetworkEntity | WatchedNetworkDao | Devices (Pro background watch; `identityKey` = gateway MAC, or the router's certificate key when Android hides the MAC) |
| LanScanInventoryEntry | LanScanInventoryDao | LanScan (saved scan collections, v16) |
| DeviceIdentifierEntity | DeviceIdentifierDao | Identity (v19): MAC/UDN/key identifiers per device; UNIQUE (kind, value, scopeKey), scopeKey '' = global |
| DeviceObservationEntity | DeviceObservationDao | Identity (v19): fingerprint evidence rows, capped per device |
| DeviceSightingEntity | DeviceSightingDao | Identity (v19): which network a device was seen on |
| DeviceMergeDecisionEntity | DeviceMergeDecisionDao | Identity (v19): persisted merge suggestions / 'distinct' decisions |
| NetworkKeyAliasEntity | NetworkKeyAliasDao | Identity (v19): alias network key -> canonical key |
| MergeLogEntity | DeviceIdentityDao | Bounded on-device merge audit (v20) |
| (no entity) | DeviceIdentityDao | Identity (v19): the two multi-table `@Transaction` writes, `mergeDevices` (move children, combine user fields via `mergeUserFields`: tags/notes union, others fill only when empty; delete loser last) and `insertDeviceWithIdentifiers` (replaces the dropped MAC unique index) |
| WifiSurveySessionEntity | WifiSurveyDao | WiFi coverage survey (v15) |
| WifiSurveyPointEntity | WifiSurveyDao | Wi-Fi coverage survey — aggregated capture spots (v15); completed pair loads in one transaction for comparison |

**Write-path ownership (`known_devices`):** scan-derived columns (`hostname`, `ip`,
`vendor`, `deviceType`, `osGuess`) belong to `DeviceInventoryRepository.persistScan` via
`KnownDeviceDao.updateScanDetails`; user-authored columns (`customName`, `tags`, `notes`,
`location`) belong to the Devices detail sheet via the guarded `KnownDeviceDao.saveUserDetails`
(writes only the fields the user changed; returns Merged/Conflict/Gone instead of writing when the
row was merged away or changed since the editor opened). `isKnown` toggles use the compare-and-set
`setKnownIf`. Keep them disjoint — a re-scan must never clobber what the user typed. Tags are a
normalised comma-separated column; always go through `DeviceTags` and `KnownDeviceSearch`.
The disjointness invariant is pinned against the real SQL by `KnownDeviceDaoTest`.

## Data Flow

```
Feature Screen
  └─ ViewModel (StateFlow<UiState>)
       ├─ engine/* (network ops, parsers)
       └─ *HistoryDao (Room, via Hilt)
            └─ NetLensDatabase (singleton)
```

## Other Storage

- `EncryptedSharedPreferences` — billing Pro status cache (`netlens_billing`, gplay flavor)
- `DataStore` (`user_preferences`) via `UserPreferencesRepository` — favorite/recent tool routes, IPinfo consent, posture score snapshot, latency-monitor settings (host / threshold / enabled), AbuseIPDB API key, background-watch skipped-by-VPN flag
- `DataStore` (`user_preferences`) via `SavedPingTargetRepository`, `SavedDnsQueryRepository`, `SavedTracerouteTargetRepository` and `SavedTlsTargetRepository` — named diagnostic configurations, independent of Room history
- `DataStore` (widget) — Glance widget configuration

**Identity schema (v19):** `known_devices.macAddress` is no longer unique (one device can own many
MACs); `MIGRATION_18_19` backfills one `device_identifiers` row per stored MAC (kind from the U/L
bit, `INSERT OR IGNORE` so differently spelled duplicates collapse onto the lowest device id) and
adds `typeConfidence`/`osConfidence`. It never writes user-authored columns.
