package com.homa.sms.data

/**
 * The conversation that is on screen right now, if any.
 *
 * `SMS_DELIVER` runs in this same process, so the receive path can ask whether
 * the user is already looking at the sender. A message that lands in an open
 * thread is read, not news: it must not raise a notification and must not put
 * an unread dot behind the conversation the user is reading.
 *
 * The thread screen registers on resume and clears on pause, so a message that
 * arrives while the app is in the background still notifies and stays unread.
 * This is memory only, deliberately: nothing is persisted, and a process death
 * simply means nothing is open.
 */
object ActiveThread {

    @Volatile
    private var address: String? = null

    /** Marks [address] as the conversation being read. */
    fun enter(address: String) {
        if (address.isNotBlank()) this.address = address
    }

    /**
     * Clears the registration. Only the conversation that registered itself may
     * clear it: pushing thread B from thread A can deliver A's pause after B has
     * already entered.
     */
    fun leave(address: String) {
        if (this.address != null && this.address == address) this.address = null
    }

    fun isOpen(address: String): Boolean = this.address != null && this.address == address

    /** For tests and process-wide resets; screens should use [enter]/[leave]. */
    fun clear() {
        address = null
    }
}
