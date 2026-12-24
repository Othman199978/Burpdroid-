package com.example.di

import android.content.Context
import android.os.Process
import com.example.data.AppPreferences
import com.example.data.BurpDroidDatabase
import com.example.data.BurpDroidRepository
import com.example.engine.CertificateAuthority
import com.example.engine.ConformanceEngine
import com.example.engine.HttpReplayEngine
import com.example.engine.InterceptManager
import com.example.engine.IntruderEngine
import com.example.engine.LocalCollaboratorServer
import com.example.engine.MagiskRootManager
import com.example.engine.MatchReplaceEngine
import com.example.engine.NetworkDiagnosticsBus
import com.example.engine.PluginManager
import com.example.engine.ProxyServer
import java.io.File

/**
 * Manual Dependency Injection container (no Hilt).
 * Strict unidirectional dependency graph: :app <- :engine <- :data <- :common
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val preferences = AppPreferences(appContext)
    val database = BurpDroidDatabase.getInstance(appContext)
    val repository = BurpDroidRepository(database, preferences)

    val diagnosticsBus = NetworkDiagnosticsBus()
    val certificateAuthority = CertificateAuthority(File(appContext.filesDir, "certs"))
    val interceptManager = InterceptManager(
        initialEnabled = false,
        onEnabledChanged = { enabled -> preferences.setInterceptEnabledPersisted(enabled) }
    )
    val matchReplaceEngine = MatchReplaceEngine()
    val pluginManager = PluginManager().apply {
        loadBundledJsPlugins(appContext)
    }
    val conformanceEngine = ConformanceEngine()
    val collaboratorServer = LocalCollaboratorServer()

    val magiskRootManager = MagiskRootManager(
        filesDir = appContext.filesDir,
        preferences = preferences,
        ownUidProvider = { Process.myUid() }
    )

    val proxyServer = ProxyServer(
        certificateAuthority = certificateAuthority,
        repository = repository,
        interceptManager = interceptManager,
        matchReplaceEngine = matchReplaceEngine,
        pluginManager = pluginManager,
        sourceAppResolver = { clientPort ->
            magiskRootManager.resolveSourceAppForPort(appContext, clientPort)
        },
        diagnosticsBus = diagnosticsBus
    )

    val replayEngine = HttpReplayEngine(repository)
    val intruderEngine = IntruderEngine(replayEngine, repository)
    val extensionExportsDir: File = File(appContext.cacheDir, "exports").apply { mkdirs() }
}
