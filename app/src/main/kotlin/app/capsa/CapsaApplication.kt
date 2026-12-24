package app.capsa

import android.app.Application
import app.capsa.core.database.CapsaDatabase
import app.capsa.core.database.CapsaRepository
import app.capsa.core.database.ThemePreferencesStore
import app.capsa.core.security.PreImportSecurityGate
import app.capsa.source.local.LocalFileImporter
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.module

class CapsaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@CapsaApplication)
            modules(capsaAppModule)
        }
    }
}

val capsaAppModule = module {
    single { CapsaDatabase.create(androidContext()) }
    single { ThemePreferencesStore(androidContext()) }
    single { CapsaRepository(get(), get()) { CapsaDatabase.createInMemory(androidContext()) } }
    single { PreImportSecurityGate() }
    single { LocalFileImporter(get()) }
}
