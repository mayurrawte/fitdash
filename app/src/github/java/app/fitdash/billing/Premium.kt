package app.fitdash.billing

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// The GitHub build sells nothing and keeps no billing library, so its APK stays without internet access.
object Premium {
    val active: StateFlow<Boolean> = MutableStateFlow(false)
    val product: StateFlow<Any?> = MutableStateFlow(null)
    val token: String? = null

    fun connect(context: Context) {}
}
