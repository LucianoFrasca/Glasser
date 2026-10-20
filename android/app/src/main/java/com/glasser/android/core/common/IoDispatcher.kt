package com.glasser.android.core.common

import javax.inject.Qualifier

/**
 * Dispatcher para IO (disco, Keystore). Se inyecta en lugar de usar `Dispatchers.IO` directo,
 * así los tests pueden pasar el suyo.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher
