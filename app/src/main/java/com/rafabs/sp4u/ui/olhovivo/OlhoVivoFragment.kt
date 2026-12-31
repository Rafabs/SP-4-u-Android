package com.rafabs.sp4u.ui.olhovivo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.toColorInt
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.rafabs.sp4u.R
import com.rafabs.sp4u.data.local.AppDatabase
import com.rafabs.sp4u.BuildConfig
import com.rafabs.sp4u.databinding.FragmentOlhovivoBinding
import com.rafabs.sp4u.model.LinhaBusca
import com.rafabs.sp4u.model.Parada
import com.rafabs.sp4u.model.PosicaoResponse
import com.rafabs.sp4u.model.SptransLinha
import com.rafabs.sp4u.model.Veiculo
import com.rafabs.sp4u.network.RetrofitClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.infowindow.InfoWindow
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OlhoVivoFragment : Fragment(R.layout.fragment_olhovivo) {

    private val olhovivoToken = BuildConfig.OLHOVIVO_TOKEN

    private var _binding: FragmentOlhovivoBinding? = null
    private val binding get() = _binding!!
    private lateinit var mapView: MapView

    private val handler = Handler(Looper.getMainLooper())
    private var runnable: Runnable? = null
    private val INTERVALO_MS = 7000L // 7 segundos

    private var linhaSelecionada: LinhaBusca? = null
    private var todasLinhasDaBusca: List<LinhaBusca> = emptyList()

    private var polylinhaAtual: Polyline? = null
    private val marcadoresVeiculos = mutableListOf<Marker>()
    private val marcadoresParadas = mutableListOf<Marker>()
    private var paradasCarregadas = listOf<Parada>()

    private var mostrarParadas = true
    private var primeiraAtualizacao = true
    private var locationOverlay: MyLocationNewOverlay? = null
    private val cacheIcones = mutableMapOf<Int, Drawable>()
    private var infoWindowVeiculo: InfoWindow? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentOlhovivoBinding.bind(view)

        // Configuração do OpenStreetMap / osmdroid
        val sharedPrefs = requireContext().getSharedPreferences("osmdroid", Context.MODE_PRIVATE)
        Configuration.getInstance().load(requireContext(), sharedPrefs)
        Configuration.getInstance().userAgentValue = "Sampa4u-App"

        mapView = binding.mapView
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)

        val spCenter = GeoPoint(-23.5505, -46.6333)
        mapView.controller.setZoom(12.5)
        mapView.controller.setCenter(spCenter)

        // Pop-up customizado com quebras de linha e layout limpo
        infoWindowVeiculo = object : InfoWindow(R.layout.view_info_window_veiculo, mapView) {
            override fun onOpen(item: Any?) {
                val marker = item as? Marker ?: return
                mView.findViewById<android.widget.TextView>(R.id.bubble_title)?.text = marker.title
                mView.findViewById<android.widget.TextView>(R.id.bubble_snippet)?.text = marker.snippet
                mView.setOnClickListener { close() }
            }
            override fun onClose() {}
        }

        // Toque no mapa fecha pop-ups e resultados
        val mapEventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                InfoWindow.closeAllInfoWindowsOn(mapView)
                if (_binding != null && binding.cardResultadosBusca.visibility == View.VISIBLE) {
                    binding.cardResultadosBusca.visibility = View.GONE
                }
                return false
            }
            override fun longPressHelper(p: GeoPoint?): Boolean = false
        })
        mapView.overlays.add(0, mapEventsOverlay)

        configurarInterface()
        configurarLocalizacao()
        autenticarSptrans()
    }

    private fun configurarInterface() {
        // RecyclerView de resultados
        binding.recyclerViewLines.layoutManager = LinearLayoutManager(context)

        // Limpar texto de pesquisa
        binding.searchEditText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                binding.btnClearSearch.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.btnClearSearch.setOnClickListener {
            binding.searchEditText.text?.clear()
            binding.cardResultadosBusca.visibility = View.GONE
        }

        // Ação de busca no teclado e botão
        binding.searchButton.setOnClickListener { dispararBusca() }
        binding.searchEditText.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                dispararBusca()
                true
            } else {
                false
            }
        }

        // Fechar resultados da busca
        binding.btnCloseResultados.setOnClickListener {
            binding.cardResultadosBusca.visibility = View.GONE
        }

        // Botões do card da linha selecionada
        binding.btnCloseLinha.setOnClickListener {
            limparSelecaoLinha()
        }

        binding.btnAlternarSentido.setOnClickListener {
            alternarSentidoLinha()
        }

        binding.btnAjustarRota.setOnClickListener {
            enquadrarRotaNoMapa()
        }

        binding.btnAtualizarAgora.setOnClickListener {
            linhaSelecionada?.let {
                buscarPosicaoOnibus(it.cl)
            }
        }

        // Botões flutuantes do mapa
        binding.fabMyLocation.setOnClickListener {
            centralizarNoUsuario()
        }

        binding.fabToggleStops.setOnClickListener {
            alternarExibicaoParadas()
        }
    }

    private fun dispararBusca() {
        val termo = binding.searchEditText.text.toString().trim()
        if (termo.length < 3) {
            Toast.makeText(context, getString(R.string.msg_min_chars), Toast.LENGTH_SHORT).show()
            return
        }

        // Esconde o teclado virtual
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(binding.searchEditText.windowToken, 0)

        efetuarBuscaDeLinha(termo)
    }

    private fun efetuarBuscaDeLinha(termo: String) {
        binding.searchProgressBar.visibility = View.VISIBLE
        binding.cardResultadosBusca.visibility = View.GONE

        val termoLimpo = termo.trim()
        val termoNormalizadoGtfs = termoLimpo.replace("/", "-")
        // O Olho Vivo pesquisa pela base do letreiro (ex: "209P" se digitou "209P/10" ou "209P-10")
        val termoBuscaApi = termoNormalizadoGtfs.split("-").first().trim()

        RetrofitClient.instance.buscarLinhas(termoBuscaApi).enqueue(object : Callback<List<SptransLinha>> {
            override fun onResponse(call: Call<List<SptransLinha>>, response: Response<List<SptransLinha>>) {
                if (!response.isSuccessful) {
                    binding.searchProgressBar.visibility = View.GONE
                    Toast.makeText(context, getString(R.string.msg_line_not_found), Toast.LENGTH_SHORT).show()
                    return
                }

                val linhas = response.body()
                if (!linhas.isNullOrEmpty()) {
                    val linhasDistintas = linhas.distinctBy { it.cl }
                    val db = AppDatabase.getDatabase(requireContext())

                    // Enriquece os dados com as cores oficiais e código completo do GTFS (ex: 209P-10 ou 209P-01)
                    CoroutineScope(Dispatchers.IO).launch {
                        val linhasComCor = linhasDistintas.map { linhaSptrans ->
                            val letreiroSanitizado = linhaSptrans.lt.trim()

                            val sufixo = when {
                                linhaSptrans.tl != null -> if (linhaSptrans.tl < 10) String.format(Locale.US, "%02d", linhaSptrans.tl) else linhaSptrans.tl.toString()
                                termoNormalizadoGtfs.contains("-") -> {
                                    val parteAposHifen = termoNormalizadoGtfs.split("-").getOrNull(1)?.trim() ?: ""
                                    if (parteAposHifen.length == 1) "0$parteAposHifen" else parteAposHifen
                                }
                                else -> "10"
                            }
                            val codigoEsperado = "$letreiroSanitizado-$sufixo"

                            val route = if (termoNormalizadoGtfs.contains("-")) {
                                db.routeDao().getRouteByLetreiro(codigoEsperado, "SPTRANS")
                                    ?: db.routeDao().getRouteByRouteIdPrefix(codigoEsperado, "SPTRANS")
                                    ?: db.routeDao().getRouteByLetreiro(termoNormalizadoGtfs, "SPTRANS")
                            } else {
                                db.routeDao().getRouteByLetreiro(codigoEsperado, "SPTRANS")
                                    ?: db.routeDao().getRouteByRouteIdPrefix(codigoEsperado, "SPTRANS")
                            } ?: (db.routeDao().getRouteByLetreiro(letreiroSanitizado, "SPTRANS")
                                ?: db.routeDao().getRouteByRouteIdPrefix(letreiroSanitizado, "SPTRANS"))

                            val rawCodigo = route?.shortName ?: route?.routeId ?: codigoEsperado
                            // Garante que sufixos como "-1" sejam exibidos corretamente como "-01" ou "-10"
                            val codigoCompleto = if (rawCodigo.endsWith("-1") && !rawCodigo.endsWith("-10")) {
                                rawCodigo.removeSuffix("-1") + "-$sufixo"
                            } else {
                                rawCodigo
                            }

                            LinhaBusca(
                                cl = linhaSptrans.cl,
                                lt = linhaSptrans.lt,
                                ts = linhaSptrans.ts,
                                tp = linhaSptrans.tp,
                                sl = linhaSptrans.sl,
                                color = route?.color?.trim()?.removePrefix("#"),
                                textColor = route?.textColor?.trim()?.removePrefix("#"),
                                codigoCompleto = codigoCompleto
                            )
                        }

                        activity?.runOnUiThread {
                            if (_binding == null) return@runOnUiThread
                            binding.searchProgressBar.visibility = View.GONE
                            todasLinhasDaBusca = linhasComCor

                            val adapter = LinhaAdapter(todasLinhasDaBusca) { linha ->
                                selecionarLinha(linha)
                            }
                            binding.recyclerViewLines.adapter = adapter
                            binding.recyclerViewLines.visibility = View.VISIBLE
                            binding.emptyStateLayout.visibility = View.GONE
                            binding.cardResultadosBusca.visibility = View.VISIBLE
                        }
                    }
                } else {
                    binding.searchProgressBar.visibility = View.GONE
                    binding.recyclerViewLines.visibility = View.GONE
                    binding.emptyStateLayout.visibility = View.VISIBLE
                    binding.cardResultadosBusca.visibility = View.VISIBLE
                }
            }

            override fun onFailure(call: Call<List<SptransLinha>>, t: Throwable) {
                binding.searchProgressBar.visibility = View.GONE
                Log.e("OLHO_VIVO", "Erro na rede: ${t.message}")
                Toast.makeText(context, getString(R.string.msg_connection_error), Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun selecionarLinha(linha: LinhaBusca) {
        linhaSelecionada = linha
        primeiraAtualizacao = true
        binding.cardResultadosBusca.visibility = View.GONE

        // Cores personalizadas do GTFS para o Bottom Card
        val corDefault = ContextCompat.getColor(requireContext(), R.color.sp_red)
        val corLinha = try {
            if (!linha.color.isNullOrBlank()) {
                Color.parseColor("#${linha.color.trim().removePrefix("#")}")
            } else {
                corDefault
            }
        } catch (_: Exception) {
            corDefault
        }

        val corTexto = try {
            if (!linha.textColor.isNullOrBlank()) {
                Color.parseColor("#${linha.textColor.trim().removePrefix("#")}")
            } else {
                Color.WHITE
            }
        } catch (_: Exception) {
            Color.WHITE
        }

        val badgeDrawable = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadius = 8f * resources.displayMetrics.density
            setColor(corLinha)
        }
        binding.tvSelectedLinhaCodigo.background = badgeDrawable
        binding.tvSelectedLinhaCodigo.setTextColor(corTexto)

        // Atualiza o Bottom Card com dados da linha selecionada (exibe código completo: ex 209P-10)
        binding.tvSelectedLinhaCodigo.text = linha.codigoCompleto ?: linha.lt
        binding.tvSelectedLinhaDestino.text = if (linha.sl == 1) linha.tp else linha.ts
        binding.tvSelectedLinhaSentido.text = if (linha.sl == 1) {
            "Sentido Ida • Terminal Secundário"
        } else {
            "Sentido Volta • Terminal Principal"
        }
        binding.tvStatusVeiculos.text = getString(R.string.msg_searching_vehicles)
        binding.tvUltimaAtualizacao.text = "--:--:--"
        binding.cardLinhaSelecionada.visibility = View.VISIBLE

        // Inicia atualização contínua e busca rota/paradas
        iniciarAtualizacaoTempReal(linha)
    }

    private fun alternarSentidoLinha() {
        val atual = linhaSelecionada ?: return

        // Procura sentido oposto na lista de busca atual
        val sentidoOposto = todasLinhasDaBusca.firstOrNull { it.lt == atual.lt && it.sl != atual.sl }
        if (sentidoOposto != null) {
            selecionarLinha(sentidoOposto)
        } else {
            // Se não encontrou em cache, efetua busca rápida e inverte
            binding.searchProgressBar.visibility = View.VISIBLE
            RetrofitClient.instance.buscarLinhas(atual.lt).enqueue(object : Callback<List<SptransLinha>> {
                override fun onResponse(call: Call<List<SptransLinha>>, response: Response<List<SptransLinha>>) {
                    val linhas = response.body()
                    val oposta = linhas?.firstOrNull { it.sl != atual.sl }
                    if (oposta != null) {
                        val db = AppDatabase.getDatabase(requireContext())
                        CoroutineScope(Dispatchers.IO).launch {
                            val letreiroSanitizado = oposta.lt.trim()
                            var route = db.routeDao().getRouteByLetreiro(letreiroSanitizado, "SPTRANS")
                            if (route == null) {
                                route = db.routeDao().getRouteByRouteIdPrefix(letreiroSanitizado, "SPTRANS")
                            }
                            val linhaOpostaComCor = LinhaBusca(
                                cl = oposta.cl,
                                lt = oposta.lt,
                                ts = oposta.ts,
                                tp = oposta.tp,
                                sl = oposta.sl,
                                color = route?.color?.trim()?.removePrefix("#"),
                                textColor = route?.textColor?.trim()?.removePrefix("#")
                            )
                            activity?.runOnUiThread {
                                binding.searchProgressBar.visibility = View.GONE
                                selecionarLinha(linhaOpostaComCor)
                            }
                        }
                    } else {
                        binding.searchProgressBar.visibility = View.GONE
                        Toast.makeText(context, getString(R.string.msg_opposite_direction_not_found), Toast.LENGTH_SHORT).show()
                    }
                }
                override fun onFailure(call: Call<List<SptransLinha>>, t: Throwable) {
                    binding.searchProgressBar.visibility = View.GONE
                }
            })
        }
    }

    private fun limparSelecaoLinha() {
        pararAtualizacaoTempReal()
        linhaSelecionada = null

        // Remove veículos, paradas e polylinha
        mapView.overlays.removeAll(marcadoresVeiculos)
        marcadoresVeiculos.clear()

        mapView.overlays.removeAll(marcadoresParadas)
        marcadoresParadas.clear()
        paradasCarregadas = emptyList()

        polylinhaAtual?.let { mapView.overlays.remove(it) }
        polylinhaAtual = null

        binding.cardLinhaSelecionada.visibility = View.GONE
        mapView.invalidate()
    }

    private fun iniciarAtualizacaoTempReal(linha: LinhaBusca) {
        pararAtualizacaoTempReal()

        // Limpa desenhos antigos
        mapView.overlays.removeAll(marcadoresVeiculos)
        marcadoresVeiculos.clear()

        mapView.overlays.removeAll(marcadoresParadas)
        marcadoresParadas.clear()

        desenharShapeDaLinha(linha.lt, linha.sl)
        buscarParadasUmaVez(linha.cl)

        runnable = Runnable {
            buscarPosicaoOnibus(linha.cl)
            handler.postDelayed(runnable!!, INTERVALO_MS)
        }
        handler.post(runnable!!)
    }

    private fun pararAtualizacaoTempReal() {
        runnable?.let { handler.removeCallbacks(it) }
        runnable = null
    }

    private fun autenticarSptrans() {
        binding.searchProgressBar.visibility = View.VISIBLE
        RetrofitClient.instance.autenticar(olhovivoToken).enqueue(object : Callback<Boolean> {
            override fun onResponse(call: Call<Boolean>, response: Response<Boolean>) {
                binding.searchProgressBar.visibility = View.GONE
                if (response.isSuccessful && response.body() == true) {
                    Log.d("OLHO_VIVO", "Autenticado com sucesso na SPTrans")
                } else {
                    Toast.makeText(context, getString(R.string.msg_auth_failed), Toast.LENGTH_SHORT).show()
                }
            }
            override fun onFailure(call: Call<Boolean>, t: Throwable) {
                binding.searchProgressBar.visibility = View.GONE
                Log.e("OLHO_VIVO", "Erro na autenticação: ${t.message}")
            }
        })
    }

    private fun desenharShapeDaLinha(letreiro: String, sentido: Int) {
        val db = AppDatabase.getDatabase(requireContext())
        CoroutineScope(Dispatchers.IO).launch {
            val letreiroSanitizado = letreiro.trim()

            var route = db.routeDao().getRouteByLetreiro(letreiroSanitizado, "SPTRANS")
            if (route == null) {
                route = db.routeDao().getRouteByRouteIdPrefix(letreiroSanitizado, "SPTRANS")
            }

            if (route == null) return@launch

            val directionId = if (sentido == 1) 0 else 1
            var shapeId = db.tripDao().getShapeIdForRouteAndDirection(route.routeId, directionId)
            if (shapeId == null) {
                shapeId = db.tripDao().getShapeIdForRoute(route.routeId)
            }

            if (shapeId == null) return@launch

            val points = db.shapeDao().getShapePoints(shapeId)
            if (points.isEmpty()) return@launch

            val geoPoints = points.map { GeoPoint(it.shapePtLat, it.shapePtLon) }

            val colorHex = route.color?.trim()?.removePrefix("#") ?: "D40000"
            val color = try {
                Color.parseColor("#$colorHex")
            } catch (e: Exception) {
                ContextCompat.getColor(requireContext(), R.color.sp_red)
            }

            activity?.runOnUiThread {
                polylinhaAtual?.let { mapView.overlays.remove(it) }
                val polyline = Polyline().apply {
                    setPoints(geoPoints)
                    outlinePaint.color = color
                    outlinePaint.strokeWidth = 12f
                }
                polylinhaAtual = polyline
                mapView.overlays.add(0, polyline)
                mapView.invalidate()

                if (primeiraAtualizacao) {
                    enquadrarPontosNoMapa(geoPoints)
                }
            }
        }
    }

    private fun buscarPosicaoOnibus(codigoLinha: Int) {
        RetrofitClient.instance.getPosicoes(codigoLinha).enqueue(object : Callback<PosicaoResponse> {
            override fun onResponse(call: Call<PosicaoResponse>, response: Response<PosicaoResponse>) {
                if (!response.isSuccessful) return
                val veiculos = response.body()?.vs ?: emptyList()

                val corDaLinhaSelecionada = linhaSelecionada?.color
                if (!corDaLinhaSelecionada.isNullOrBlank()) {
                    val corLinha = try {
                        Color.parseColor("#${corDaLinhaSelecionada.trim().removePrefix("#")}")
                    } catch (_: Exception) {
                        ContextCompat.getColor(requireContext(), R.color.sp_red)
                    }
                    atualizarStatusLinha(veiculos.size)
                    desenharVeiculosNoMapa(veiculos, corLinha)
                } else {
                    val letreiro = linhaSelecionada?.lt ?: ""
                    val db = AppDatabase.getDatabase(requireContext())

                    CoroutineScope(Dispatchers.IO).launch {
                        val route = db.routeDao().getRouteByLetreiro(letreiro, "SPTRANS")
                        val corHex = route?.color
                        val corLinha = try {
                            if (corHex != null) "#$corHex".toColorInt()
                            else ContextCompat.getColor(requireContext(), R.color.sp_red)
                        } catch (_: Exception) {
                            ContextCompat.getColor(requireContext(), R.color.sp_red)
                        }

                        activity?.runOnUiThread {
                            atualizarStatusLinha(veiculos.size)
                            desenharVeiculosNoMapa(veiculos, corLinha)
                        }
                    }
                }
            }
            override fun onFailure(call: Call<PosicaoResponse>, t: Throwable) {
                Log.e("OLHO_VIVO", "Erro ao buscar posições: ${t.message}")
            }
        })
    }

    private fun atualizarStatusLinha(qtdVeiculos: Int) {
        if (_binding == null) return
        val horario = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        binding.tvUltimaAtualizacao.text = horario

        if (qtdVeiculos > 0) {
            binding.tvStatusVeiculos.text = getString(R.string.msg_vehicles_monitored, qtdVeiculos)
            binding.viewLiveIndicator.setBackgroundResource(R.drawable.bg_live_dot)
        } else {
            binding.tvStatusVeiculos.text = getString(R.string.msg_no_vehicles_monitored)
        }
    }

    private fun desenharVeiculosNoMapa(veiculos: List<Veiculo>, corLinha: Int) {
        if (_binding == null) return

        // Remove marcadores de ônibus anteriores
        mapView.overlays.removeAll(marcadoresVeiculos)
        marcadoresVeiculos.clear()

        val codigoLinhaFormatado = linhaSelecionada?.codigoCompleto ?: linhaSelecionada?.lt ?: ""
        val destino = linhaSelecionada?.let { if (it.sl == 1) it.tp else it.ts } ?: ""
        val sentidoDesc = if (linhaSelecionada?.sl == 1) "Sentido Ida" else "Sentido Volta"

        veiculos.forEach { veiculo ->
            val acessibilidade = if (veiculo.a) "♿ Veículo acessível" else "🚫 Veículo padrão"

            val marker = Marker(mapView).apply {
                position = GeoPoint(veiculo.py, veiculo.px)
                title = "Linha $codigoLinhaFormatado • Ônibus ${veiculo.p}"
                snippet = "Destino: $destino\n$sentidoDesc\n$acessibilidade\nTransmissão em tempo real"
                icon = getIconeOnibus(corLinha)
                infoWindowVeiculo?.let { infoWindow = it }
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                setOnMarkerClickListener { m, _ ->
                    InfoWindow.closeAllInfoWindowsOn(mapView)
                    m.showInfoWindow()
                    true
                }
            }
            marcadoresVeiculos.add(marker)
            mapView.overlays.add(marker)
        }

        // Garante que a polilinha permaneça no índice 0
        polylinhaAtual?.let { poly ->
            if (mapView.overlays.contains(poly)) {
                mapView.overlays.remove(poly)
            }
            mapView.overlays.add(0, poly)
        }

        // Se for a primeira atualização e não tiver shape, centraliza no primeiro ônibus
        if (primeiraAtualizacao && veiculos.isNotEmpty() && polylinhaAtual == null) {
            mapView.controller.animateTo(GeoPoint(veiculos[0].py, veiculos[0].px))
            mapView.controller.setZoom(14.0)
            primeiraAtualizacao = false
        }

        mapView.invalidate()
    }

    private fun buscarParadasUmaVez(codigoLinha: Int) {
        RetrofitClient.instance.buscarParadasPorLinha(codigoLinha).enqueue(object : Callback<List<Parada>> {
            override fun onResponse(call: Call<List<Parada>>, response: Response<List<Parada>>) {
                val paradas = response.body() ?: emptyList()
                paradasCarregadas = paradas
                if (mostrarParadas) {
                    desenharParadasNoMapa(paradas)
                }
            }
            override fun onFailure(call: Call<List<Parada>>, t: Throwable) {
                Log.e("OLHO_VIVO", "Erro ao buscar paradas: ${t.message}")
            }
        })
    }

    private fun desenharParadasNoMapa(paradas: List<Parada>) {
        if (_binding == null) return

        mapView.overlays.removeAll(marcadoresParadas)
        marcadoresParadas.clear()

        paradas.forEach { parada ->
            val marker = Marker(mapView).apply {
                position = GeoPoint(parada.py, parada.px)
                title = "Ponto: ${parada.np}"
                snippet = "Endereço: ${parada.ed}\nCódigo da parada: ${parada.cp}"
                icon = getDrawableIcon(R.drawable.parada_onibus)
                infoWindowVeiculo?.let { infoWindow = it }
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                setOnMarkerClickListener { m, _ ->
                    InfoWindow.closeAllInfoWindowsOn(mapView)
                    m.showInfoWindow()
                    true
                }
            }
            marcadoresParadas.add(marker)
            mapView.overlays.add(marker)
        }

        mapView.invalidate()
    }

    private fun alternarExibicaoParadas() {
        mostrarParadas = !mostrarParadas
        if (mostrarParadas) {
            desenharParadasNoMapa(paradasCarregadas)
            binding.fabToggleStops.alpha = 1.0f
            Toast.makeText(context, getString(R.string.msg_stops_shown), Toast.LENGTH_SHORT).show()
        } else {
            mapView.overlays.removeAll(marcadoresParadas)
            marcadoresParadas.clear()
            mapView.invalidate()
            binding.fabToggleStops.alpha = 0.5f
            Toast.makeText(context, getString(R.string.msg_stops_hidden), Toast.LENGTH_SHORT).show()
        }
    }

    private fun enquadrarRotaNoMapa() {
        val pontos = polylinhaAtual?.actualPoints
        if (!pontos.isNullOrEmpty()) {
            enquadrarPontosNoMapa(pontos)
        } else if (marcadoresVeiculos.isNotEmpty()) {
            val pontosVeiculos = marcadoresVeiculos.map { it.position }
            enquadrarPontosNoMapa(pontosVeiculos)
        } else {
            Toast.makeText(context, getString(R.string.msg_no_route_to_fit), Toast.LENGTH_SHORT).show()
        }
    }

    private fun enquadrarPontosNoMapa(pontos: List<GeoPoint>) {
        if (pontos.isEmpty()) return
        var minLat = Double.MAX_VALUE
        var maxLat = -Double.MAX_VALUE
        var minLon = Double.MAX_VALUE
        var maxLon = -Double.MAX_VALUE

        for (pt in pontos) {
            if (pt.latitude < minLat) minLat = pt.latitude
            if (pt.latitude > maxLat) maxLat = pt.latitude
            if (pt.longitude < minLon) minLon = pt.longitude
            if (pt.longitude > maxLon) maxLon = pt.longitude
        }

        val boundingBox = BoundingBox(maxLat, maxLon, minLat, minLon)
        mapView.post {
            mapView.zoomToBoundingBox(boundingBox, true, 140)
        }
    }

    private fun centralizarNoUsuario() {
        val loc = locationOverlay?.myLocation
        if (loc != null) {
            mapView.controller.animateTo(loc)
            mapView.controller.setZoom(15.5)
        } else {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1001)
            } else {
                Toast.makeText(context, getString(R.string.msg_location_not_found), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun configurarLocalizacao() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED) {
            ativarLocalizacao()
        } else {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1001)
        }
    }

    private fun ativarLocalizacao() {
        if (locationOverlay == null) {
            locationOverlay = MyLocationNewOverlay(GpsMyLocationProvider(requireContext()), mapView).apply {
                enableMyLocation()
            }
            mapView.overlays.add(locationOverlay)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        if (requestCode == 1001 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            ativarLocalizacao()
            centralizarNoUsuario()
        }
    }

    private fun criarIconeOnibusColorido(corLinha: Int): Drawable {
        val density = resources.displayMetrics.density
        val size = (38 * density).toInt().coerceAtLeast(24)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)

        val center = size / 2f
        val strokeWidth = 2.5f * density
        val radius = center - strokeWidth

        // Sombra suave
        val paintShadow = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 0, 0, 0)
            style = android.graphics.Paint.Style.FILL
        }
        canvas.drawCircle(center, center + 1.5f * density, radius, paintShadow)

        // Fundo circular com a cor oficial da linha
        val paintBg = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = corLinha
            style = android.graphics.Paint.Style.FILL
        }
        canvas.drawCircle(center, center, radius, paintBg)

        // Borda branca de destaque
        val paintBorder = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = android.graphics.Paint.Style.STROKE
            this.strokeWidth = strokeWidth
        }
        canvas.drawCircle(center, center, radius, paintBorder)

        // Ícone de ônibus em branco no centro
        val busDrawable = ContextCompat.getDrawable(requireContext(), R.drawable.ic_directions_bus)?.mutate()
        if (busDrawable != null) {
            busDrawable.setTint(Color.WHITE)
            val iconSize = (20 * density).toInt()
            val left = ((size - iconSize) / 2)
            val top = ((size - iconSize) / 2)
            busDrawable.setBounds(left, top, left + iconSize, top + iconSize)
            busDrawable.draw(canvas)
        }

        return BitmapDrawable(resources, bitmap)
    }

    private fun getIconeOnibus(corLinha: Int): Drawable {
        return cacheIcones.getOrPut(corLinha) {
            criarIconeOnibusColorido(corLinha)
        }
    }

    private fun getDrawableIcon(@DrawableRes resId: Int): Drawable {
        return ResourcesCompat.getDrawable(resources, resId, null)!!
    }

    override fun onResume() {
        super.onResume()
        if (::mapView.isInitialized) mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        if (::mapView.isInitialized) mapView.onPause()
    }

    override fun onDestroyView() {
        pararAtualizacaoTempReal()
        super.onDestroyView()
        if (::mapView.isInitialized) mapView.onDetach()
        _binding = null
    }
}