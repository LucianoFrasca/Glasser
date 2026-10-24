package com.glasser.android.core.common

import javax.inject.Qualifier

/**
 * `CoroutineScope` que vive lo que vive el proceso, para trabajo que no pertenece a ninguna
 * pantalla (por ejemplo, programar la sincronización al abrir la app). Se inyecta para que los tests
 * pasen el suyo.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AlcanceDeApp
