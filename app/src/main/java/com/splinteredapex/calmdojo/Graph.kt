package com.splinteredapex.calmdojo

import android.content.Context
import com.splinteredapex.calmdojo.data.CookieVault
import com.splinteredapex.calmdojo.data.DojoApi
import com.splinteredapex.calmdojo.data.Repository
import com.splinteredapex.calmdojo.data.Settings

/** Tiny manual DI container. */
object Graph {
    lateinit var vault: CookieVault; private set
    lateinit var api: DojoApi; private set
    lateinit var settings: Settings; private set
    lateinit var repo: Repository; private set

    fun init(context: Context) {
        val app = context.applicationContext
        vault = CookieVault(app)
        api = DojoApi(vault)
        settings = Settings(app)
        repo = Repository(app, api, vault, settings)
    }
}
