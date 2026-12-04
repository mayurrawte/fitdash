package app.fitdash.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// One subscription, "premium", with a monthly and a yearly base plan; the intro prices are offers set in Play Console.
// Purchases are checked on the phone only: fine at ₹49 a month, and there is no account to tie them to yet.
object Premium {
    const val PRODUCT = "premium"

    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active
    private val _product = MutableStateFlow<ProductDetails?>(null)
    val product: StateFlow<ProductDetails?> = _product
    private val _unavailable = MutableStateFlow(false)
    val unavailable: StateFlow<Boolean> = _unavailable

    private var client: BillingClient? = null

    // The server checks this token with Google before it writes a brief.
    @Volatile var token: String? = null
        private set

    fun connect(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences("premium", Context.MODE_PRIVATE)
        _active.value = prefs.getBoolean("active", false)
        if (client?.isReady == true) return refresh(prefs)
        val c = BillingClient.newBuilder(context.applicationContext)
            .setListener { result, purchases -> if (result.responseCode == BillingClient.BillingResponseCode.OK) apply(prefs, purchases.orEmpty()) }
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .build()
        client = c
        c.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) refresh(prefs)
                else {
                    Log.w("fitdash", "Billing unavailable: ${result.debugMessage}")
                    _unavailable.value = true
                }
            }

            override fun onBillingServiceDisconnected() {}
        })
    }

    private fun refresh(prefs: android.content.SharedPreferences) {
        val c = client ?: return
        c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) apply(prefs, purchases)
        }
        val product = QueryProductDetailsParams.Product.newBuilder().setProductId(PRODUCT).setProductType(BillingClient.ProductType.SUBS).build()
        c.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build()) { result, found ->
            val details = found.productDetailsList
            _product.value = details.firstOrNull()
            _unavailable.value = result.responseCode != BillingClient.BillingResponseCode.OK || details.isEmpty()
        }
    }

    private fun apply(prefs: android.content.SharedPreferences, purchases: List<Purchase>) {
        val owned = purchases.filter { PRODUCT in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED }
        owned.filter { !it.isAcknowledged }.forEach { p ->
            client?.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) {}
        }
        _active.value = owned.isNotEmpty()
        token = owned.firstOrNull()?.purchaseToken
        prefs.edit().putBoolean("active", owned.isNotEmpty()).apply()
    }

    fun buy(activity: Activity, offerToken: String) {
        val details = _product.value ?: return
        val params = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details).setOfferToken(offerToken).build()
        client?.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(params)).build())
    }
}
