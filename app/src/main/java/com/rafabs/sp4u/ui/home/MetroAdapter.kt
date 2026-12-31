package com.rafabs.sp4u.ui.home

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.toColorInt
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.rafabs.sp4u.R
import com.rafabs.sp4u.data.model.Linha
import com.rafabs.sp4u.databinding.ItemLinhaMetroBinding

internal data class StatusBadgeStyle(
    val backgroundRes: Int,
    val textColor: Int
)

internal fun resolveStatusBadgeStyle(situacao: String): StatusBadgeStyle {
    val situacaoTexto = situacao.lowercase()
    val (badgeRes, textColor) = when {
        situacaoTexto.contains("normal") ||
            situacaoTexto.contains("transitória") ||
            situacaoTexto.contains("transitoria") ||
            situacaoTexto.contains("operacional") -> {
            Pair(R.drawable.badge_status_green, "#00C853")
        }
        situacaoTexto.contains("velocidade") ||
            situacaoTexto.contains("intervalos") ||
            situacaoTexto.contains("parcial") ||
            situacaoTexto.contains("atividade") ||
            situacaoTexto.contains("diferenciada") ||
            situacaoTexto.contains("circulação") ||
            situacaoTexto.contains("impacto") -> {
            Pair(R.drawable.badge_status_yellow, "#FFC107")
        }
        situacaoTexto.contains("paralisada") ||
            situacaoTexto.contains("interrompida") -> {
            Pair(R.drawable.badge_status_red, "#FF3B30")
        }
        else -> Pair(R.drawable.badge_status_gray, "#9E9E9E")
    }
    return StatusBadgeStyle(badgeRes, textColor.toColorInt())
}

internal fun temOcorrenciaAtiva(situacao: String): Boolean {
    val situacaoTexto = situacao.lowercase()
    val ehNormalOuEncerrada = situacaoTexto.contains("normal") ||
        situacaoTexto.contains("transitória") ||
        situacaoTexto.contains("transitoria") ||
        situacaoTexto.contains("encerrada") ||
        situacaoTexto.contains("carregando")

    return !ehNormalOuEncerrada &&
        situacaoTexto.isNotBlank() &&
        situacaoTexto != "sem informação"
}

class MetroAdapter(
    private val onItemClick: (Linha) -> Unit
) : ListAdapter<Linha, MetroAdapter.ViewHolder>(DiffCallback()) {

    class ViewHolder(private val binding: ItemLinhaMetroBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(linha: Linha, onItemClick: (Linha) -> Unit) {
            binding.tvNome.text = linha.nome
            binding.tvEmpresa.text = linha.empresa

            val circle = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                try {
                    setColor(linha.cor.toColorInt())
                } catch (_: Exception) {
                    setColor(Color.GRAY)
                }
            }
            binding.viewCor.background = circle

            val isDark = (binding.root.context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES

            val imagemRes = if (isDark) linha.imagemDark else linha.imagemLight
            if (imagemRes != null) {
                binding.imgLinha.visibility = View.VISIBLE
                binding.imgLinha.setImageResource(imagemRes)
            } else {
                binding.imgLinha.visibility = View.GONE
            }

            val style = resolveStatusBadgeStyle(linha.status.situacao)
            binding.tvStatus.text = linha.status.situacao
            binding.tvStatus.setBackgroundResource(style.backgroundRes)
            binding.tvStatus.setTextColor(style.textColor)

            // Todas as linhas são clicáveis para exibir estações, transferências e status detalhado
            binding.root.setOnClickListener { onItemClick(linha) }
            binding.root.isClickable = true
            binding.root.isFocusable = true
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemLinhaMetroBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position), onItemClick)
    }

    class DiffCallback : DiffUtil.ItemCallback<Linha>() {
        override fun areItemsTheSame(oldItem: Linha, newItem: Linha): Boolean =
            oldItem.codigo == newItem.codigo

        override fun areContentsTheSame(oldItem: Linha, newItem: Linha): Boolean =
            oldItem == newItem
    }
}