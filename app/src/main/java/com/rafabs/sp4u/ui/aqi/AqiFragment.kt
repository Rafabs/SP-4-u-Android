package com.rafabs.sp4u.ui.aqi

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.os.Bundle
import android.transition.TransitionManager
import android.util.Log
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.rafabs.sp4u.BuildConfig
import com.rafabs.sp4u.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration as OsmConfiguration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.net.URL

// Modelo simplificado para os resultados do mapa
data class StationResult(
    val name: String,
    val aqi: String,
    val lat: Double,
    val lon: Double
)

private enum class AqiLevel(
    @ColorRes val colorRes: Int,
    @StringRes val labelRes: Int,
    @StringRes val fullStatusRes: Int,
    @StringRes val rangeRes: Int,
    @StringRes val tipRes: Int,
    val useDarkTextOnBadge: Boolean = false
) {
    GOOD(
        colorRes = R.color.aqi_good,
        labelRes = R.string.aqi_legend_good,
        fullStatusRes = R.string.aqi_legend_good,
        rangeRes = R.string.aqi_range_good,
        tipRes = R.string.aqi_tip_good
    ),
    MODERATE(
        colorRes = R.color.aqi_moderate,
        labelRes = R.string.aqi_legend_moderate,
        fullStatusRes = R.string.aqi_legend_moderate,
        rangeRes = R.string.aqi_range_moderate,
        tipRes = R.string.aqi_tip_moderate,
        useDarkTextOnBadge = true
    ),
    SENSITIVE(
        colorRes = R.color.aqi_sensitive,
        labelRes = R.string.aqi_legend_sensitive,
        fullStatusRes = R.string.aqi_status_sensitive_full,
        rangeRes = R.string.aqi_range_sensitive,
        tipRes = R.string.aqi_tip_sensitive,
        useDarkTextOnBadge = true
    ),
    UNHEALTHY(
        colorRes = R.color.aqi_unhealthy,
        labelRes = R.string.aqi_legend_unhealthy,
        fullStatusRes = R.string.aqi_legend_unhealthy,
        rangeRes = R.string.aqi_range_unhealthy,
        tipRes = R.string.aqi_tip_unhealthy
    ),
    VERY_UNHEALTHY(
        colorRes = R.color.aqi_very_unhealthy,
        labelRes = R.string.aqi_legend_very_unhealthy,
        fullStatusRes = R.string.aqi_legend_very_unhealthy,
        rangeRes = R.string.aqi_range_very_unhealthy,
        tipRes = R.string.aqi_tip_very_unhealthy
    ),
    HAZARDOUS(
        colorRes = R.color.aqi_hazardous,
        labelRes = R.string.aqi_legend_hazardous,
        fullStatusRes = R.string.aqi_legend_hazardous,
        rangeRes = R.string.aqi_range_hazardous,
        tipRes = R.string.aqi_tip_hazardous
    ),
    UNAVAILABLE(
        colorRes = R.color.aqi_unavailable,
        labelRes = R.string.aqi_legend_unavailable,
        fullStatusRes = R.string.aqi_status_unavailable_full,
        rangeRes = R.string.aqi_range_unavailable,
        tipRes = R.string.aqi_tip_unavailable
    );

    companion object {
        val spectrumLevels = listOf(GOOD, MODERATE, SENSITIVE, UNHEALTHY, VERY_UNHEALTHY, HAZARDOUS)

        fun fromAqi(aqi: Int): AqiLevel = when (aqi) {
            in 0..50 -> GOOD
            in 51..100 -> MODERATE
            in 101..150 -> SENSITIVE
            in 151..200 -> UNHEALTHY
            in 201..300 -> VERY_UNHEALTHY
            in 301..Int.MAX_VALUE -> HAZARDOUS
            else -> UNAVAILABLE
        }
    }
}

class AqiFragment : Fragment(R.layout.fragment_aqi) {

    private val waqiToken = BuildConfig.WAQI_TOKEN
    private lateinit var mapView: MapView
    private var legendExpanded = true
    private var selectedLevel: AqiLevel? = null
    private val legendTiles = mutableMapOf<AqiLevel, View>()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val sharedPrefs = requireContext().getSharedPreferences("osmdroid", Context.MODE_PRIVATE)
        OsmConfiguration.getInstance().load(requireContext(), sharedPrefs)
        OsmConfiguration.getInstance().userAgentValue = "Sampa4u-App"

        mapView = view.findViewById(R.id.mapView)
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)

        // Centralizar em São Paulo (Praça da Sé)
        val spCenter = GeoPoint(-23.5505, -46.6333)
        mapView.controller.setZoom(12.0)
        mapView.controller.setCenter(spCenter)

        configurarInsets(view)
        configurarLegenda(view)
        configurarCardEstacao(view)
        carregarEstacoes(view)
    }

    private fun configurarInsets(view: View) {
        val panelBottom = view.findViewById<LinearLayout>(R.id.panelAqiBottom)
        val baseBottomPadding = dpToPx(12)
        ViewCompat.setOnApplyWindowInsetsListener(panelBottom) { v, insets ->
            val navBarBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, baseBottomPadding + navBarBottom)
            insets
        }
    }

    private fun configurarCardEstacao(view: View) {
        val card = view.findViewById<MaterialCardView>(R.id.cardEstacao)
        val btnClose = view.findViewById<ImageButton>(R.id.btnCloseEstacao)
        btnClose.setOnClickListener {
            card.visibility = View.GONE
            selecionarNivelLegenda(null, view)
        }
    }

    private fun configurarLegenda(view: View) {
        legendTiles.clear()
        val spectrumBar = view.findViewById<LinearLayout>(R.id.layoutSpectrumBar)
        val grid = view.findViewById<LinearLayout>(R.id.layoutLegendaGrid)
        val header = view.findViewById<LinearLayout>(R.id.headerLegenda)
        val detalhes = view.findViewById<LinearLayout>(R.id.layoutLegendaDetalhes)
        val chevron = view.findViewById<ImageView>(R.id.imgLegendaChevron)
        val cardLegenda = view.findViewById<MaterialCardView>(R.id.cardLegendaAqi)

        // Barra contínua segmentada com as 6 cores da escala
        spectrumBar.removeAllViews()
        AqiLevel.spectrumLevels.forEachIndexed { index, level ->
            val segment = View(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (index > 0) marginStart = dpToPx(2)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpToPx(4).toFloat()
                    setColor(ContextCompat.getColor(requireContext(), level.colorRes))
                }
            }
            spectrumBar.addView(segment)
        }

        // Grade 2x3 de níveis
        grid.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())
        AqiLevel.spectrumLevels.chunked(2).forEachIndexed { rowIndex, rowLevels ->
            val row = LinearLayout(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (rowIndex > 0) topMargin = dpToPx(4)
                }
                orientation = LinearLayout.HORIZONTAL
            }

            rowLevels.forEachIndexed { colIndex, level ->
                val tile = inflater.inflate(R.layout.item_aqi_legenda, row, false)
                val lp = tile.layoutParams as LinearLayout.LayoutParams
                if (colIndex > 0) lp.marginStart = dpToPx(4)
                tile.layoutParams = lp

                val color = ContextCompat.getColor(requireContext(), level.colorRes)
                tile.findViewById<View>(R.id.viewSwatch).background = criarSwatchDrawable(color)
                tile.findViewById<TextView>(R.id.tvLevelLabel).setText(level.labelRes)
                tile.findViewById<TextView>(R.id.tvLevelRange).setText(level.rangeRes)
                tile.contentDescription = getString(
                    R.string.aqi_legend_item_desc,
                    getString(level.labelRes),
                    getString(level.rangeRes)
                )

                tile.setOnClickListener {
                    val next = if (selectedLevel == level) null else level
                    selecionarNivelLegenda(next, view)
                }

                legendTiles[level] = tile
                row.addView(tile)
            }

            grid.addView(row)
        }

        // Item compacto para estações sem leitura
        val unavailableRow = view.findViewById<LinearLayout>(R.id.layoutLegendaUnavailable)
        val unavailableColor = ContextCompat.getColor(requireContext(), AqiLevel.UNAVAILABLE.colorRes)
        view.findViewById<View>(R.id.viewSwatchUnavailable).background = criarSwatchDrawable(unavailableColor)
        unavailableRow.contentDescription = getString(
            R.string.aqi_legend_item_desc,
            getString(AqiLevel.UNAVAILABLE.labelRes),
            getString(AqiLevel.UNAVAILABLE.rangeRes)
        )
        unavailableRow.setOnClickListener {
            val next = if (selectedLevel == AqiLevel.UNAVAILABLE) null else AqiLevel.UNAVAILABLE
            selecionarNivelLegenda(next, view)
        }
        legendTiles[AqiLevel.UNAVAILABLE] = unavailableRow

        atualizarVisualTilesLegenda(view)

        header.setOnClickListener {
            legendExpanded = !legendExpanded
            TransitionManager.beginDelayedTransition(cardLegenda)
            detalhes.visibility = if (legendExpanded) View.VISIBLE else View.GONE
            chevron.animate()
                .rotation(if (legendExpanded) 90f else -90f)
                .setDuration(200L)
                .start()
            header.contentDescription = getString(
                if (legendExpanded) R.string.aqi_legend_toggle_collapse
                else R.string.aqi_legend_toggle_expand
            )
        }
    }

    private fun selecionarNivelLegenda(level: AqiLevel?, view: View) {
        selectedLevel = level
        atualizarVisualTilesLegenda(view)
    }

    private fun atualizarVisualTilesLegenda(view: View) {
        val ctx = requireContext()
        val isDark = isDarkMode()
        val surfaceColor = resolveThemeColor(com.google.android.material.R.attr.colorSurface)
        val rippleColor = resolveThemeColor(android.R.attr.colorControlHighlight)
        val tvTip = view.findViewById<TextView>(R.id.tvLegendaTip)

        legendTiles.forEach { (level, tile) ->
            val isSelected = level == selectedLevel
            val levelColor = ContextCompat.getColor(ctx, level.colorRes)
            val accentColor = readableAccentColor(levelColor, surfaceColor, isDark)
            val content = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(12).toFloat()
                if (isSelected) {
                    setColor(ColorUtils.setAlphaComponent(accentColor, if (isDark) 52 else 34))
                    setStroke(dpToPx(2), accentColor)
                } else {
                    setColor(ColorUtils.setAlphaComponent(levelColor, if (isDark) 28 else 12))
                    setStroke(dpToPx(1), if (isDark) Color.argb(46, 255, 255, 255) else Color.argb(20, 0, 0, 0))
                }
            }
            tile.background = RippleDrawable(ColorStateList.valueOf(rippleColor), content, content)
        }

        val active = selectedLevel
        if (active == null) {
            tvTip.setText(R.string.aqi_legend_tap_hint)
            tvTip.setTextColor(resolveThemeColor(android.R.attr.textColorSecondary))
        } else {
            val activeColor = ContextCompat.getColor(ctx, active.colorRes)
            tvTip.setText(active.tipRes)
            tvTip.setTextColor(readableAccentColor(activeColor, surfaceColor, isDark))
        }
    }

    private fun criarSwatchDrawable(color: Int): GradientDrawable {
        val strokeColor = if (isDarkMode()) Color.argb(140, 255, 255, 255) else Color.argb(50, 0, 0, 0)
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
            setStroke(dpToPx(1), strokeColor)
        }
    }

    private fun carregarEstacoes(view: View) {
        lifecycleScope.launch {
            try {
                val estacoes = buscarEstacoesPorArea()
                withContext(Dispatchers.Main) {
                    if (!isAdded) return@withContext
                    estacoes.forEach { estacao ->
                        adicionarMarcador(estacao, view)
                    }
                }
            } catch (ex: Exception) {
                Log.e("AQI_DEBUG", "Erro ao carregar estações: ${ex::class.java.simpleName}")
            }
        }
    }

    private suspend fun buscarEstacoesPorArea(): List<StationResult> =
        withContext(Dispatchers.IO) {
            try {
                if (waqiToken.isBlank()) {
                    Log.w("AQI_DEBUG", "WAQI token ausente")
                    return@withContext emptyList()
                }
                val url = "https://api.waqi.info/map/bounds/?latlng=-24.0,-47.0,-23.0,-46.0&token=$waqiToken"
                val response = URL(url).readText()
                val json = Gson().fromJson(response, JsonObject::class.java)

                if (json.get("status").asString == "ok") {
                    val data = json.getAsJsonArray("data")
                    data.mapNotNull { item ->
                        try {
                            val obj = item.asJsonObject
                            val stationObj = obj.getAsJsonObject("station")
                            val stationName = stationObj.get("name").asString
                            val latitude = obj.get("lat").asDouble
                            val longitude = obj.get("lon").asDouble
                            val aqiValue = obj.get("aqi").asString

                            StationResult(
                                name = stationName,
                                aqi = aqiValue,
                                lat = latitude,
                                lon = longitude
                            )
                        } catch (ex: Exception) {
                            Log.e("AQI_DEBUG", "Erro no item JSON: ${ex::class.java.simpleName}")
                            null
                        }
                    }
                } else {
                    emptyList()
                }
            } catch (ex: Exception) {
                Log.e("AQI_DEBUG", "Erro na busca: ${ex::class.java.simpleName}")
                emptyList()
            }
        }

    private fun adicionarMarcador(estacao: StationResult, view: View) {
        val aqi = estacao.aqi.toIntOrNull() ?: -1
        val level = AqiLevel.fromAqi(aqi)
        val color = ContextCompat.getColor(requireContext(), level.colorRes)
        val statusText = getString(level.fullStatusRes)

        val marker = Marker(mapView)
        marker.position = GeoPoint(estacao.lat, estacao.lon)
        marker.title = estacao.name
        marker.snippet = if (aqi >= 0) {
            getString(R.string.aqi_snippet_format, aqi, statusText)
        } else {
            getString(R.string.aqi_status_unavailable_full)
        }
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        marker.icon = criarIconeColorido(color)

        marker.setOnMarkerClickListener { _, _ ->
            exibirDetalhesEstacao(estacao, level, aqi, view)
            true
        }

        mapView.overlays.add(marker)
        mapView.invalidate()
    }

    private fun exibirDetalhesEstacao(estacao: StationResult, level: AqiLevel, aqi: Int, view: View) {
        val card = view.findViewById<MaterialCardView>(R.id.cardEstacao)
        val tvCity = view.findViewById<TextView>(R.id.tvCityName)
        val tvValue = view.findViewById<TextView>(R.id.tvAqiValue)
        val tvStatus = view.findViewById<TextView>(R.id.tvAqiStatus)

        val isDark = isDarkMode()
        val surfaceColor = resolveThemeColor(com.google.android.material.R.attr.colorSurface)
        val levelColor = ContextCompat.getColor(requireContext(), level.colorRes)
        card.visibility = View.VISIBLE
        tvCity.text = estacao.name
        tvValue.text = if (aqi >= 0) aqi.toString() else getString(R.string.aqi_range_unavailable)
        tvValue.setTextColor(
            if (level.useDarkTextOnBadge) ContextCompat.getColor(requireContext(), R.color.text_primary_light)
            else Color.WHITE
        )
        tvValue.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpToPx(14).toFloat()
            setColor(levelColor)
            if (isDark) {
                setStroke(dpToPx(1), Color.argb(110, 255, 255, 255))
            }
        }
        tvStatus.setText(level.fullStatusRes)
        tvStatus.setTextColor(readableAccentColor(levelColor, surfaceColor, isDark))

        selecionarNivelLegenda(level, view)
    }

    private fun criarIconeColorido(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setSize(40, 40)
            setColor(color)
            setStroke(3, Color.WHITE)
        }
    }

    private fun readableAccentColor(color: Int, surfaceColor: Int, isDark: Boolean): Int {
        // Garante contraste mínimo 4.5:1 (WCAG AA) contra o fundo atual do card
        val target = if (isDark) Color.WHITE else Color.BLACK
        var adjusted = color
        var ratio = 0.05f
        while (ColorUtils.calculateContrast(adjusted, surfaceColor) < 4.5 && ratio <= 0.85f) {
            adjusted = ColorUtils.blendARGB(color, target, ratio)
            ratio += 0.05f
        }
        return adjusted
    }

    private fun isDarkMode(): Boolean {
        val mode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mode == Configuration.UI_MODE_NIGHT_YES
    }

    private fun resolveThemeColor(attrRes: Int): Int {
        val tv = TypedValue()
        requireContext().theme.resolveAttribute(attrRes, tv, true)
        return if (tv.resourceId != 0) ContextCompat.getColor(requireContext(), tv.resourceId) else tv.data
    }

    private fun dpToPx(dp: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp.toFloat(), resources.displayMetrics).toInt()

    override fun onResume() {
        super.onResume()
        if (::mapView.isInitialized) mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        if (::mapView.isInitialized) mapView.onPause()
    }
}