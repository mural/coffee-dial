package com.coffeedial.scale

import com.coffeedial.domain.BookooWeight

enum class BookooLinkStatus {
    Off,
    Scanning,
    Connecting,
    Live,
    Unavailable,
    Denied,
    Missing,
    Lost
}

data class BookooLinkSnapshot(
    val status: BookooLinkStatus = BookooLinkStatus.Off,
    val name: String? = null,
    val weight: BookooWeight? = null
)

/** One foreground connection. Closing the timer releases the scale. */
interface BookooLink {
    val supported: Boolean
    fun open(onChange: (BookooLinkSnapshot) -> Unit)
    fun tare()
    fun startTimer()
    fun stopTimer()
    fun resetTimer()
    fun close()
}

expect fun bookooLink(): BookooLink
