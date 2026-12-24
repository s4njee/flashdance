package dev.flashdance.core

import kotlin.time.Instant

/**
 * When and where a row last changed, on a hybrid logical clock. Stamps order the same way on every
 * device even when their clocks disagree, and the later one wins a merge.
 */
data class Stamp(
    /** 48 bits of milliseconds since 1970, then a 16-bit counter. */
    val time: Long,
    /** The device that made the change; settles equal times. */
    val device: Long,
) : Comparable<Stamp> {
    override fun compareTo(other: Stamp): Int = compareValuesBy(this, other, Stamp::time, Stamp::device)

    val instant: Instant get() = Instant.fromEpochMilliseconds(time shr COUNTER_BITS)

    /** The next stamp of this device: the wall clock's time, or just after this one if that is later. */
    fun next(now: Instant): Stamp = copy(time = maxOf(time + 1, now.toEpochMilliseconds() shl COUNTER_BITS))

    /** This device's clock after it has seen [other], so that its next change is the later one. */
    fun seen(other: Stamp): Stamp = copy(time = maxOf(time, other.time))

    companion object {
        private const val COUNTER_BITS = 16

        fun at(
            instant: Instant,
            device: Long,
        ) = Stamp(instant.toEpochMilliseconds() shl COUNTER_BITS, device)
    }
}
