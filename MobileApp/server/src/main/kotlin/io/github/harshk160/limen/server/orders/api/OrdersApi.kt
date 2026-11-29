package io.github.harshk160.limen.server.orders.api

import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.TransitionActor
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.core.money.OrderAmounts

sealed interface PlaceOrderResult {
    data class Placed(
        val order: OrderDto,
    ) : PlaceOrderResult

    data object ShopNotFound : PlaceOrderResult

    data object ShopNotAccepting : PlaceOrderResult

    data class InvalidItem(
        val reason: String,
    ) : PlaceOrderResult

    data object InvalidQuantity : PlaceOrderResult
}

sealed interface TransitionResult {
    data class Ok(
        val order: OrderDto,
    ) : TransitionResult

    data object NotFound : TransitionResult

    data class NotAllowed(
        val from: OrderStatus,
        val to: OrderStatus,
    ) : TransitionResult
}

sealed interface CompleteResult {
    data class Completed(
        val order: OrderDto,
    ) : CompleteResult

    data object NotFound : CompleteResult

    data object NotReady : CompleteResult

    data class WrongOtp(
        val attemptsLeft: Int,
    ) : CompleteResult

    data object Locked : CompleteResult
}

sealed interface PaymentGateResult {
    data class Payable(
        val amounts: OrderAmounts,
    ) : PaymentGateResult

    data object NotFound : PaymentGateResult

    data class NotPayable(
        val status: OrderStatus,
    ) : PaymentGateResult
}

interface OrderEventListener {
    fun onOrderCompleted(order: OrderDto) {}

    fun onOrderCancelledAfterPayment(order: OrderDto) {}
}

interface OrderService {
    fun placeOrder(
        buyerId: String,
        request: PlaceOrderRequest,
    ): PlaceOrderResult

    fun getOrderForBuyer(
        orderId: String,
        buyerId: String,
    ): OrderDto?

    fun listOrdersForBuyer(buyerId: String): List<OrderDto>

    fun listOrdersForShop(shopId: String): List<OrderDto>

    fun getOrderForShop(
        orderId: String,
        shopId: String,
    ): OrderDto?

    fun applyTransition(
        orderId: String,
        actor: TransitionActor,
        to: OrderStatus,
        actorBuyerId: String? = null,
        actorShopId: String? = null,
    ): TransitionResult

    fun complete(
        orderId: String,
        shopId: String,
        otp: String,
    ): CompleteResult

    fun expireDue(): Int

    fun paymentGate(
        orderId: String,
        buyerId: String,
    ): PaymentGateResult

    fun onPaymentVerified(orderId: String): TransitionResult

    fun addListener(listener: OrderEventListener)
}
