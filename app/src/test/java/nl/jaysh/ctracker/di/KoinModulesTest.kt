package nl.jaysh.ctracker.di

import android.app.Application
import android.content.Context
import androidx.lifecycle.SavedStateHandle
import org.junit.jupiter.api.Test
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.test.verify.verify

@OptIn(KoinExperimentalAPI::class)
class KoinModulesTest {

    @Test
    fun `given the app module, when its graph is verified, then every constructor dependency has a definition`() {
        appModule.verify(extraTypes = listOf(Context::class, Application::class, SavedStateHandle::class))
    }
}
