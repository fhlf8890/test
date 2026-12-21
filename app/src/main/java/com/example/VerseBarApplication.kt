package com.example

import android.app.Application
import com.example.media.PlaybackCoordinator

class VerseBarApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        PlaybackCoordinator.getInstance(this)
    }
}
