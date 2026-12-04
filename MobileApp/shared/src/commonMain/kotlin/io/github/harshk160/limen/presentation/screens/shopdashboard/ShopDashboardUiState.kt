package io.github.harshk160.limen.presentation.screens.shopdashboard

import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.SettlementStatus
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.SettlementDto
import io.github.harshk160.limen.core.dto.ShopDto
import io.github.harshk160.limen.core.money.Money

const val RECENT_ORDERS_LIMIT: Int = 10
const val PICKUP_OTP_LENGTH: Int = 4

data class PendingSettlementSummary(
    val totalAmount: Money = Money.ZERO,
    val orderCount: Int = 0,
)

fun summarizePendingSettlements(settlements: List<SettlementDto>): PendingSettlementSummary {
    var total = Money.ZERO
    var count = 0
    for (settlement in settlements) {
        if (settlement.status == SettlementStatus.SETTLEMENT_PENDING) {
            total += settlement.amount
            count += 1
        }
    }
    return PendingSettlementSummary(
        totalAmount = total,
        orderCount = count,
    )
}

data class GroupedShopOrders(
    val newOrders: List<OrderDto> = emptyList(),
    val waitingForPaymentOrders: List<OrderDto> = emptyList(),
    val toPrepareOrders: List<OrderDto> = emptyList(),
    val preparingOrders: List<OrderDto> = emptyList(),
    val readyOrders: List<OrderDto> = emptyList(),
    val recentOrders: List<OrderDto> = emptyList(),
) {
    val activeCount: Int
        get() =
            newOrders.size +
                waitingForPaymentOrders.size +
                toPrepareOrders.size +
                preparingOrders.size +
                readyOrders.size
}

fun groupShopOrders(orders: List<OrderDto>): GroupedShopOrders {
    val newOrders = mutableListOf<OrderDto>()
    val waitingForPaymentOrders = mutableListOf<OrderDto>()
    val toPrepareOrders = mutableListOf<OrderDto>()
    val preparingOrders = mutableListOf<OrderDto>()
    val readyOrders = mutableListOf<OrderDto>()
    val terminalOrders = mutableListOf<OrderDto>()

    for (order in orders) {
        when (order.status) {
            OrderStatus.CREATED -> newOrders += order

            OrderStatus.APPROVED -> waitingForPaymentOrders += order

            OrderStatus.PAYMENT_CONFIRMED -> toPrepareOrders += order

            OrderStatus.PREPARING -> preparingOrders += order

            OrderStatus.READY -> readyOrders += order

            OrderStatus.COMPLETED,
            OrderStatus.REJECTED,
            OrderStatus.APPROVAL_TIMED_OUT,
            OrderStatus.PAYMENT_TIMED_OUT,
            OrderStatus.CANCELLED,
            -> terminalOrders += order
        }
    }

    val recent =
        terminalOrders
            .sortedByDescending { maxOf(it.statusSinceMillis, it.createdAtMillis) }
            .take(RECENT_ORDERS_LIMIT)

    return GroupedShopOrders(
        newOrders = newOrders,
        waitingForPaymentOrders = waitingForPaymentOrders,
        toPrepareOrders = toPrepareOrders,
        preparingOrders = preparingOrders,
        readyOrders = readyOrders,
        recentOrders = recent,
    )
}

sealed interface DashboardMessage {
    data class Text(val message: String) : DashboardMessage
    data object OrderJustChanged : DashboardMessage
}

data class NewOrderBanner(
    val orderId: String,
    val shortOrderId: String,
    val buyerName: String,
)

sealed interface OtpDialogError {
    data object Locked : OtpDialogError
    data class ServerMessage(val message: String) : OtpDialogError
}

data class OtpDialogUiState(
    val orderId: String,
    val shortOrderId: String,
    val buyerName: String,
    val otpInput: String = "",
    val isSubmitting: Boolean = false,
    val isLocked: Boolean = false,
    val error: OtpDialogError? = null,
) {
    val isSubmitEnabled: Boolean
        get() = !isSubmitting && !isLocked && otpInput.length == PICKUP_OTP_LENGTH

    override fun toString(): String = "OtpDialogUiState(orderId=$orderId, shortOrderId=$shortOrderId, buyerName=$buyerName, " +
        "otpInput=<redacted>, isSubmitting=$isSubmitting, isLocked=$isLocked, error=$error)"
}

enum class ShopDashboardTab {
    ORDERS,
    MENU,
}

data class ShopDashboardUiState(
    val selectedTab: ShopDashboardTab = ShopDashboardTab.ORDERS,
    val isLoading: Boolean = true,
    val shop: ShopDto? = null,
    val signedInDisplayName: String = "",
    val selectedStatus: ShopStatus? = null,
    val isStatusUpdating: Boolean = false,
    val pendingSettlement: PendingSettlementSummary = PendingSettlementSummary(),
    val groupedOrders: GroupedShopOrders = GroupedShopOrders(),
    val pollRevision: Long = 0L,
    val isConnectionLost: Boolean = false,
    val statusErrorMessage: String? = null,
    val actionMessage: DashboardMessage? = null,
    val newOrderBanners: List<NewOrderBanner> = emptyList(),
    val newOrderChipIds: Set<String> = emptySet(),
    val isSoundEnabled: Boolean = true,
    val busyOrderIds: Set<String> = emptySet(),
    val pendingCancelOrderId: String? = null,
    val otpDialog: OtpDialogUiState? = null,
    val isRecentExpanded: Boolean = false,
    val isLoggedOut: Boolean = false,
) {
    val pendingApprovalCount: Int
        get() = groupedOrders.newOrders.size
}

sealed interface ShopDashboardUiEvent {
    data class SelectTab(val tab: ShopDashboardTab) : ShopDashboardUiEvent
    data class SelectShopStatus(val status: ShopStatus) : ShopDashboardUiEvent
    data class ApproveOrder(val orderId: String) : ShopDashboardUiEvent
    data class RejectOrder(val orderId: String) : ShopDashboardUiEvent
    data class PrepareOrder(val orderId: String) : ShopDashboardUiEvent
    data class MarkOrderReady(val orderId: String) : ShopDashboardUiEvent
    data class RequestCancelOrder(val orderId: String) : ShopDashboardUiEvent
    data object ConfirmCancelOrder : ShopDashboardUiEvent
    data object DismissCancelOrder : ShopDashboardUiEvent
    data class OpenOtpDialog(val orderId: String) : ShopDashboardUiEvent
    data class OtpInputChanged(val rawInput: String) : ShopDashboardUiEvent
    data object SubmitOtp : ShopDashboardUiEvent
    data object DismissOtpDialog : ShopDashboardUiEvent
    data object ToggleSound : ShopDashboardUiEvent
    data class DismissNewOrderBanner(val orderId: String) : ShopDashboardUiEvent
    data object ToggleRecentSection : ShopDashboardUiEvent
    data object DismissStatusError : ShopDashboardUiEvent
    data object DismissActionMessage : ShopDashboardUiEvent
    data object Logout : ShopDashboardUiEvent
}
