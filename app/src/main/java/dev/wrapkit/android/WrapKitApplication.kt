package dev.wrapkit.android

import android.app.Application
import android.content.Context
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.wrapkit.core.catalog.ToolRegistry
import dev.wrapkit.core.security.EphemeralWorkspaceManager
import dev.wrapkit.engines.platform.PlatformEngines
import dev.wrapkit.engines.pure.PureEngines
import javax.inject.Inject
import javax.inject.Singleton

@HiltAndroidApp
class WrapKitApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workspaceManager: EphemeralWorkspaceManager

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        workspaceManager.sweepStaleTempFiles()
        workspaceManager.registerLifecycleSweep()
    }
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideEphemeralWorkspaceManager(
        @ApplicationContext context: Context,
    ): EphemeralWorkspaceManager = EphemeralWorkspaceManager(context)

    @Provides
    @Singleton
    fun provideToolRegistry(
        @ApplicationContext context: Context,
    ): ToolRegistry = ToolRegistry(PureEngines.all() + PlatformEngines.all(context))
}
