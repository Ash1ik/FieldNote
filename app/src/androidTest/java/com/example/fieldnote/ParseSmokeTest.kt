package com.example.fieldnote

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.parse.Parse
import com.parse.ParseACL
import com.parse.ParseObject
import com.parse.ParseQuery
import com.parse.ParseUser
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ParseSmokeTest {

    private val applicationId = "NOmmMSzyUZCPLIWnj4hlPJqevBgGNGSiEpfjqdEy"
    private val clientKey = "O3Ka0vZyqzVBrIVy1FwhhxymiYwWQU85Sk8J9qnX"

    @Test
    fun savesAndReadsReport() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        Parse.initialize(
            Parse.Configuration.Builder(context)
                .applicationId(applicationId)
                .clientKey(clientKey)
                .server("https://parseapi.back4app.com/")
                .build()
        )

        val user = ParseUser.logIn("fieldnote_test", "test")
        try {
            val report = ParseObject("Report").apply {
                put("submissionId", UUID.randomUUID().toString())
                put("title", "Line 3 motor stopped")
                put("location", "Factory A")
                put("description", "SDK smoke test only")
                acl = ParseACL(user)
            }
            report.save()
            val id = checkNotNull(report.objectId)
            val saved = ParseQuery.getQuery<ParseObject>("Report").get(id)
            assertEquals("Line 3 motor stopped", saved.getString("title"))
            Log.d("FieldNoteParse", "Saved and read report: $id")
        } finally {
            ParseUser.logOut()
        }
    }

    @Test
    fun signInForWorkerTest() {
        ParseUser.logIn("fieldnote_test", "test")
    }
}