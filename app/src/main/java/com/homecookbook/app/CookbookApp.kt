package com.homecookbook.app

import android.app.Application

class CookbookApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.seedIngredients()
    }
}
