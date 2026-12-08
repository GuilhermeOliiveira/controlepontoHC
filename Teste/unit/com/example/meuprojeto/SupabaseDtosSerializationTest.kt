package com.example.meuprojeto

import com.example.meuprojeto.data.CloudDayTypeCodec
import com.example.meuprojeto.data.DayType
import com.example.meuprojeto.data.ProfileRow
import com.example.meuprojeto.data.SupabaseClientProvider
import com.example.meuprojeto.data.TimeRecordRow
import com.example.meuprojeto.data.VacationRow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseDtosSerializationTest {
    private val json = SupabaseClientProvider.postgrestJson

    @Test
    fun timeRecordRowAlwaysEncodesNonNullDefaultsAndExplicitNulls() {
        val removedHolidayRow = TimeRecordRow(
            id = "u1_2026_11_20",
            userId = "u1",
            year = 2026,
            month = 11,
            day = 20,
            entrada = null,
            almocoInicio = null,
            almocoFim = null,
            saida = null,
            dayType = CloudDayTypeCodec.encode(DayType.NORMAL, ignoreAutoHoliday = true),
            observacao = ""
        )
        val workedRow = TimeRecordRow(
            id = "u1_2026_11_21",
            userId = "u1",
            year = 2026,
            month = 11,
            day = 21,
            entrada = "08:00",
            almocoInicio = "11:00",
            almocoFim = "12:00",
            saida = "17:00",
            dayType = DayType.NORMAL.name,
            observacao = ""
        )

        val batchJson = json.parseToJsonElement(json.encodeToString(listOf(removedHolidayRow, workedRow))).jsonArray
        val obj0 = batchJson[0].jsonObject
        val obj1 = batchJson[1].jsonObject

        // Todos os objetos do lote devem ter exatamente o mesmo conjunto de chaves (requisito do PostgREST)
        assertEquals(obj0.keys, obj1.keys)

        // Campos NOT NULL nunca podem ser omitidos nem serializados como null
        assertEquals(JsonPrimitive(""), obj0["observacao"])
        assertEquals(JsonPrimitive("NORMAL_NO_HOLIDAY"), obj0["day_type"])
        assertEquals(JsonNull, obj0["entrada"])
        assertEquals(JsonNull, obj0["saida"])

        assertEquals(JsonPrimitive(""), obj1["observacao"])
        assertEquals(JsonPrimitive("NORMAL"), obj1["day_type"])
        assertEquals(JsonPrimitive("08:00"), obj1["entrada"])
    }

    @Test
    fun vacationAndProfileRowsAlwaysEncodeDefaultColumns() {
        val vacation = VacationRow(
            id = "v1",
            userId = "u1",
            startDate = "2026-12-10",
            endDate = "2026-12-20"
        )
        val vacObj = json.parseToJsonElement(json.encodeToString(vacation)).jsonObject
        assertEquals(JsonPrimitive(0), vacObj["sell_days"])
        assertEquals(JsonPrimitive("PLANEJADA"), vacObj["status"])
        assertEquals(JsonPrimitive(""), vacObj["notes"])

        val profile = ProfileRow(id = "u1")
        val profObj = json.parseToJsonElement(json.encodeToString(profile)).jsonObject
        assertTrue(profObj.containsKey("full_name"))
        assertTrue(profObj.containsKey("cpf"))
        assertTrue(profObj.containsKey("email"))
        assertEquals(JsonPrimitive("08:00"), profObj["default_entrada"])
        assertEquals(JsonPrimitive(30), profObj["annual_vacation_days"])
    }
}
