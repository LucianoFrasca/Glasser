package com.glasser.android.core.sync

import com.glasser.android.core.datastore.CifradorAesGcm
import com.glasser.android.core.datastore.ClaveKeystore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SyncModule {

    @Binds
    abstract fun programadorSync(impl: ProgramadorSyncWorkManager): ProgramadorSync

    /** Puede quedar vacío: ninguna funcionalidad está obligada a escuchar el vaciado de la cola (D-170). */
    @Multibinds
    abstract fun alVaciarLaCola(): Set<AlVaciarLaCola>

    companion object {

        /** Con la clave de la cola, distinta de la de la sesión (D-74). */
        @Provides
        @Singleton
        fun cifradorDeCola(): CifradorDeCola =
            CifradorDeCola(CifradorAesGcm { ClaveKeystore.obtenerOCrear(ClaveKeystore.ALIAS_COLA) })
    }
}
