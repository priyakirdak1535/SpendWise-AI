package com.spendwise.ai

import android.app.Application
import com.spendwise.ai.data.AppContainer
import com.spendwise.ai.data.RealAppContainer

class SpendWiseApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = RealAppContainer(this)
    }
}
