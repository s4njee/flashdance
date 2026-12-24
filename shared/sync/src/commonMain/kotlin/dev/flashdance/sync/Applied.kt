package dev.flashdance.sync

import kotlinx.serialization.Serializable

/** One device's batch of changes. Each device numbers its own from 1. */
data class Batch(
    val device: Long,
    val number: Int,
)

/**
 * Which batches a collection holds. They are remembered one by one, because a listing that lags may show
 * the fifth before the fourth; those without a gap are only written shorter.
 */
@Serializable
data class Applied(
    private val devices: Map<Long, Numbers> = emptyMap(),
) {
    @Serializable
    data class Numbers(
        val upTo: Int = 0,
        val more: Set<Int> = emptySet(),
    ) {
        operator fun contains(number: Int) = number <= upTo || number in more

        fun with(other: Numbers): Numbers {
            var top = maxOf(upTo, other.upTo)
            val rest = (more + other.more).filterTo(mutableSetOf()) { it > top }
            while (rest.remove(top + 1)) top++
            return Numbers(top, rest)
        }

        fun without(other: Numbers): List<Int> =
            ((other.upTo + 1)..upTo).filter { it !in other } + more.filter { it !in other }
    }

    operator fun contains(batch: Batch) = devices[batch.device]?.contains(batch.number) == true

    operator fun plus(batch: Batch) = this + Applied(mapOf(batch.device to Numbers(0, setOf(batch.number))))

    operator fun plus(other: Applied): Applied =
        Applied(
            (devices.keys + other.devices.keys).associateWith {
                (devices[it] ?: Numbers()).with(other.devices[it] ?: Numbers())
            },
        )

    /** What this holds and [other] does not. */
    operator fun minus(other: Applied): List<Batch> =
        devices.flatMap { (device, numbers) ->
            numbers.without(other.devices[device] ?: Numbers()).map { Batch(device, it) }
        }

    /** The number for the next batch of [device], which sends its own in order. */
    fun next(device: Long): Int = (devices[device]?.upTo ?: 0) + 1
}
