package com.example.fieldnote

import android.app.Application
import android.util.Log
import com.parse.Parse

class FieldNoteApp: Application() {

    override fun onCreate() {
        super.onCreate()

        Parse.initialize(
            Parse.Configuration.Builder(applicationContext)
                .applicationId(getString(R.string.parse_app_id))
                .clientKey(getString(R.string.parse_client_key))
                .server("https://parseapi.back4app.com/")
                .build()
        )
        Log.d("FieldNoteParse", "Parse initialized in Application")
    }

}