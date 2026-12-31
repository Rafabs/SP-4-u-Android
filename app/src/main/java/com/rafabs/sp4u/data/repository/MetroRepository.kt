package com.rafabs.sp4u.data.repository

import com.rafabs.sp4u.BuildConfig
import com.rafabs.sp4u.data.model.Status
import com.rafabs.sp4u.data.remote.RetrofitClient
import org.json.JSONObject
import retrofit2.HttpException

class MetroRepository {

    private val codigoApiParaLocal = mapOf(
        "1"  to "L01",
        "2"  to "L02",
        "3"  to "L03",
        "4"  to "L04",
        "5"  to "L05",
        "6"  to "L06",
        "7"  to "L07",
        "8"  to "L08",
        "9"  to "L09",
        "10" to "L10",
        "11" to "L11",
        "12" to "L12",
        "13" to "L13",
        "15" to "L15",
        "17" to "L17"
    )

    suspend fun getStatusLinhas(): Result<Map<String, Status>> {
        if (BuildConfig.CCM_TOKEN.isBlank()) {
            return Result.failure(Exception("Chave CCM_TOKEN nao configurada no .env."))
        }
        return try {
            val response = RetrofitClient.api.getStatus()
            val statusMap = response.empresas
                .flatMap { it.linhas }
                .mapNotNull { dto ->
                    val codigoLocal = codigoApiParaLocal[dto.codigo] ?: return@mapNotNull null
                    codigoLocal to Status(
                        situacao = dto.status.situacao,
                        classificacao = dto.status.classificacao,
                        descricao = dto.status.descricao,
                        atualizadoHa = dto.status.atualizadoHa
                    )
                }
                .toMap()
            Result.success(statusMap)
        } catch (e: HttpException) {
            when (e.code()) {
                401 -> Result.failure(Exception("Chave de API invalida ou expirada."))
                403 -> Result.failure(Exception(extrairMensagem403(e)))
                429 -> Result.failure(Exception("Limite de requisicoes atingido. Tente em 5 minutos."))
                else -> Result.failure(Exception("Erro HTTP: ${e.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Falha de conexao."))
        }
    }

    private fun extrairMensagem403(e: HttpException): String {
        val rawBody = try {
            e.response()?.errorBody()?.string().orEmpty()
        } catch (_: Exception) {
            ""
        }
        if (rawBody.isNotBlank()) {
            try {
                val msg = JSONObject(rawBody).optString("message").trim()
                if (msg.isNotEmpty()) return msg
            } catch (_: Exception) {
                // Non-JSON error body (e.g., nginx HTML 403)
            }
        }
        return "Acesso negado pelo servidor (403)."
    }
}