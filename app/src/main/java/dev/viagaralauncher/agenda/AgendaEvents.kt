// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AgendaLaunchRequest(
    val openSheet: Boolean = false,
    val openCreateTask: Boolean = false,
)

object AgendaEvents {
    private val _request = MutableStateFlow(AgendaLaunchRequest())
    val request: StateFlow<AgendaLaunchRequest> = _request.asStateFlow()

    fun openAgenda(createTask: Boolean = false) {
        _request.value = AgendaLaunchRequest(openSheet = true, openCreateTask = createTask)
    }

    fun consume() {
        _request.value = AgendaLaunchRequest()
    }
}
