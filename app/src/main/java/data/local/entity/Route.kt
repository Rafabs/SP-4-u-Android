package com.rafabs.sp4u.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "routes")
data class Route(
    @PrimaryKey
    val routeId: String,
    val shortName: String,
    val baseLetreiro: String = shortName.split("-", "/").firstOrNull()?.trim() ?: shortName,
    val longName: String,
    val color: String? = null,
    val textColor: String? = null, // Adicionado para suportar textColor
    val source: String = "SPTRANS"
)