package com.glasser.android.core.common

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Instant

@Module
@InstallIn(SingletonComponent::class)
object RelojModule {

    /** Reloj real. Se inyecta como función para que los tests pasen un instante fijo. */
    @Provides
    fun reloj(): () -> Instant = Instant::now
}
