package com.homecookbook.app

import android.app.Application

open class CookbookApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = createContainer()
        container.seedIngredients()
    }

    /** The app's dependencies. Tests run a subclass whose App updates never goes online. */
    protected open fun createContainer() = AppContainer(this)
}
