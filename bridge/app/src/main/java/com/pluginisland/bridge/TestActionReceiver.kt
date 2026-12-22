package com.pluginisland.bridge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Receives the Test Card's background Pause/Resume and Cancel actions. */
class TestActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            TestCardController.ACTION_TOGGLE_PAUSE,
            TestCardController.ACTION_CANCEL,
            -> TestCardController.onAction(context, intent.action)
        }
    }
}
