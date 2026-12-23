package com.imtrinity94.rubbleguard

import android.app.Application
import com.google.android.gms.games.PlayGamesSdk

class RubbleGuardApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (getString(R.string.app_id).isNotBlank()) PlayGamesSdk.initialize(this)
    }
}
