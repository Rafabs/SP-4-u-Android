package com.rafabs.sp4u.ui.home

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.toColorInt
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.rafabs.sp4u.R
import com.rafabs.sp4u.data.model.Estacao
import com.rafabs.sp4u.data.model.Linha
import com.rafabs.sp4u.data.model.LinhaDetalhe
import com.rafabs.sp4u.data.repository.EstacoesRepository
import com.rafabs.sp4u.databinding.BottomSheetEstacoesBinding

class LinhaEstacoesBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetEstacoesBinding? = null
    private val binding get() = _binding!!

    private var linhaAtual: Linha? = null
    private var detalheAtual: LinhaDetalhe? = null
    private var adapter: EstacoesAdapter? = null
    private var apenasTransferencias = false

    var onTransferLineSelected: ((String) -> Linha?)? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetEstacoesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        val sheetDialog = dialog as? BottomSheetDialog ?: return
        val bottomSheet = sheetDialog.findViewById<FrameLayout>(
            com.google.android.material.R.id.design_bottom_sheet
        ) ?: return

        val screenHeight = resources.displayMetrics.heightPixels
        bottomSheet.layoutParams.height = (screenHeight * 0.86f).toInt()
        val behavior = BottomSheetBehavior.from(bottomSheet)
        behavior.state = BottomSheetBehavior.STATE_EXPANDED
        behavior.skipCollapsed = true
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.sheetBtnFechar.setOnClickListener { dismiss() }
        binding.sheetRecyclerEstacoes.layoutManager = LinearLayoutManager(requireContext())

        binding.sheetChipGroupFiltro.setOnCheckedStateChangeListener { _, checkedIds ->
            apenasTransferencias = checkedIds.contains(R.id.chip_transferencias)
            aplicarFiltro()
        }

        val codigoInicial = arguments?.getString(ARG_CODIGO).orEmpty()
        exibirLinha(
            codigo = codigoInicial,
            linhaStatus = linhaAtual
        )
    }

    fun exibirLinha(codigo: String, linhaStatus: Linha?) {
        val ctx = context ?: return
        val detalhe = EstacoesRepository.getLinhaDetalhe(ctx, codigo)
        detalheAtual = detalhe
        linhaAtual = linhaStatus

        val corHex = detalhe?.cor ?: linhaStatus?.cor ?: "#666666"
        val corLinha = try {
            corHex.toColorInt()
        } catch (_: Exception) {
            Color.GRAY
        }
        val corTextoEmblema = if (ColorUtils.calculateLuminance(corLinha) > 0.55) {
            Color.BLACK
        } else {
            Color.WHITE
        }

        binding.sheetViewAccentBar.setBackgroundColor(corLinha)

        val numero = codigo.removePrefix("L").toIntOrNull()?.toString() ?: codigo
        val density = resources.displayMetrics.density
        binding.sheetTvNumero.text = numero
        binding.sheetTvNumero.setTextColor(corTextoEmblema)
        binding.sheetTvNumero.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 10f * density
            setColor(corLinha)
        }

        binding.sheetTvNome.text = detalhe?.nome ?: linhaStatus?.nome ?: codigo
        binding.sheetTvEmpresa.text = detalhe?.operadora ?: linhaStatus?.empresa.orEmpty()

        val estacoes = detalhe?.estacoes.orEmpty()
        val totalTransferencias = estacoes.count { it.temTransferenciaLinha || it.temConexoes }
        binding.sheetTvResumo.text = if (estacoes.isNotEmpty()) {
            "• " + getString(R.string.resumo_estacoes_format, estacoes.size, totalTransferencias)
        } else {
            ""
        }

        // Logo da operadora (claro/escuro)
        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val logoRes = (if (isDark) linhaStatus?.imagemDark else linhaStatus?.imagemLight)
            ?: resolveOperadoraLogo(detalhe?.operadora, isDark)
        if (logoRes != null) {
            binding.sheetImgLogo.setImageResource(logoRes)
            binding.sheetImgLogo.visibility = View.VISIBLE
        } else {
            binding.sheetImgLogo.visibility = View.GONE
        }

        // Status operacional CCM + ocorrência
        if (linhaStatus != null) {
            val status = linhaStatus.status
            val style = resolveStatusBadgeStyle(status.situacao)
            binding.sheetTvStatus.text = status.situacao
            binding.sheetTvStatus.setBackgroundResource(style.backgroundRes)
            binding.sheetTvStatus.setTextColor(style.textColor)
            binding.sheetLayoutStatus.visibility = View.VISIBLE

            if (status.atualizadoHa.isNotBlank()) {
                binding.sheetTvAtualizadoHa.text =
                    getString(R.string.atualizado_ha_format, status.atualizadoHa)
                binding.sheetTvAtualizadoHa.visibility = View.VISIBLE
            } else {
                binding.sheetTvAtualizadoHa.visibility = View.GONE
            }

            if (temOcorrenciaAtiva(status.situacao)) {
                val desc = status.descricao.trim()
                binding.sheetTvOcorrenciaDescricao.text =
                    if (desc.isNotBlank()) desc else getString(R.string.sem_detalhes_ocorrencia)
                binding.sheetCardOcorrencia.visibility = View.VISIBLE
            } else {
                binding.sheetCardOcorrencia.visibility = View.GONE
            }
        } else {
            binding.sheetLayoutStatus.visibility = View.GONE
        }

        // Atualiza adaptador da timeline
        adapter = EstacoesAdapter(
            lineColor = corLinha,
            bifurcacaoEm = detalhe?.bifurcacaoEm,
            onTransferLineClick = { targetCodigo ->
                val targetLinha = onTransferLineSelected?.invoke(targetCodigo)
                exibirLinha(targetCodigo, targetLinha)
                binding.sheetRecyclerEstacoes.scrollToPosition(0)
            }
        )
        binding.sheetRecyclerEstacoes.adapter = adapter
        aplicarFiltro()
    }

    private fun aplicarFiltro() {
        val todas: List<Estacao> = detalheAtual?.estacoes.orEmpty()
        val filtradas = if (apenasTransferencias) {
            todas.filter { it.temTransferenciaLinha || it.temConexoes }
        } else {
            todas
        }

        adapter?.submitList(filtradas)
        if (filtradas.isEmpty()) {
            binding.sheetTvVazio.text = if (todas.isEmpty()) {
                getString(R.string.linha_sem_estacoes)
            } else {
                getString(R.string.estacoes_vazio)
            }
            binding.sheetTvVazio.visibility = View.VISIBLE
            binding.sheetRecyclerEstacoes.visibility = View.GONE
        } else {
            binding.sheetTvVazio.visibility = View.GONE
            binding.sheetRecyclerEstacoes.visibility = View.VISIBLE
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "LinhaEstacoesBottomSheet"
        private const val ARG_CODIGO = "arg_codigo"

        fun newInstance(linha: Linha): LinhaEstacoesBottomSheet {
            return LinhaEstacoesBottomSheet().apply {
                arguments = Bundle().apply {
                    putString(ARG_CODIGO, linha.codigo)
                }
                this.linhaAtual = linha
            }
        }
    }
}
