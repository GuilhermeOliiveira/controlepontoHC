package com.example.meuprojeto

import com.example.meuprojeto.data.PendingSyncQueue
import com.example.meuprojeto.ui.PontoViewModel
import org.junit.Assert.assertEquals
import org.junit.Test

class PendingSyncVisibilityTest {
    @Test
    fun inFlightSyncDoesNotShowPendingBannerWhileUploadingOnline() {
        val queue = PendingSyncQueue(
            pendingMonths = setOf("2026-12"),
            pendingVacations = true,
            pendingDefaults = true
        )

        // Enquanto todos os envios estiverem ativos em segundo plano (online), nada aparece no banner
        assertEquals(
            0,
            PontoViewModel.visiblePendingCount(
                queue = queue,
                inFlightKeys = setOf("month:2026-12", "vacations", "defaults")
            )
        )

        // Se apenas o mês ainda estiver enviando, apenas férias e defaults falhos/offline ficam visíveis
        assertEquals(
            2,
            PontoViewModel.visiblePendingCount(
                queue = queue,
                inFlightKeys = setOf("month:2026-12")
            )
        )
    }

    @Test
    fun offlineOrFailedPendingChangesRemainVisible() {
        val queue = PendingSyncQueue(
            pendingMonths = setOf("2026-11", "2026-12"),
            pendingVacations = false,
            pendingDefaults = true
        )

        assertEquals(
            3,
            PontoViewModel.visiblePendingCount(queue = queue, inFlightKeys = emptySet())
        )
        assertEquals(
            0,
            PontoViewModel.visiblePendingCount(queue = PendingSyncQueue(), inFlightKeys = setOf("month:2026-12"))
        )
    }
}
