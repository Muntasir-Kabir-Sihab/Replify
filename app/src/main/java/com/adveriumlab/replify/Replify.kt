package com.adveriumlab.replify

import android.app.Application
import android.content.Context
import com.adveriumlab.replify.capture.Capture
import com.adveriumlab.replify.data.Api
import com.adveriumlab.replify.data.Store
import com.adveriumlab.replify.data.Updater

/** One shared Store, Api and Capture for the screens and the background services. */
object Replify {
    lateinit var store: Store
        private set
    lateinit var api: Api
        private set
    lateinit var capture: Capture
        private set
    lateinit var updater: Updater
        private set

    private var ready = false

    @Synchronized
    fun init(context: Context) {
        if (ready) return
        val app = context.applicationContext
        store = Store(app)
        api = Api(store)
        capture = Capture(app, store, api)
        updater = Updater(app, store)
        ready = true
    }
}

class ReplifyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Replify.init(this)
    }
}
