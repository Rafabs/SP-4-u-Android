package com.rafabs.sp4u.ui.home

import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.toColorInt
import androidx.recyclerview.widget.RecyclerView
import com.rafabs.sp4u.R
import com.rafabs.sp4u.data.model.Conexao
import com.rafabs.sp4u.data.model.Estacao
import com.rafabs.sp4u.databinding.ItemEstacaoBinding

internal fun resolveOperadoraLogo(operadora: String?, isDark: Boolean): Int? {
    return when (operadora?.trim()?.uppercase()) {
        "METRÔ", "METRO" -> if (isDark) R.drawable.white_metro else R.drawable.black_metro
        "CPTM" -> if (isDark) R.drawable.white_cptm else R.drawable.black_cptm
        "MOTIVA" -> if (isDark) R.drawable.white_motiva else R.drawable.black_motiva
        "LINHA UNI" -> if (isDark) R.drawable.white_linha_uni else R.drawable.black_linha_uni
        "TIC TRENS" -> if (isDark) R.drawable.white_tic_trens else R.drawable.black_tic_trens
        "TRIVIA" -> if (isDark) R.drawable.white_trivia else R.drawable.black_trivia
        else -> null
    }
}

class EstacoesAdapter(
    private val lineColor: Int,
    private val bifurcacaoEm: String?,
    private val onTransferLineClick: (String) -> Unit
) : RecyclerView.Adapter<EstacoesAdapter.ViewHolder>() {

    private var estacoes: List<Estacao> = emptyList()

    fun submitList(novasEstacoes: List<Estacao>) {
        estacoes = novasEstacoes
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemEstacaoBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = estacoes[position]
        val isFirst = position == 0
        val isLast = position == estacoes.lastIndex
        holder.bind(item, isFirst, isLast, lineColor, bifurcacaoEm, onTransferLineClick)
    }

    override fun getItemCount(): Int = estacoes.size

    class ViewHolder(private val binding: ItemEstacaoBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(
            estacao: Estacao,
            isFirst: Boolean,
            isLast: Boolean,
            lineColor: Int,
            bifurcacaoEm: String?,
            onTransferLineClick: (String) -> Unit
        ) {
            val ctx = binding.root.context
            val density = ctx.resources.displayMetrics.density

            // Trilhos verticais contínuos
            binding.viewTrackTop.setBackgroundColor(lineColor)
            binding.viewTrackBottom.setBackgroundColor(lineColor)
            binding.viewTrackTop.visibility = if (isFirst) View.INVISIBLE else View.VISIBLE
            binding.viewTrackBottom.visibility = if (isLast) View.INVISIBLE else View.VISIBLE
            binding.viewDivider.visibility = if (isLast) View.INVISIBLE else View.VISIBLE

            // Cor de superfície para o centro dos nós de baldeação
            val typedSurface = TypedValue()
            ctx.theme.resolveAttribute(com.google.android.material.R.attr.colorSurface, typedSurface, true)
            val surfaceColor = typedSurface.data

            // Nó da estação padronizado no estilo de transferência
            val sizePx = (18 * density).toInt()
            val nodeLp = binding.viewStationNode.layoutParams
            nodeLp.width = sizePx
            nodeLp.height = sizePx
            binding.viewStationNode.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(surfaceColor)
                setStroke((4 * density).toInt(), lineColor)
            }
            binding.viewStationNode.layoutParams = nodeLp

            // Nome da estação (respeita destaqueSecundario)
            val secondaryTyped = TypedValue()
            ctx.theme.resolveAttribute(android.R.attr.textColorSecondary, secondaryTyped, true)
            val secondaryTextColor = if (secondaryTyped.resourceId != 0) {
                ContextCompat.getColor(ctx, secondaryTyped.resourceId)
            } else {
                secondaryTyped.data
            }

            if (estacao.destaqueSecundario && !estacao.nomeSecundario.isNullOrBlank()) {
                val builder = SpannableStringBuilder()
                val startPrincipal = builder.length
                builder.append(estacao.nomePrincipal)
                builder.setSpan(
                    ForegroundColorSpan(secondaryTextColor),
                    startPrincipal,
                    builder.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                builder.append(" • ")
                val startSec = builder.length
                builder.append(estacao.nomeSecundario)
                builder.setSpan(
                    StyleSpan(Typeface.BOLD),
                    startSec,
                    builder.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                binding.tvEstacaoNome.text = builder
                binding.tvEstacaoSubtitulo.visibility = View.GONE
            } else {
                binding.tvEstacaoNome.text = estacao.nomePrincipal
                binding.tvEstacaoNome.setTypeface(null, Typeface.BOLD)
                if (!estacao.nomeSecundario.isNullOrBlank()) {
                    binding.tvEstacaoSubtitulo.text = estacao.nomeSecundario
                    binding.tvEstacaoSubtitulo.visibility = View.VISIBLE
                } else {
                    binding.tvEstacaoSubtitulo.visibility = View.GONE
                }
            }

            // Tag da estação
            if (estacao.tag.isNotBlank()) {
                binding.tvEstacaoTag.text = estacao.tag
                binding.tvEstacaoTag.visibility = View.VISIBLE
            } else {
                binding.tvEstacaoTag.visibility = View.GONE
            }

            // Badges extras: Acesso livre / Bifurcação
            val isBifurcacao = !bifurcacaoEm.isNullOrBlank() &&
                estacao.nomePrincipal.equals(bifurcacaoEm.trim(), ignoreCase = true)
            binding.tvBadgeAcessoLivre.visibility = if (estacao.acessoLivre) View.VISIBLE else View.GONE
            binding.tvBadgeBifurcacao.visibility = if (isBifurcacao) View.VISIBLE else View.GONE
            binding.layoutBadgesExtra.visibility =
                if (estacao.acessoLivre || isBifurcacao) View.VISIBLE else View.GONE

            // Separa transferências de linha e serviços em dois grupos independentes (evita sobreposição)
            val groupLinhas = binding.chipGroupLinhas
            val groupServicos = binding.chipGroupServicos
            groupLinhas.removeAllViews()
            groupServicos.removeAllViews()

            val linhasConexoes = estacao.conexoes.filter { it.isLinha }
            val servicosConexoes = estacao.conexoes.filterNot { it.isLinha }

            if (linhasConexoes.isEmpty()) {
                groupLinhas.visibility = View.GONE
            } else {
                groupLinhas.visibility = View.VISIBLE
                linhasConexoes.forEach { conexao ->
                    groupLinhas.addView(
                        criarBadgeLinha(ctx, groupLinhas, conexao, secondaryTextColor, onTransferLineClick)
                    )
                }
            }

            if (servicosConexoes.isEmpty()) {
                groupServicos.visibility = View.GONE
            } else {
                groupServicos.visibility = View.VISIBLE
                val servicosTopMarginPx = if (linhasConexoes.isEmpty()) (6 * density).toInt() else (5 * density).toInt()
                (groupServicos.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
                    it.topMargin = servicosTopMarginPx
                    groupServicos.layoutParams = it
                }
                servicosConexoes.forEach { conexao ->
                    groupServicos.addView(
                        criarBadgeServico(ctx, groupServicos, conexao, secondaryTextColor)
                    )
                }
            }
        }

        private fun criarBadgeLinha(
            ctx: android.content.Context,
            parent: ViewGroup,
            conexao: Conexao,
            borderTintColor: Int,
            onTransferLineClick: (String) -> Unit
        ): View {
            val codigoLinha = conexao.linha.orEmpty()
            val numero = codigoLinha.removePrefix("L").toIntOrNull()?.toString() ?: codigoLinha

            val corFundo = try {
                (conexao.cor ?: "#666666").toColorInt()
            } catch (_: Exception) {
                Color.DKGRAY
            }
            val corTexto = if (ColorUtils.calculateLuminance(corFundo) > 0.55) {
                Color.BLACK
            } else {
                Color.WHITE
            }

            val isDark = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            val logoRes = resolveOperadoraLogo(conexao.operadora, isDark)
            val density = ctx.resources.displayMetrics.density

            val wrapper = LayoutInflater.from(ctx)
                .inflate(R.layout.item_badge_transferencia, parent, false)
            val pill = wrapper.findViewById<View>(R.id.layout_badge_pill)
            val imgOperadora = wrapper.findViewById<ImageView>(R.id.img_badge_operadora)
            val tvNumero = wrapper.findViewById<TextView>(R.id.tv_badge_numero)

            pill.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 10f * density
                setColor(Color.TRANSPARENT)
                setStroke((1 * density).toInt(), ColorUtils.setAlphaComponent(borderTintColor, 95))
            }

            if (logoRes != null) {
                imgOperadora.setImageResource(logoRes)
                imgOperadora.visibility = View.VISIBLE
            } else {
                imgOperadora.visibility = View.GONE
            }

            tvNumero.text = numero
            tvNumero.setTextColor(corTexto)
            tvNumero.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 7f * density
                setColor(corFundo)
            }

            wrapper.contentDescription = ctx.getString(
                R.string.desc_conexao_linha,
                conexao.nomeLinha ?: "Linha $numero"
            )
            wrapper.setOnClickListener { onTransferLineClick(codigoLinha) }
            return wrapper
        }

        private fun criarBadgeServico(
            ctx: android.content.Context,
            parent: ViewGroup,
            conexao: Conexao,
            tintColor: Int
        ): View {
            val tipo = conexao.tipo.orEmpty().lowercase()
            val iconeNome = conexao.icone.orEmpty()
            val iconeLower = iconeNome.lowercase()
            val assetDrawable = carregarIconeAsset(ctx, iconeNome)

            val fallbackIconRes = when {
                tipo.contains("aeroporto") || iconeLower.contains("aeroporto") -> R.drawable.ic_flight
                iconeLower.contains("expresso") -> R.drawable.ic_train
                else -> R.drawable.ic_directions_bus
            }

            val density = ctx.resources.displayMetrics.density
            val pill = LayoutInflater.from(ctx)
                .inflate(R.layout.item_badge_servico, parent, false)
            val imgIcone = pill.findViewById<ImageView>(R.id.img_servico_icone)
            val tvNome = pill.findViewById<TextView>(R.id.tv_servico_nome)

            pill.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 10f * density
                setColor(Color.TRANSPARENT)
                setStroke((1 * density).toInt(), ColorUtils.setAlphaComponent(tintColor, 95))
            }

            if (assetDrawable != null) {
                imgIcone.setImageDrawable(assetDrawable)
                imgIcone.imageTintList = null
            } else {
                imgIcone.setImageResource(fallbackIconRes)
                imgIcone.imageTintList = android.content.res.ColorStateList.valueOf(tintColor)
            }

            tvNome.text = conexao.nome ?: conexao.tipo.orEmpty()
            return pill
        }
    }

    companion object {
        private val iconCache = mutableMapOf<String, android.graphics.Bitmap?>()

        private fun carregarIconeAsset(ctx: android.content.Context, fileName: String): Drawable? {
            val safeName = fileName.trim()
            if (safeName.isEmpty() || safeName.contains("/") || safeName.contains("..")) return null
            val bitmap = if (iconCache.containsKey(safeName)) {
                iconCache[safeName]
            } else {
                val decoded = try {
                    ctx.applicationContext.assets.open("icones/$safeName").use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                } catch (_: Exception) {
                    null
                }
                iconCache[safeName] = decoded
                decoded
            }
            return bitmap?.let {
                BitmapDrawable(ctx.resources, it).apply { setFilterBitmap(true) }
            }
        }
    }
}
