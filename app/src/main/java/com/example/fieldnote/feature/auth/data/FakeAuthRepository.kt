package com.example.fieldnote.feature.auth.data

import com.parse.Parse
import com.parse.ParseUser
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

class FakeAuthRepository {
//    suspend fun signIn(email: String, password: String): Boolean {
//        delay(2000.milliseconds)
//        return email.equals("test@test.com",ignoreCase = true) && password.equals("test",ignoreCase = false)
//    }

    suspend fun signIn(email: String, password: String): ParseUser {
        return ParseUser.logIn(email,password)
    }
}