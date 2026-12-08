package com.example.di

import android.content.Context
import com.example.data.backup.BackupManager
import com.example.data.cache.CacheManager
import com.example.data.cache.CoverGenerator
import com.example.data.local.db.KedaMangaDatabase
import com.example.data.local.prefs.SettingsRepository
import com.example.data.remote.FtpAndHttpClient
import com.example.data.remote.LanNetworkHelper
import com.example.data.remote.LanraragiClient
import com.example.data.remote.LocalSafScanner
import com.example.data.remote.OpdsClient
import com.example.data.remote.SmbMangaClient
import com.example.data.remote.WebDavClient
import com.example.data.repository.MangaRepository
import com.example.enhancer.ImageEnhancerManager

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    init {
        LanNetworkHelper.init(appContext)
    }

    val database: KedaMangaDatabase by lazy { KedaMangaDatabase.getInstance(appContext) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }
    val cacheManager: CacheManager by lazy { CacheManager(appContext) }
    val coverGenerator: CoverGenerator by lazy { CoverGenerator(appContext, cacheManager) }
    val imageEnhancerManager: ImageEnhancerManager by lazy { ImageEnhancerManager(appContext) }
    val backupManager: BackupManager by lazy { BackupManager(appContext, database, settingsRepository) }

    private val lanraragiClient by lazy { LanraragiClient() }
    private val opdsClient by lazy { OpdsClient() }
    private val webDavClient by lazy { WebDavClient() }
    private val smbClient by lazy { SmbMangaClient() }
    private val ftpAndHttpClient by lazy { FtpAndHttpClient() }
    private val localSafScanner by lazy { LocalSafScanner(appContext, coverGenerator) }

    val mangaRepository: MangaRepository by lazy {
        MangaRepository(
            context = appContext,
            db = database,
            settingsRepository = settingsRepository,
            cacheManager = cacheManager,
            coverGenerator = coverGenerator,
            lanraragiClient = lanraragiClient,
            opdsClient = opdsClient,
            webDavClient = webDavClient,
            smbClient = smbClient,
            ftpAndHttpClient = ftpAndHttpClient,
            localSafScanner = localSafScanner
        )
    }

    companion object {
        @Volatile
        private var INSTANCE: AppContainer? = null

        fun get(context: Context): AppContainer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppContainer(context).also { INSTANCE = it }
            }
        }
    }
}
