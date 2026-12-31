package com.rafabs.sp4u.data.repository

import android.content.Context
import com.rafabs.sp4u.data.local.AppDatabase
import com.rafabs.sp4u.data.local.entity.Route
import com.rafabs.sp4u.data.local.entity.Shape
import com.rafabs.sp4u.data.local.entity.Stop
import com.rafabs.sp4u.data.remote.GtfsDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import com.rafabs.sp4u.data.local.entity.Trip
import android.util.Log

class GtfsRepository(private val context: Context) {
    private val db = AppDatabase.getDatabase(context)

    private fun parseCsvLine(line: String): List<String> {
        val record = mutableListOf<String>()
        val value = StringBuilder()
        var quoted = false
        var index = 0
        while (index < line.length) {
            val character = line[index]
            when {
                character == '"' -> {
                    if (quoted && index + 1 < line.length && line[index + 1] == '"') {
                        value.append('"')
                        index++
                    } else {
                        quoted = !quoted
                    }
                }
                character == ',' && !quoted -> {
                    record.add(value.toString().trim())
                    value.clear()
                }
                else -> value.append(character)
            }
            index++
        }
        record.add(value.toString().trim())
        return record
    }

    private fun csvRows(file: File): Sequence<Map<String, String>> = sequence {
        val reader = file.bufferedReader()
        try {
            val headerLine = reader.readLine()?.removePrefix("\uFEFF") ?: return@sequence
            val header = parseCsvLine(headerLine)

            var line = reader.readLine()
            while (line != null) {
                if (line.isNotBlank()) {
                    val record = parseCsvLine(line)
                    if (record.size >= header.size) {
                        yield(header.zip(record).toMap())
                    }
                }
                line = reader.readLine()
            }
        } finally {
            reader.close()
        }
    }

    private suspend fun processRoutes(file: File, source: String): Int {
        val batch = mutableListOf<Route>()
        var count = 0
        csvRows(file).forEach { row ->
            try {
                val id = row["route_id"] ?: return@forEach
                batch.add(Route(
                    routeId   = id,
                    shortName = row["route_short_name"] ?: "",
                    longName  = row["route_long_name"] ?: "",
                    color     = "#" + (row["route_color"] ?: "000000"),
                    textColor = "#" + (row["route_text_color"] ?: "FFFFFF"),
                    source    = source
                ))
                if (batch.size >= 500) {
                    db.routeDao().insertAll(batch)
                    count += batch.size
                    batch.clear()
                }
            } catch (e: Exception) { }
        }
        if (batch.isNotEmpty()) {
            db.routeDao().insertAll(batch)
            count += batch.size
        }
        return count
    }

    private suspend fun processStops(file: File, source: String): Int {
        val batch = mutableListOf<Stop>()
        var count = 0
        csvRows(file).forEach { row ->
            try {
                batch.add(Stop(
                    stopId   = row["stop_id"] ?: return@forEach,
                    stopName = row["stop_name"] ?: "",
                    stopLat  = row["stop_lat"]?.toDouble() ?: return@forEach,
                    stopLon  = row["stop_lon"]?.toDouble() ?: return@forEach,
                    source   = source
                ))
                if (batch.size >= 500) {
                    db.stopDao().insertAll(batch)
                    count += batch.size
                    batch.clear()
                }
            } catch (e: Exception) { }
        }
        if (batch.isNotEmpty()) {
            db.stopDao().insertAll(batch)
            count += batch.size
        }
        return count
    }

    private suspend fun processShapes(file: File, source: String): Int {
        val batch = mutableListOf<Shape>()
        var count = 0
        csvRows(file).forEach { row ->
            try {
                batch.add(Shape(
                    shapeId         = row["shape_id"] ?: return@forEach,
                    shapePtLat      = row["shape_pt_lat"]?.toDouble() ?: return@forEach,
                    shapePtLon      = row["shape_pt_lon"]?.toDouble() ?: return@forEach,
                    shapePtSequence = row["shape_pt_sequence"]?.toInt() ?: 0,
                    source          = source
                ))
                if (batch.size >= 1000) {
                    db.shapeDao().insertAll(batch)
                    count += batch.size
                    batch.clear()
                }
            } catch (e: Exception) { }
        }
        if (batch.isNotEmpty()) {
            db.shapeDao().insertAll(batch)
            count += batch.size
        }
        return count
    }

    private suspend fun processTrips(file: File, source: String): Int {
        val batch = mutableListOf<Trip>()
        var count = 0
        csvRows(file).forEach { row ->
            try {
                val tripId  = row["trip_id"]  ?: return@forEach
                val routeId = row["route_id"] ?: return@forEach
                val shapeId = row["shape_id"] ?: return@forEach
                batch.add(Trip(tripId = tripId, routeId = routeId, shapeId = shapeId, source = source, directionId = row["direction_id"]?.toIntOrNull() ?: 0))
                if (batch.size >= 1000) {
                    db.tripDao().insertAll(batch)
                    count += batch.size
                    batch.clear()
                }
            } catch (e: Exception) { }
        }
        if (batch.isNotEmpty()) {
            db.tripDao().insertAll(batch)
            count += batch.size
        }
        return count
    }
    suspend fun importGtfs(
        source: String,
        onProgress: (String) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        var routesImported = false
        var tripsImported = false
        val routesFile = GtfsDownloader.download(context, "routes", onProgress)
        if (routesFile != null) {
            onProgress("Importando rotas...")
            db.routeDao().deleteBySource(source)
            val count = processRoutes(routesFile, source)
            Log.d("GTFS", "Routes imported: source=$source count=$count")
            onProgress("$count rotas importadas")
            routesImported = count > 0
        } else {
            Log.e("GTFS", "Routes download failed: source=$source")
        }

        val stopsFile = GtfsDownloader.download(context, "stops", onProgress)
        if (stopsFile != null) {
            onProgress("Importando paradas...")
            db.stopDao().deleteBySource(source)
            val count = processStops(stopsFile, source)
            onProgress("$count paradas importadas")
        }

        val tripsFile = GtfsDownloader.download(context, "trips", onProgress)
        if (tripsFile != null) {
            onProgress("Importando trips...")
            db.tripDao().deleteBySource(source)
            val count = processTrips(tripsFile, source)
            onProgress("$count trips importadas")
            tripsImported = count > 0
        }

        val shapesFile = GtfsDownloader.download(context, "shapes", onProgress)
        if (shapesFile != null) {
            onProgress("Importando shapes...")
            db.shapeDao().deleteBySource(source)
            val count = processShapes(shapesFile, source)
            onProgress("$count shapes importados")
        }

        val success = routesImported && tripsImported
        onProgress(if (success) "Importação concluída!" else "Falha: GTFS sem rotas ou trips válidos")
        success
    }

    fun getAllRoutes(source: String) = db.routeDao().getRoutesBySource(source)
    fun searchRoutes(query: String, source: String) = db.routeDao().searchRoutes(query, source)
}