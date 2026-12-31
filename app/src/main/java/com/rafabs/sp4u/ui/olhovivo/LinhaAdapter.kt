package com.rafabs.sp4u.ui.olhovivo

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.rafabs.sp4u.R
import com.rafabs.sp4u.model.LinhaBusca

class LinhaAdapter(
    private var linhas: List<LinhaBusca>,
    private val onClick: (LinhaBusca) -> Unit
) : RecyclerView.Adapter<LinhaAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val txtLetreiro: TextView = view.findViewById(R.id.txtLetreiro)
        val txtDestino: TextView = view.findViewById(R.id.txtDestino)
        val txtSentidoTipo: TextView = view.findViewById(R.id.txtSentidoTipo)
        val ivBusIcon: ImageView = view.findViewById(R.id.ivBusIcon)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_linha, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val linha = linhas[position]
        holder.txtLetreiro.text = linha.codigoCompleto ?: linha.lt
        val destino = if (linha.sl == 1) linha.tp else linha.ts
        holder.txtDestino.text = "→ $destino"
        holder.txtSentidoTipo.text = if (linha.sl == 1) "Sentido Ida" else "Sentido Volta"

        // Cores personalizadas baseadas no GTFS (routes.txt - route_color / route_text_color)
        val corDefault = ContextCompat.getColor(holder.itemView.context, R.color.sp_red)
        val corBg = try {
            if (!linha.color.isNullOrBlank()) {
                val hex = linha.color.trim().removePrefix("#")
                Color.parseColor("#$hex")
            } else {
                corDefault
            }
        } catch (_: Exception) {
            corDefault
        }

        val corTexto = try {
            if (!linha.textColor.isNullOrBlank()) {
                val hex = linha.textColor.trim().removePrefix("#")
                Color.parseColor("#$hex")
            } else {
                Color.WHITE
            }
        } catch (_: Exception) {
            Color.WHITE
        }

        // Fundo arredondado com a cor oficial da rota
        val badgeDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 8f * holder.itemView.resources.displayMetrics.density
            setColor(corBg)
        }
        holder.txtLetreiro.background = badgeDrawable
        holder.txtLetreiro.setTextColor(corTexto)

        // Tint no ícone de ônibus para combinar com a identidade visual da linha
        holder.ivBusIcon.imageTintList = ColorStateList.valueOf(corBg)

        holder.itemView.setOnClickListener {
            Log.d("OLHO_VIVO", "Linha clicada: ${linha.cl}")
            onClick(linha)
        }
    }

    override fun getItemCount() = linhas.size

    fun atualizarLinhas(novasLinhas: List<LinhaBusca>) {
        this.linhas = novasLinhas
        notifyDataSetChanged()
    }
}