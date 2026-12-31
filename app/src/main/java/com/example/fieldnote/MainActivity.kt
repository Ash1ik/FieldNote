package com.example.fieldnote

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import com.example.fieldnote.feature.auth.login.LoginFragment
import com.example.fieldnote.feature.report.ui.reports.ReportViewModel
import com.example.fieldnote.feature.report.ui.reports.ReportsFragment
import com.parse.ParseUser

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val isSignedIn = !ParseUser.getCurrentUser()?.sessionToken.isNullOrBlank()
        if (isSignedIn) {
            ViewModelProvider(this)[ReportViewModel::class.java].fetchReports()
        }

        val firstScreen = if (isSignedIn) {
            ReportsFragment()
        } else {
            LoginFragment()
        }

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .setReorderingAllowed(true)
                .add(R.id.fragment_host, firstScreen)
                .commit()
        }
    }
}
