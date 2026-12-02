package app.fitdash.ui

import android.app.Activity
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.fitdash.billing.Premium
import app.fitdash.ui.theme.LocalTheme
import app.fitdash.ui.theme.Palette
import app.fitdash.ui.theme.Space
import app.fitdash.ui.theme.Type

private val PERKS = listOf(
    "A written brief each morning, from your own numbers",
    "Patterns from your tags: coffee, late meals, stress",
    "Your data stays on your phone; only daily numbers are sent for the brief",
)

// "P1M" to "month", "P3M" to "3 months", "P1Y" to "year".
private fun period(iso: String, count: Int = 1): String {
    val n = iso.drop(1).dropLast(1).toIntOrNull() ?: 1
    val unit = when (iso.last()) { 'D' -> "day"; 'W' -> "week"; 'M' -> "month"; else -> "year" }
    val total = n * count
    return if (total == 1) unit else "$total ${unit}s"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaywallSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    LaunchedEffect(Unit) { Premium.connect(context) }
    val product by Premium.product.collectAsState()
    val active by Premium.active.collectAsState()
    val unavailable by Premium.unavailable.collectAsState()
    // Per base plan, the intro offer when Play has one for this user, else the plain plan.
    val plans = product?.subscriptionOfferDetails.orEmpty().groupBy { it.basePlanId }.values
        .map { offers -> offers.firstOrNull { it.offerId != null } ?: offers.first() }
        .sortedByDescending { it.pricingPhases.pricingPhaseList.last().billingPeriod.endsWith("Y") }
    var chosen by remember(plans) { mutableStateOf(plans.firstOrNull()?.offerToken) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = LocalTheme.current.bgMid) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Space.xl).padding(bottom = Space.xxl), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            Text("Know what your body needs, every morning.", style = Type.title, color = Palette.Text)
            PERKS.forEach { Text("✓  $it", style = Type.body, color = Palette.Text) }
            when {
                active -> {
                    Text("You have Premium. Thank you.", style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = Palette.Text)
                    TextButton(onClick = { uri.openUri("https://play.google.com/store/account/subscriptions?sku=${Premium.PRODUCT}&package=${context.packageName}") }) {
                        Text("Manage in Google Play", color = Palette.Accent)
                    }
                }
                plans.isEmpty() -> Text(
                    if (unavailable) "Premium is not on sale on this install. It comes with the Play Store version." else "Loading prices…",
                    style = Type.body, color = Palette.Muted,
                )
                else -> {
                    plans.forEach { offer ->
                        val phases = offer.pricingPhases.pricingPhaseList
                        val last = phases.last()
                        val yearly = last.billingPeriod.endsWith("Y")
                        val intro = phases.dropLast(1).joinToString(", ") { p ->
                            if (p.priceAmountMicros == 0L) "${period(p.billingPeriod)} free"
                            else "${p.formattedPrice} a ${period(p.billingPeriod)} for ${period(p.billingPeriod, p.billingCycleCount)}"
                        }
                        val on = chosen == offer.offerToken
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.Card)
                                .border(if (on) 2.dp else 1.dp, if (on) Palette.Text else Palette.Divider, RoundedCornerShape(18.dp))
                                .selectable(on, role = Role.RadioButton) { chosen = offer.offerToken }.padding(Space.l),
                        ) {
                            Text(if (yearly) "Yearly" else "Monthly", style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = Palette.Text)
                            Text(
                                if (intro.isEmpty()) "${last.formattedPrice} a ${period(last.billingPeriod)}" else "$intro, then ${last.formattedPrice} a ${period(last.billingPeriod)}",
                                style = Type.small, color = Palette.Muted,
                            )
                        }
                    }
                    val trial = plans.firstOrNull { it.offerToken == chosen }?.pricingPhases?.pricingPhaseList?.first()?.priceAmountMicros == 0L
                    Button(
                        onClick = { chosen?.let { Premium.buy(context as Activity, it) } },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Text, contentColor = LocalTheme.current.bgMid),
                    ) { Text(if (trial) "Start free trial" else "Subscribe") }
                    Text("Cancel any time in Google Play.", style = Type.small, color = Palette.Muted)
                }
            }
        }
    }
}
