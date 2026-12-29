package com.gbz.pocketscan

import android.app.Application
import android.util.Log
import com.gbz.pocketscan.data.local.AppDatabase
import com.gbz.pocketscan.data.repository.BackupManager
import com.gbz.pocketscan.data.repository.DocumentRepository
import com.gbz.pocketscan.data.repository.PreferencesRepository
import com.gbz.pocketscan.data.repository.StorageManager
import com.gbz.pocketscan.domain.export.PdfExporter
import com.gbz.pocketscan.domain.export.ShareHelper
import com.gbz.pocketscan.domain.ml.OcrProcessor
import com.gbz.pocketscan.domain.ml.SubjectCutoutProcessor
import com.gbz.pocketscan.domain.security.VaultAuthManager
import com.gbz.pocketscan.domain.security.VaultSession
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Manual dependency container (no DI framework needed for an app of this size). */
class AppContainer(app: Application) {
    val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, t -> Log.e("PocketScan", "Unhandled background error", t) }
    )
    val database = AppDatabase.create(app)
    val storage = StorageManager(app)
    val preferences = PreferencesRepository(app)
    val ocr = OcrProcessor()
    val repository = DocumentRepository(database, storage, ocr, preferences, appScope)
    val backup = BackupManager(app, database, storage)
    val pdfExporter = PdfExporter()
    val vaultSession = VaultSession()
    val vaultAuth = VaultAuthManager(app, preferences)
    val shareHelper = ShareHelper(app, vaultSession)
    val cutout = SubjectCutoutProcessor(app)
}

class PocketScanApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.appScope.launch(Dispatchers.IO) {
            try {
                container.repository.initialize()
            } catch (e: Exception) {
                Log.e("PocketScan", "Initialisation failed", e)
            }
        }
    }
}
