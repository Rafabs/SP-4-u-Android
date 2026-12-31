package com.rafabs.sp4u.data.model

import com.google.gson.annotations.SerializedName

data class LinhaDetalhe(
    val codigo: String = "",
    val nome: String = "",
    val cor: String = "#888888",
    val operadora: String = "",
    val bifurcacaoEm: String? = null,
    val estacoes: List<Estacao> = emptyList()
)

data class Estacao(
    val nomePrincipal: String = "",
    val nomeSecundario: String? = null,
    val destaqueSecundario: Boolean = false,
    @SerializedName("acesso_livre")
    val acessoLivre: Boolean = false,
    val tag: String = "",
    val conexoes: List<Conexao> = emptyList()
) {
    val temTransferenciaLinha: Boolean
        get() = conexoes.any { it.isLinha }

    val temConexoes: Boolean
        get() = conexoes.isNotEmpty()
}

data class Conexao(
    val linha: String? = null,
    val cor: String? = null,
    val operadora: String? = null,
    @SerializedName("nome-linha")
    val nomeLinha: String? = null,
    val tipo: String? = null,
    val nome: String? = null,
    val icone: String? = null
) {
    val isLinha: Boolean
        get() = !linha.isNullOrBlank()
}
