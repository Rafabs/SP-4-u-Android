package com.rafabs.sp4u.model

data class LinhaBusca(
    val cl: Int,
    val lt: String,
    val ts: String,
    val tp: String,
    val sl: Int,
    val color: String? = null,
    val textColor: String? = null,
    val codigoCompleto: String? = null
)