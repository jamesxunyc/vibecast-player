package com.cartune.player.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator

class DiscoCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator {
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    }

    override fun onCreateSession(): Session {
        return DiscoCarSession()
    }
}

class DiscoCarSession : Session() {
    override fun onCreateScreen(intent: Intent) = DiscoCarScreen(carContext)
}
