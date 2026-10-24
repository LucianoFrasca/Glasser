package com.glasser.android.testutil

import com.glasser.android.core.datastore.CifradorAesGcm
import com.glasser.android.core.sync.CifradorDeCola
import javax.crypto.SecretKey

/** Cifrador de la cola con una clave de la JVM ([claveDePrueba]) en vez de la del Android Keystore. */
fun cifradorDeColaDePrueba(clave: SecretKey = claveDePrueba()): CifradorDeCola = CifradorDeCola(CifradorAesGcm { clave })
