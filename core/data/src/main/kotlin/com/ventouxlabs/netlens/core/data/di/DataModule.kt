package com.ventouxlabs.netlens.core.data.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import com.ventouxlabs.netlens.core.data.NetLensDatabase
import com.ventouxlabs.netlens.core.data.dao.DnsHistoryDao
import com.ventouxlabs.netlens.core.data.RoomTransactionRunner
import com.ventouxlabs.netlens.core.data.TransactionRunner
import com.ventouxlabs.netlens.core.data.dao.NetworkKeyAliasDao
import com.ventouxlabs.netlens.core.data.dao.DeviceSightingDao
import com.ventouxlabs.netlens.core.data.dao.DeviceObservationDao
import com.ventouxlabs.netlens.core.data.dao.DeviceMergeDecisionDao
import com.ventouxlabs.netlens.core.data.dao.DeviceIdentifierDao
import com.ventouxlabs.netlens.core.data.dao.DeviceIdentityDao
import com.ventouxlabs.netlens.core.data.dao.EndpointDao
import com.ventouxlabs.netlens.core.data.dao.KnownDeviceDao
import com.ventouxlabs.netlens.core.data.dao.IpInfoHistoryDao
import com.ventouxlabs.netlens.core.data.dao.LanScanHistoryDao
import com.ventouxlabs.netlens.core.data.dao.LanScanInventoryDao
import com.ventouxlabs.netlens.core.data.dao.NetworkEventDao
import com.ventouxlabs.netlens.core.data.dao.PingHistoryDao
import com.ventouxlabs.netlens.core.data.dao.PortScanHistoryDao
import com.ventouxlabs.netlens.core.data.dao.WhoisHistoryDao
import com.ventouxlabs.netlens.core.data.dao.WolTargetDao
import com.ventouxlabs.netlens.core.data.dao.TracerouteHistoryDao
import com.ventouxlabs.netlens.core.data.dao.TlsHistoryDao
import com.ventouxlabs.netlens.core.data.dao.HttpTesterHistoryDao
import com.ventouxlabs.netlens.core.data.dao.MdnsHistoryDao
import com.ventouxlabs.netlens.core.data.dao.LanThroughputHistoryDao
import com.ventouxlabs.netlens.core.data.dao.SpeedTestHistoryDao
import com.ventouxlabs.netlens.core.data.dao.WatchedNetworkDao
import com.ventouxlabs.netlens.core.data.dao.WifiSurveyDao
import com.ventouxlabs.netlens.core.data.dao.WolHistoryDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    internal val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_network_events_timestamp` ON `network_events` (`timestamp`)",
            )
        }
    }

    internal val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE history_ping ADD COLUMN mode TEXT NOT NULL DEFAULT 'FIXED'")
        }
    }

    internal val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("""CREATE TABLE IF NOT EXISTS `history_traceroute` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `host` TEXT NOT NULL, `hopCount` INTEGER NOT NULL, `hopsJson` TEXT NOT NULL)""")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_history_traceroute_timestamp` ON `history_traceroute` (`timestamp`)")

            db.execSQL("""CREATE TABLE IF NOT EXISTS `history_tls` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `host` TEXT NOT NULL, `port` INTEGER NOT NULL, `issuer` TEXT NOT NULL, `subject` TEXT NOT NULL, `expiresAt` TEXT NOT NULL, `protocol` TEXT NOT NULL, `isValid` INTEGER NOT NULL)""")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_history_tls_timestamp` ON `history_tls` (`timestamp`)")

            db.execSQL("""CREATE TABLE IF NOT EXISTS `history_http` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `url` TEXT NOT NULL, `method` TEXT NOT NULL, `statusCode` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, `responseSize` INTEGER NOT NULL)""")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_history_http_timestamp` ON `history_http` (`timestamp`)")

            db.execSQL("""CREATE TABLE IF NOT EXISTS `history_mdns` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `serviceCount` INTEGER NOT NULL, `servicesJson` TEXT NOT NULL)""")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_history_mdns_timestamp` ON `history_mdns` (`timestamp`)")

            db.execSQL("""CREATE TABLE IF NOT EXISTS `history_wol` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `mac` TEXT NOT NULL, `label` TEXT, `broadcastIp` TEXT NOT NULL)""")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_history_wol_timestamp` ON `history_wol` (`timestamp`)")
        }
    }

    internal val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("""CREATE TABLE IF NOT EXISTS `history_ping` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `host` TEXT NOT NULL, `sentCount` INTEGER NOT NULL, `receivedCount` INTEGER NOT NULL, `minMs` REAL NOT NULL, `avgMs` REAL NOT NULL, `maxMs` REAL NOT NULL)""")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_history_ping_timestamp` ON `history_ping` (`timestamp`)")

            db.execSQL("""CREATE TABLE IF NOT EXISTS `history_lanscan` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `ssid` TEXT, `subnet` TEXT, `deviceCount` INTEGER NOT NULL, `devicesJson` TEXT NOT NULL)""")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_history_lanscan_timestamp` ON `history_lanscan` (`timestamp`)")

            db.execSQL("""CREATE TABLE IF NOT EXISTS `history_portscan` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `host` TEXT NOT NULL, `openPorts` TEXT NOT NULL, `totalScanned` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL)""")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_history_portscan_timestamp` ON `history_portscan` (`timestamp`)")

            db.execSQL("""CREATE TABLE IF NOT EXISTS `history_dns` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `query` TEXT NOT NULL, `recordType` TEXT NOT NULL, `resultsJson` TEXT NOT NULL)""")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_history_dns_timestamp` ON `history_dns` (`timestamp`)")

            db.execSQL("""CREATE TABLE IF NOT EXISTS `history_whois` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `query` TEXT NOT NULL, `rawResponse` TEXT NOT NULL)""")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_history_whois_timestamp` ON `history_whois` (`timestamp`)")

            db.execSQL("""CREATE TABLE IF NOT EXISTS `history_ipinfo` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `ip` TEXT NOT NULL, `isp` TEXT, `org` TEXT, `countryCode` TEXT, `city` TEXT, `isVpn` INTEGER NOT NULL)""")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_history_ipinfo_timestamp` ON `history_ipinfo` (`timestamp`)")
        }
    }

    internal val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("""CREATE TABLE IF NOT EXISTS `history_speedtest` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `downloadMbps` REAL NOT NULL, `uploadMbps` REAL NOT NULL, `latencyMs` INTEGER NOT NULL, `serverName` TEXT NOT NULL)""")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_history_speedtest_timestamp` ON `history_speedtest` (`timestamp`)")
        }
    }

    internal val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS `known_devices` (`macAddress` TEXT NOT NULL, `hostname` TEXT, `ip` TEXT NOT NULL, `vendor` TEXT, `firstSeen` INTEGER NOT NULL, `lastSeen` INTEGER NOT NULL, `isKnown` INTEGER NOT NULL DEFAULT 0, `deviceType` TEXT, `osGuess` TEXT, PRIMARY KEY(`macAddress`))""",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_known_devices_lastSeen` ON `known_devices` (`lastSeen`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_known_devices_isKnown` ON `known_devices` (`isKnown`)")
        }
    }

    internal val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE monitored_endpoints ADD COLUMN latencyThresholdMs INTEGER NOT NULL DEFAULT 1000",
            )
        }
    }

    // known_devices was keyed by macAddress, so any device the ARP-table
    // enrichment couldn't resolve a MAC for (common for mDNS/SSDP-only
    // devices, or devices absent from /proc/net/arp) was silently dropped
    // and never persisted to inventory. Switches identity to an autoGenerate
    // id with macAddress nullable, falling back to IP-based matching.
    internal val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS `known_devices_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `macAddress` TEXT, `hostname` TEXT, `ip` TEXT NOT NULL, `vendor` TEXT, `firstSeen` INTEGER NOT NULL, `lastSeen` INTEGER NOT NULL, `isKnown` INTEGER NOT NULL DEFAULT 0, `deviceType` TEXT, `osGuess` TEXT)""",
            )
            db.execSQL(
                """INSERT INTO `known_devices_new` (macAddress, hostname, ip, vendor, firstSeen, lastSeen, isKnown, deviceType, osGuess)
                    SELECT macAddress, hostname, ip, vendor, firstSeen, lastSeen, isKnown, deviceType, osGuess FROM `known_devices`""",
            )
            db.execSQL("DROP TABLE `known_devices`")
            db.execSQL("ALTER TABLE `known_devices_new` RENAME TO `known_devices`")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_known_devices_lastSeen` ON `known_devices` (`lastSeen`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_known_devices_isKnown` ON `known_devices` (`isKnown`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_known_devices_macAddress` ON `known_devices` (`macAddress`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_known_devices_ip` ON `known_devices` (`ip`)")
        }
    }

    // v13: custom device names + watched-network identity (gateway MAC).
    // Additive only — new columns are nullable, new table is independent.
    internal val MIGRATION_12_13 = object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE known_devices ADD COLUMN customName TEXT")
            db.execSQL("ALTER TABLE known_devices ADD COLUMN networkId INTEGER")
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS `watched_networks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `displayName` TEXT, `gatewayMac` TEXT NOT NULL, `subnet` TEXT NOT NULL, `watchEnabled` INTEGER NOT NULL DEFAULT 1, `addedAt` INTEGER NOT NULL)""",
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_watched_networks_gatewayMac` ON `watched_networks` (`gatewayMac`)")
        }
    }

    // Latency methodology changed in v14: old rows timed a full HTTPS HEAD, new rows time a raw
    // TCP connect. The DEFAULT tags every pre-existing row as LEGACY_HTTP; Room writes the explicit
    // TCP_CONNECT value on all inserts after this migration.
    internal val MIGRATION_13_14 = object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE history_speedtest ADD COLUMN latencyMethod TEXT NOT NULL DEFAULT 'LEGACY_HTTP'")
        }
    }

    // v15: user-authored device details (tags/notes/location) + Wi-Fi survey storage.
    // Additive only — the new known_devices columns are nullable so existing rows keep their
    // scan-derived values untouched, and the two survey tables are independent of everything else.
    internal val MIGRATION_14_15 = object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE known_devices ADD COLUMN tags TEXT")
            db.execSQL("ALTER TABLE known_devices ADD COLUMN notes TEXT")
            db.execSQL("ALTER TABLE known_devices ADD COLUMN location TEXT")

            db.execSQL(
                """CREATE TABLE IF NOT EXISTS `wifi_survey_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `ssid` TEXT, `startedAt` INTEGER NOT NULL, `endedAt` INTEGER)""",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_wifi_survey_sessions_startedAt` ON `wifi_survey_sessions` (`startedAt`)")

            db.execSQL(
                """CREATE TABLE IF NOT EXISTS `wifi_survey_points` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `label` TEXT NOT NULL, `capturedAt` INTEGER NOT NULL, `avgRssi` INTEGER NOT NULL, `minRssi` INTEGER NOT NULL, `maxRssi` INTEGER NOT NULL, `sampleCount` INTEGER NOT NULL, `bssid` TEXT, `frequency` INTEGER NOT NULL, `channel` INTEGER NOT NULL, `linkSpeedMbps` INTEGER NOT NULL, FOREIGN KEY(`sessionId`) REFERENCES `wifi_survey_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_wifi_survey_points_sessionId` ON `wifi_survey_points` (`sessionId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_wifi_survey_points_capturedAt` ON `wifi_survey_points` (`capturedAt`)")
        }
    }

    // v16: LAN scan history becomes a complete, exportable event record. Saved inventories are
    // independent snapshots so future scans can never alter an inventory the user preserved.
    internal val MIGRATION_15_16 = object : Migration(15, 16) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE history_lanscan ADD COLUMN latitude REAL")
            db.execSQL("ALTER TABLE history_lanscan ADD COLUMN longitude REAL")
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS `lan_scan_inventories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `sourceEventId` INTEGER NOT NULL, `capturedAt` INTEGER NOT NULL, `subnet` TEXT, `deviceCount` INTEGER NOT NULL, `devicesJson` TEXT NOT NULL, `latitude` REAL, `longitude` REAL)""",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_lan_scan_inventories_createdAt` ON `lan_scan_inventories` (`createdAt`)")
        }
    }

    // v17: confidence-scored device fingerprinting. Additive only — both columns nullable,
    // existing rows show no confidence/evidence until their next scan re-persists them.
    internal val MIGRATION_16_17 = object : Migration(16, 17) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE known_devices ADD COLUMN fingerprintConfidence INTEGER")
            db.execSQL("ALTER TABLE known_devices ADD COLUMN fingerprintEvidence TEXT")
        }
    }

    // v18: SSDP-reported model (scan-derived) plus user overrides for type/OS/model. Additive
    // only — all four nullable; overrides are written solely by updateUserDetails.
    internal val MIGRATION_17_18 = object : Migration(17, 18) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE known_devices ADD COLUMN model TEXT")
            db.execSQL("ALTER TABLE known_devices ADD COLUMN deviceTypeOverride TEXT")
            db.execSQL("ALTER TABLE known_devices ADD COLUMN osOverride TEXT")
            db.execSQL("ALTER TABLE known_devices ADD COLUMN modelOverride TEXT")
        }
    }

    // v19: device identity. known_devices.macAddress stops being unique (one device can own many
    // MACs); five new tables hold identifiers, observations, sightings, merge decisions and network
    // key aliases. Backfills each stored MAC as an identifier. Never touches user-authored columns.
    // `model`/*Override already exist from 17->18 and must not be re-added.
    internal val MIGRATION_18_19 = object : Migration(18, 19) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE known_devices ADD COLUMN typeConfidence INTEGER")
            db.execSQL("ALTER TABLE known_devices ADD COLUMN osConfidence INTEGER")
            db.execSQL("DROP INDEX IF EXISTS index_known_devices_macAddress")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_known_devices_macAddress ON known_devices(macAddress)")
            IDENTITY_TABLE_SQL.forEach(db::execSQL)
            db.execSQL(BACKFILL_MAC_IDENTIFIERS_SQL)
        }
    }

    // v20: the write-only merge_log audit table (one row per merge, see MergeLogEntity). No foreign
    // keys and no defaults; the SQL is copied verbatim from schemas/.../20.json. Touches no other table.
    internal val MIGRATION_19_20 = object : Migration(19, 20) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `merge_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`mergedAt` INTEGER NOT NULL, `survivorId` INTEGER NOT NULL, `loserId` INTEGER NOT NULL, " +
                    "`kind` TEXT NOT NULL, `survivorIsKnownBefore` INTEGER NOT NULL, `decisionScore` INTEGER, " +
                    "`decisionReasons` TEXT, `snapshotVersion` INTEGER NOT NULL, `loserRowJson` TEXT NOT NULL, " +
                    "`loserIdentifiersJson` TEXT NOT NULL, `loserSightingsJson` TEXT NOT NULL, " +
                    "`survivorUserFieldsBeforeJson` TEXT NOT NULL)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_merge_log_mergedAt` ON `merge_log` (`mergedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_merge_log_survivorId` ON `merge_log` (`survivorId`)")
        }
    }

    // v21: what a saved scan knew about its network and whether it was whole, for comparing
    // snapshots later. Nullable and never backfilled.
    internal val MIGRATION_20_21 = object : Migration(20, 21) {
        override fun migrate(db: SupportSQLiteDatabase) {
            for (table in listOf("history_lanscan", "lan_scan_inventories")) {
                db.execSQL("ALTER TABLE $table ADD COLUMN networkKey TEXT")
                db.execSQL("ALTER TABLE $table ADD COLUMN networkLabel TEXT")
                db.execSQL("ALTER TABLE $table ADD COLUMN complete INTEGER")
            }
        }
    }

    internal val MIGRATION_21_22 = object : Migration(21, 22) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS device_alerts (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, deviceId INTEGER NOT NULL, " +
                    "occurredAt INTEGER NOT NULL, kind TEXT NOT NULL, name TEXT NOT NULL, ip TEXT NOT NULL, vendor TEXT)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_device_alerts_deviceId ON device_alerts (deviceId)")
        }
    }

    internal val MIGRATION_22_23 = object : Migration(22, 23) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `history_lan_throughput` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, " +
                    "`host` TEXT NOT NULL, `port` INTEGER NOT NULL, `direction` TEXT NOT NULL, " +
                    "`requestedSeconds` INTEGER NOT NULL, `measuredSeconds` REAL NOT NULL, " +
                    "`bytes` INTEGER NOT NULL, `megabitsPerSecond` REAL NOT NULL)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_history_lan_throughput_timestamp` ON `history_lan_throughput` (`timestamp`)")
        }
    }

    // v24: a watched network is recognised by a key text (`gw-mac:` or `gw-id:`), no longer only by a
    // gateway MAC, so a phone that cannot read ARP can watch a network too. Rebuilds the table; ids,
    // names, subnets, switches and dates are kept (known_devices.networkId points at the id).
    // A MAC becomes the key `NetworkKey.gatewayMac` writes: separators [:.-] removed, lower case, 12 hex
    // digits, not all-zero or all-one. A row whose MAC is none of that gets `invalid:<id>`, which no
    // network matches but which the user can still see and remove. Rows that spell one MAC two ways keep
    // the oldest and drop the rest, because the new unique index would otherwise stop the app opening.
    internal val MIGRATION_23_24 = object : Migration(23, 24) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `watched_networks_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`displayName` TEXT, `identityKey` TEXT NOT NULL, `subnet` TEXT NOT NULL, " +
                    "`watchEnabled` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL)",
            )
            // Before the copy, so that OR IGNORE has the unique index to skip a later duplicate against; the
            // index keeps its name through the rename below.
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_watched_networks_identityKey` ON `watched_networks_new` (`identityKey`)")
            db.execSQL(
                "INSERT OR IGNORE INTO `watched_networks_new` (`id`, `displayName`, `identityKey`, `subnet`, `watchEnabled`, `addedAt`) " +
                    "SELECT `id`, `displayName`, " +
                    "CASE WHEN length(`bare`) = 12 AND `bare` NOT GLOB '*[^0-9a-f]*' " +
                    "AND `bare` NOT IN ('000000000000', 'ffffffffffff') " +
                    "THEN 'gw-mac:' || `bare` ELSE 'invalid:' || `id` END, " +
                    "`subnet`, `watchEnabled`, `addedAt` FROM (" +
                    "SELECT *, lower(replace(replace(replace(trim(`gatewayMac`, ' '), ':', ''), '.', ''), '-', '')) AS `bare` " +
                    "FROM `watched_networks` ORDER BY `id`)",
            )
            db.execSQL("DROP TABLE `watched_networks`")
            db.execSQL("ALTER TABLE `watched_networks_new` RENAME TO `watched_networks`")
        }
    }

    private val IDENTITY_TABLE_SQL = listOf(
        "CREATE TABLE IF NOT EXISTS device_identifiers (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "deviceId INTEGER NOT NULL, kind TEXT NOT NULL, value TEXT NOT NULL, scopeKey TEXT NOT NULL, " +
            "source TEXT NOT NULL, proven INTEGER NOT NULL DEFAULT 0, " +
            "firstSeen INTEGER NOT NULL, lastSeen INTEGER NOT NULL, " +
            "FOREIGN KEY(deviceId) REFERENCES known_devices(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        "CREATE UNIQUE INDEX IF NOT EXISTS index_device_identifiers_kind_value_scopeKey " +
            "ON device_identifiers(kind, value, scopeKey)",
        "CREATE INDEX IF NOT EXISTS index_device_identifiers_deviceId ON device_identifiers(deviceId)",
        "CREATE TABLE IF NOT EXISTS device_observations (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "deviceId INTEGER NOT NULL, source TEXT NOT NULL, field TEXT NOT NULL, value TEXT NOT NULL, " +
            "weight INTEGER NOT NULL, detail TEXT, lastSeen INTEGER NOT NULL, " +
            "FOREIGN KEY(deviceId) REFERENCES known_devices(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        "CREATE UNIQUE INDEX IF NOT EXISTS index_device_observations_dedupe " +
            "ON device_observations(deviceId, source, field, value)",
        "CREATE TABLE IF NOT EXISTS device_sightings (" +
            "deviceId INTEGER NOT NULL, networkKey TEXT NOT NULL, networkLabel TEXT, lastIp TEXT NOT NULL, " +
            "firstSeen INTEGER NOT NULL, lastSeen INTEGER NOT NULL, PRIMARY KEY(deviceId, networkKey), " +
            "FOREIGN KEY(deviceId) REFERENCES known_devices(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        "CREATE TABLE IF NOT EXISTS device_merge_decisions (" +
            "deviceIdLow INTEGER NOT NULL, deviceIdHigh INTEGER NOT NULL, decision TEXT NOT NULL, " +
            "score INTEGER, reasons TEXT, decidedAt INTEGER NOT NULL, PRIMARY KEY(deviceIdLow, deviceIdHigh), " +
            "FOREIGN KEY(deviceIdLow) REFERENCES known_devices(id) ON UPDATE NO ACTION ON DELETE CASCADE, " +
            "FOREIGN KEY(deviceIdHigh) REFERENCES known_devices(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        "CREATE INDEX IF NOT EXISTS index_device_merge_decisions_deviceIdHigh " +
            "ON device_merge_decisions(deviceIdHigh)",
        "CREATE INDEX IF NOT EXISTS index_device_merge_decisions_decision_score " +
            "ON device_merge_decisions(decision, score)",
        "CREATE TABLE IF NOT EXISTS network_key_aliases (" +
            "aliasKey TEXT PRIMARY KEY NOT NULL, canonicalKey TEXT NOT NULL, firstSeen INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS index_network_key_aliases_canonicalKey ON network_key_aliases(canonicalKey)",
    )

    // Stored MACs are normally uppercase and colon-separated, but the v17 unique index is
    // case-sensitive, so lowercase and dash spellings can exist. Only values that normalise to
    // exactly 12 hex digits become identifiers (empty / '---' / junk are skipped; the parent row is
    // untouched). Classify on the normalised value's U/L nibble so spellings of one MAC collapse to
    // one identifier via INSERT OR IGNORE; ORDER BY id makes the lowest-id device the owner. Legacy
    // rows have no reliable network key, so scopeKey is ''.
    private const val BACKFILL_MAC_IDENTIFIERS_SQL =
        "INSERT OR IGNORE INTO device_identifiers(deviceId, kind, value, scopeKey, source, proven, firstSeen, lastSeen) " +
            "SELECT id, " +
            "CASE WHEN upper(substr(n, 2, 1)) IN ('2','3','6','7','A','B','E','F') " +
            "THEN 'MAC_LOCAL' ELSE 'MAC_UNIVERSAL' END, " +
            "lower(n), '', 'ARP', 0, firstSeen, lastSeen FROM (" +
            "SELECT id, firstSeen, lastSeen, replace(replace(macAddress, ':', ''), '-', '') AS n " +
            "FROM known_devices WHERE macAddress IS NOT NULL) " +
            "WHERE length(n) = 12 AND n NOT GLOB '*[^0-9A-Fa-f]*' ORDER BY id"

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): NetLensDatabase =
        Room.databaseBuilder(
            context,
            NetLensDatabase::class.java,
            "netlens.db",
        )
            .addMigrations(
                MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
                MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13,
                MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17,
                MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20,
                MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24,
            )
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()

    @Provides
    fun provideWolTargetDao(database: NetLensDatabase): WolTargetDao =
        database.wolTargetDao()

    @Provides
    fun provideNetworkEventDao(database: NetLensDatabase): NetworkEventDao =
        database.networkEventDao()

    @Provides
    fun provideEndpointDao(database: NetLensDatabase): EndpointDao =
        database.endpointDao()

    @Provides
    fun providePingHistoryDao(database: NetLensDatabase): PingHistoryDao =
        database.pingHistoryDao()

    @Provides
    fun provideLanScanHistoryDao(database: NetLensDatabase): LanScanHistoryDao =
        database.lanScanHistoryDao()

    @Provides
    fun provideLanScanInventoryDao(database: NetLensDatabase): LanScanInventoryDao =
        database.lanScanInventoryDao()

    @Provides
    fun providePortScanHistoryDao(database: NetLensDatabase): PortScanHistoryDao =
        database.portScanHistoryDao()

    @Provides
    fun provideDnsHistoryDao(database: NetLensDatabase): DnsHistoryDao =
        database.dnsHistoryDao()

    @Provides
    fun provideWhoisHistoryDao(database: NetLensDatabase): WhoisHistoryDao =
        database.whoisHistoryDao()

    @Provides
    fun provideIpInfoHistoryDao(database: NetLensDatabase): IpInfoHistoryDao =
        database.ipInfoHistoryDao()

    @Provides
    fun provideTracerouteHistoryDao(database: NetLensDatabase): TracerouteHistoryDao =
        database.tracerouteHistoryDao()

    @Provides
    fun provideTlsHistoryDao(database: NetLensDatabase): TlsHistoryDao =
        database.tlsHistoryDao()

    @Provides
    fun provideHttpTesterHistoryDao(database: NetLensDatabase): HttpTesterHistoryDao =
        database.httpTesterHistoryDao()

    @Provides
    fun provideMdnsHistoryDao(database: NetLensDatabase): MdnsHistoryDao =
        database.mdnsHistoryDao()

    @Provides
    fun provideWolHistoryDao(database: NetLensDatabase): WolHistoryDao =
        database.wolHistoryDao()

    @Provides
    fun provideSpeedTestHistoryDao(database: NetLensDatabase): SpeedTestHistoryDao =
        database.speedTestHistoryDao()

    @Provides
    fun provideLanThroughputHistoryDao(database: NetLensDatabase): LanThroughputHistoryDao =
        database.lanThroughputHistoryDao()

    @Provides
    fun provideKnownDeviceDao(database: NetLensDatabase): KnownDeviceDao =
        database.knownDeviceDao()

    @Provides
    fun provideWatchedNetworkDao(database: NetLensDatabase): WatchedNetworkDao =
        database.watchedNetworkDao()

    @Provides
    fun provideWifiSurveyDao(database: NetLensDatabase): WifiSurveyDao =
        database.wifiSurveyDao()

    @Provides
    fun provideDeviceIdentifierDao(database: NetLensDatabase): DeviceIdentifierDao =
        database.deviceIdentifierDao()

    @Provides
    fun provideDeviceObservationDao(database: NetLensDatabase): DeviceObservationDao =
        database.deviceObservationDao()

    @Provides
    fun provideDeviceSightingDao(database: NetLensDatabase): DeviceSightingDao =
        database.deviceSightingDao()

    @Provides
    fun provideDeviceMergeDecisionDao(database: NetLensDatabase): DeviceMergeDecisionDao =
        database.deviceMergeDecisionDao()

    @Provides
    fun provideNetworkKeyAliasDao(database: NetLensDatabase): NetworkKeyAliasDao =
        database.networkKeyAliasDao()

    @Provides
    fun provideDeviceIdentityDao(database: NetLensDatabase): DeviceIdentityDao =
        database.deviceIdentityDao()

    @Provides
    fun provideTransactionRunner(database: NetLensDatabase): TransactionRunner =
        RoomTransactionRunner(database)
}
