package com.karina.calles

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.Executors

/** SQLite local con operaciones de lectura y escritura en un hilo de trabajo. */
class ReportDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION,
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE $TABLE_REPORTS (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                type TEXT NOT NULL,
                description TEXT NOT NULL,
                latitude REAL NOT NULL,
                longitude REAL NOT NULL,
                photo_path TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                sync_id TEXT NOT NULL UNIQUE,
                is_synced INTEGER NOT NULL DEFAULT 0
            )""".trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE_REPORTS ADD COLUMN sync_id TEXT")
            db.execSQL("ALTER TABLE $TABLE_REPORTS ADD COLUMN is_synced INTEGER NOT NULL DEFAULT 0")
            db.query(TABLE_REPORTS, arrayOf("id"), null, null, null, null, null).use { cursor ->
                while (cursor.moveToNext()) {
                    val values = ContentValues().apply {
                        put("sync_id", UUID.randomUUID().toString())
                    }
                    db.update(
                        TABLE_REPORTS,
                        values,
                        "id = ?",
                        arrayOf(cursor.getLong(cursor.getColumnIndexOrThrow("id")).toString()),
                    )
                }
            }
            db.execSQL("CREATE UNIQUE INDEX reports_sync_id_index ON $TABLE_REPORTS(sync_id)")
        }
    }

    fun insert(report: Report): Long = writableDatabase.insertOrThrow(
        TABLE_REPORTS,
        null,
        report.toContentValues(),
    )

    fun allReports(): List<Report> = readReports(null, null)

    fun pendingReports(): List<Report> = readReports("is_synced = 0", null)

    fun markSynced(syncId: String) {
        writableDatabase.update(
            TABLE_REPORTS,
            ContentValues().apply { put("is_synced", 1) },
            "sync_id = ?",
            arrayOf(syncId),
        )
    }

    /** Actualiza los campos públicos de un reporte remoto y conserva la foto local si existe. */
    fun mergeRemote(report: Report) {
        val values = report.toContentValues().apply { put("is_synced", 1) }
        val updated = writableDatabase.update(
            TABLE_REPORTS,
            ContentValues(values).apply { remove("photo_path") },
            "sync_id = ?",
            arrayOf(report.syncId),
        )
        if (updated == 0) writableDatabase.insertOrThrow(TABLE_REPORTS, null, values)
    }

    private fun readReports(selection: String?, selectionArgs: Array<String>?): List<Report> {
        val reports = mutableListOf<Report>()
        readableDatabase.query(
            TABLE_REPORTS,
            null,
            selection,
            selectionArgs,
            null,
            null,
            "created_at DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                reports += Report(
                    id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                    type = cursor.getString(cursor.getColumnIndexOrThrow("type")),
                    description = cursor.getString(cursor.getColumnIndexOrThrow("description")),
                    latitude = cursor.getDouble(cursor.getColumnIndexOrThrow("latitude")),
                    longitude = cursor.getDouble(cursor.getColumnIndexOrThrow("longitude")),
                    photoPath = cursor.getString(cursor.getColumnIndexOrThrow("photo_path")),
                    createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at")),
                    syncId = cursor.getString(cursor.getColumnIndexOrThrow("sync_id")),
                    isSynced = cursor.getInt(cursor.getColumnIndexOrThrow("is_synced")) == 1,
                )
            }
        }
        return reports
    }

    private fun Report.toContentValues(): ContentValues = ContentValues().apply {
        put("type", type)
        put("description", description)
        put("latitude", latitude)
        put("longitude", longitude)
        put("photo_path", photoPath)
        put("created_at", createdAt)
        put("sync_id", syncId)
        put("is_synced", if (isSynced) 1 else 0)
    }

    companion object {
        private const val DATABASE_NAME = "calle_clara.db"
        private const val DATABASE_VERSION = 2
        private const val TABLE_REPORTS = "reports"
    }
}

class ReportRepository(context: Context) {
    private val appContext = context.applicationContext
    private val database = ReportDatabase(appContext)
    private val cloud = SupabaseReportsApi(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY)
    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "reportes-db-y-sync").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Publica primero la caché local para que la interfaz abra sin esperar a la red. */
    fun load(onLoaded: (List<Report>) -> Unit) {
        worker.execute {
            val localReports = database.allReports()
            mainHandler.post { onLoaded(localReports) }
            if (cloud.isConfigured) {
                syncWithCloud()
                val latestReports = database.allReports()
                mainHandler.post { onLoaded(latestReports) }
            }
        }
    }

    fun save(
        type: String,
        description: String,
        latitude: Double,
        longitude: Double,
        photo: Bitmap,
        onSaved: (List<Report>?, String?) -> Unit,
    ) {
        worker.execute {
            try {
                val photosDirectory = File(appContext.filesDir, "evidencias").apply { mkdirs() }
                val photoFile = File(photosDirectory, "reporte_${System.currentTimeMillis()}.jpg")
                FileOutputStream(photoFile).use { output ->
                    check(photo.compress(Bitmap.CompressFormat.JPEG, 88, output)) {
                        "No se pudo guardar la fotografía."
                    }
                }

                database.insert(
                    Report(
                        type = type,
                        description = description,
                        latitude = latitude,
                        longitude = longitude,
                        photoPath = photoFile.absolutePath,
                    ),
                )

                val warning = if (cloud.isConfigured) {
                    val syncError = syncWithCloud()
                    if (syncError == null) null else
                        "Guardado en este teléfono; Supabase no sincronizó: ${syncError.take(180)}"
                } else {
                    "Reporte guardado en este teléfono. Configura Supabase para compartirlo en línea."
                }
                val reports = database.allReports()
                mainHandler.post { onSaved(reports, warning) }
            } catch (error: Exception) {
                mainHandler.post {
                    onSaved(null, error.message ?: "No se pudo guardar el reporte.")
                }
            }
        }
    }

    /** Devuelve el primer error; lo local queda pendiente para reintentar. */
    private fun syncWithCloud(): String? {
        var firstError: String? = null
        database.pendingReports().forEach { report ->
            try {
                cloud.insert(report)
                database.markSynced(report.syncId)
            } catch (error: Exception) {
                if (firstError == null) firstError = error.message ?: "Error al enviar un reporte."
            }
        }

        try {
            cloud.fetchReports().forEach(database::mergeRemote)
        } catch (error: Exception) {
            if (firstError == null) firstError = error.message ?: "Error al descargar reportes."
        }
        return firstError
    }

    fun close() {
        worker.shutdown()
        database.close()
    }
}
