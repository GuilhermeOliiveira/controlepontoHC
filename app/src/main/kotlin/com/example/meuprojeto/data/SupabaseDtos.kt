package com.example.meuprojeto.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProfileRow(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    val cpf: String = "",
    val email: String = "",
    @SerialName("default_entrada") val defaultEntrada: String = "08:00",
    @SerialName("default_almoco_inicio") val defaultAlmocoInicio: String = "11:00",
    @SerialName("default_almoco_fim") val defaultAlmocoFim: String = "12:00",
    @SerialName("default_saida") val defaultSaida: String = "17:00",
    @SerialName("annual_vacation_days") val annualVacationDays: Int = 30
)

@Serializable
data class TimeRecordRow(
    val id: String,
    @SerialName("user_id") val userId: String,
    val year: Int,
    val month: Int,
    val day: Int,
    val entrada: String? = null,
    @SerialName("almoco_inicio") val almocoInicio: String? = null,
    @SerialName("almoco_fim") val almocoFim: String? = null,
    val saida: String? = null,
    @SerialName("day_type") val dayType: String = DayType.NORMAL.name,
    val observacao: String = ""
)

@Serializable
data class VacationRow(
    val id: String,
    @SerialName("user_id") val userId: String,
    @SerialName("start_date") val startDate: String,
    @SerialName("end_date") val endDate: String,
    @SerialName("sell_days") val sellDays: Int = 0,
    val status: String = VacationStatus.PLANEJADA.name,
    val notes: String = ""
)
