package com.empuci.schoolmgt

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.empuci.schoolmgt.di.initKoin
import com.empuci.schoolmgt.core.ui.theme.initAppNightMode

import com.empuci.schoolmgt.core.security.AndroidSecureSessionStore
import com.empuci.schoolmgt.core.network.SchoolApiConfig


class MainActivity : ComponentActivity() {
    override fun onCreate(
        savedInstanceState: Bundle?
    ) {


        super.onCreate(savedInstanceState)

        // Make the launch screen follow the mode chosen inside the app (Android 12+).
        initAppNightMode(applicationContext)

        SchoolApiConfig.configure(BuildConfig.API_BASE_URL)

        initKoin(
            sessionStore = AndroidSecureSessionStore(
                applicationContext
            )
        )



        setContent {

            App()

        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}