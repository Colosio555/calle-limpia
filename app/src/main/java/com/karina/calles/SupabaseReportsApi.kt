package com.karina.calles

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.concurrent.TimeUnit

/** Acceso mínimo al REST API de Supabase usando solo la clave publicable de la app. */
class SupabaseReportsApi(
    projectUrl: String,
    private val publishableKey: String,
) {
    private val baseUrl = projectUrl.trim().trimEnd('/')
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    val isConfigured: Boolean
        get() = baseUrl.startsWith("https://") && publishableKey.isNotBlank()

    fun insert(report: Report) {
        val json = JSONObject()
            .put("client_id", report.syncId)
            .put("report_type", report.type)
            .put("description", report.description)
            .put("latitude", report.latitude)
            .put("longitude", report.longitude)
            .put("created_at", Instant.ofEpochMilli(report.createdAt).toString())
        val request = requestBuilder()
            .url("$baseUrl/rest/v1/reports")
            .addHeader("Content-Type", JSON_MEDIA_TYPE.toString())
            .addHeader("Prefer", "return=minimal")
            .post(json.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(request).execute().use { response ->
            // Una respuesta perdida después del INSERT puede hacer que se reintente el mismo UUID.
            if (response.code == 409) return
            check(response.isSuccessful) {
                "Supabase rechazó el reporte (HTTP ${response.code}): ${response.body?.string().orEmpty()}"
            }
        }
    }

    fun fetchReports(): List<Report> {
        val request = requestBuilder()
            .url("$baseUrl/rest/v1/reports?select=client_id,report_type,description,latitude,longitude,created_at&order=created_at.desc")
            .get()
            .build()
        return client.newCall(request).execute().use { response ->
            check(response.isSuccessful) {
                "Supabase no pudo cargar los reportes (HTTP ${response.code}): ${response.body?.string().orEmpty()}"
            }
            val rows = JSONArray(response.body?.string().orEmpty())
            buildList(rows.length()) {
                for (index in 0 until rows.length()) {
                    val row = rows.getJSONObject(index)
                    add(
                        Report(
                            type = row.getString("report_type"),
                            description = row.getString("description"),
                            latitude = row.getDouble("latitude"),
                            longitude = row.getDouble("longitude"),
                            photoPath = "",
                            createdAt = Instant.parse(row.getString("created_at")).toEpochMilli(),
                            syncId = row.getString("client_id"),
                            isSynced = true,
                        ),
                    )
                }
            }
        }
    }

    private fun requestBuilder(): Request.Builder = Request.Builder()
        .addHeader("apikey", publishableKey)

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
