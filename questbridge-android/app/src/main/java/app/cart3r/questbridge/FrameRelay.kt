package app.cart3r.questbridge

object FrameRelay {
    @Volatile var sink: ((ByteArray, Int, Int) -> Unit)? = null
    fun publish(jpeg: ByteArray, width: Int, height: Int) {
        sink?.invoke(jpeg, width, height)
    }
}
