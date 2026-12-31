package com.rafabs.sp4u.data.repository

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.rafabs.sp4u.data.model.LinhaDetalhe

object EstacoesRepository {

    @Volatile
    private var cache: Map<String, LinhaDetalhe>? = null

    fun carregarLinhas(context: Context): Map<String, LinhaDetalhe> {
        cache?.let { return it }
        synchronized(this) {
            cache?.let { return it }
            val json = context.applicationContext.assets
                .open("linhas.json")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }

            val type = object : TypeToken<Map<String, LinhaDetalhe>>() {}.type
            val rawMap: Map<String, LinhaDetalhe> = Gson().fromJson(json, type) ?: emptyMap()

            val normalized = rawMap.mapValues { (codigo, detalhe) ->
                val estacoesLimpos = detalhe.estacoes.map { estacao ->
                    val conexoesNormalizadas = estacao.conexoes.map { conexao ->
                        if (conexao.isLinha) {
                            val alvo = rawMap[conexao.linha]
                            conexao.copy(
                                cor = alvo?.cor ?: conexao.cor,
                                operadora = alvo?.operadora ?: conexao.operadora,
                                nomeLinha = alvo?.nome ?: conexao.nomeLinha
                            )
                        } else {
                            conexao
                        }
                    }
                    estacao.copy(
                        nomePrincipal = estacao.nomePrincipal.trim(),
                        nomeSecundario = estacao.nomeSecundario?.trim()?.takeIf { it.isNotEmpty() },
                        tag = estacao.tag.trim(),
                        conexoes = conexoesNormalizadas
                    )
                }
                detalhe.copy(
                    codigo = codigo,
                    estacoes = estacoesLimpos
                )
            }
            cache = normalized
            return normalized
        }
    }

    fun getLinhaDetalhe(context: Context, codigo: String): LinhaDetalhe? {
        return carregarLinhas(context)[codigo]
    }
}
