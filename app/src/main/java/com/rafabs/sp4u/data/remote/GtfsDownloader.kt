package com.rafabs.sp4u.data.remote

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object GtfsDownloader {

    private const val BASE_URL = "https://media.githubusercontent.com/media/Rafabs/SP-4-u-Web/5e2717ff255886a06d5a5faf50474b90e4f8eba9/public/gtfs-sptrans"

    val urls = mapOf(
        "routes" to "$BASE_URL/routes.txt",
        "stops"  to "$BASE_URL/stops.txt",
        "shapes" to "$BASE_URL/shapes.txt",
        "trips"  to "$BASE_URL/trips.txt",
    )

    suspend fun download(context: Context, key: String, onProgress: (String) -> Unit): File? {
        return withContext(Dispatchers.IO) {
            try {
                val urlString = urls[key] ?: return@withContext null
                val file = File(context.cacheDir, "$key.txt")
                onProgress("Baixando $key.txt...")

                val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 30000
                    instanceFollowRedirects = true
                    requestMethod = "GET"
                }

                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    Log.e("GTFS", "Download failed: key=$key status=${connection.responseCode} url=$urlString")
                    return@withContext null
                }

                connection.inputStream.use { input ->
                    file.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }

                // O endpoint raw pode retornar um ponteiro Git LFS em vez do arquivo.
                val isLfsPointer = file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.firstOrNull()?.startsWith("version https://git-lfs.github.com/spec/v1") == true
                }
                if (isLfsPointer) {
                    Log.e("GTFS", "LFS pointer received: key=$key url=$urlString")
                    file.delete()
                    return@withContext null
                }

                Log.d("GTFS", "Downloaded: key=$key bytes=${file.length()}")
                file
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }
}