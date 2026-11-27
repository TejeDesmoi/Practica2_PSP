package es.dam.psp.ut2.practicas

import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.measureTime

/**
 * Práctica 2 · Banco concurrente. Código de partida: sigue los TODO (letras del enunciado).
 *
 * Apuntes UT-2, apartados 5 (condición de carrera), 6.1 (synchronized y ReentrantLock) y
 * 6.2 (interbloqueo y volcado de hilos).
 * Ejecutar: ▶ junto a `main`. Muestra el total inicial, el final y el tiempo. Si haces una
 * función por versión, elige cuál usar con un argumento del programa
 * (Run > Edit Configurations > Program arguments) y léelo en `main(args: Array<String>)`.
 *
 * 10 cuentas con 1000 € cada una. 8 hilos hacen transferencias aleatorias entre ellas.
 * El dinero total (10 000 €) debe mantenerse siempre: las transferencias solo lo mueven.
 * Sigue los apartados del enunciado: este código tiene un defecto de concurrencia a propósito.
 */

// TODO d: añade a cada cuenta su propio ReentrantLock (val lock = ReentrantLock()).
class Cuenta(val id: Int, var saldo: Long) {
    val lock = ReentrantLock()
}

class Banco(nCuentas: Int, saldoInicial: Long) {
    val cuentas = List(nCuentas) { Cuenta(it, saldoInicial) }

    /**
     * Mueve [cantidad] de [origen] a [destino] si hay saldo suficiente. SIN PROTEGER.
     * TODO b: versión que bloquea origen y dentro destino (synchronized anidados).
     * TODO c: versión que bloquea siempre primero la cuenta de menor id.
     * TODO d: versión con lock() del origen y tryLock() del destino; si falla, suelta y reintenta.
     */
    fun transferir(origen: Cuenta, destino: Cuenta, cantidad: Long) {
        if (origen.saldo >= cantidad) {
            origen.saldo -= cantidad
            destino.saldo += cantidad
        }
    }

    fun transferirSynchronized(origen: Cuenta, destino: Cuenta, cantidad: Long) {
        synchronized(origen) {
            synchronized(destino) {
                if (origen.saldo >= cantidad) {
                    origen.saldo -= cantidad
                    destino.saldo += cantidad
                }
            }
        }
    }

    fun transferirOrdenada(origen: Cuenta, destino: Cuenta, cantidad: Long) {
        val primera = if (origen.id < destino.id) origen else destino
        val segunda = if (origen.id < destino.id) destino else origen
        synchronized(primera) {
            synchronized(segunda) {
                if (origen.saldo >= cantidad) {
                    origen.saldo -= cantidad
                    destino.saldo += cantidad
                }
            }
        }
    }

    fun transferirTryLock(origen: Cuenta, destino: Cuenta, cantidad: Long) {
        while (true) {
            origen.lock.lock()
            try {
                if (destino.lock.tryLock()) {
                    try {
                        if (origen.saldo >= cantidad) {
                            origen.saldo -= cantidad
                            destino.saldo += cantidad
                        }
                        return
                    } finally {
                        destino.lock.unlock()
                    }
                }
            } finally {
                origen.lock.unlock()
            }
        }
    }

    fun total(): Long = cuentas.sumOf { it.saldo }
}

const val HILOS_BANCO = 8
const val OPERACIONES = 200_000

fun main(args: Array<String>) {
    val version = args.firstOrNull() ?: "sin-proteger"
    if (version == "tabla") {
        imprimirTabla()
        return
    }
    val banco = Banco(10, 1000)
    println("Total inicial: ${banco.total()} €")

    val tiempo = medir(banco, version)

    println("Total final:   ${banco.total()} €   (tiempo: $tiempo)")
}

// TODO a · versión sin proteger, 3 ejecuciones (total inicial 10000 €); totales finales observados en esta máquina:
//   Ejecución 1: 148 € · Ejecución 2: 914 € · Ejecución 3: 3766 €
// Total final distinto en cada ejecución y ≠ 10000 €: se pierde dinero por condición de carrera.

private fun transferenciaPara(banco: Banco, version: String): (Cuenta, Cuenta, Long) -> Unit = when (version) {
    "synchronized" -> banco::transferirSynchronized
    "ordenada" -> banco::transferirOrdenada
    "trylock" -> banco::transferirTryLock
    else -> banco::transferir
}

private fun medir(banco: Banco, version: String): Duration {
    val transferencia = transferenciaPara(banco, version)
    return measureTime {
        List(HILOS_BANCO) {
            thread {
                repeat(OPERACIONES) {
                    val o = banco.cuentas.random()
                    var d = banco.cuentas.random()
                    while (d === o) d = banco.cuentas.random()   // origen y destino distintos
                    transferencia(o, d, Random.nextLong(1, 50))
                }
            }
        }.forEach { it.join() }
    }
}

private fun ejecutar(version: String): Pair<Long, Duration> {
    val banco = Banco(10, 1000)
    val tiempo = medir(banco, version)
    return banco.total() to tiempo
}

private fun imprimirTabla() {
    println("Total inicial: 10000 €")
    println()
    println("| Versión | Total final | ¿Conserva 10000 €? | Tiempo |")
    println("|---|---|---|---|")
    repeat(3) { n ->
        val (total, tiempo) = ejecutar("sin-proteger")
        println("| sin-proteger (ejecución ${n + 1}) | $total € | ${total == 10_000L} | $tiempo |")
    }
    listOf("ordenada", "trylock").forEach { version ->
        val (total, tiempo) = ejecutar(version)
        println("| $version | $total € | ${total == 10_000L} | $tiempo |")
    }
}
