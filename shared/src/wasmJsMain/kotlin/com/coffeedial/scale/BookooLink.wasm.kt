package com.coffeedial.scale

private object WebBookooLink : BookooLink {
    override val supported = false
    override fun open(onChange: (BookooLinkSnapshot) -> Unit) {
        onChange(BookooLinkSnapshot(BookooLinkStatus.Unavailable))
    }
    override fun tare() = Unit
    override fun startTimer() = Unit
    override fun stopTimer() = Unit
    override fun resetTimer() = Unit
    override fun close() = Unit
}

actual fun bookooLink(): BookooLink = WebBookooLink
