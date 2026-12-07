// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.widget

import android.content.Intent
import android.widget.RemoteViewsService

class AgendaListWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return AgendaListRemoteViewsFactory(applicationContext)
    }
}
