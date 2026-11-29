package io.github.harshk160.limen.server.orders.internal

import io.github.harshk160.limen.core.domain.OrderStateMachine
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.ShopStatus
import io.github.harshk160.limen.core.domain.TimeoutPolicy
import io.github.harshk160.limen.core.domain.TransitionActor
import io.github.harshk160.limen.core.domain.canStartPayment
import io.github.harshk160.limen.core.domain.expiredStatus
import io.github.harshk160.limen.core.dto.OrderDto
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.core.money.OrderAmounts
import io.github.harshk160.limen.core.money.OrderLine
import io.github.harshk160.limen.core.money.calculateOrderAmounts
import io.github.harshk160.limen.server.ServerClock
import io.github.harshk160.limen.server.orders.api.CompleteResult
import io.github.harshk160.limen.server.orders.api.OrderEventListener
import io.github.harshk160.limen.server.orders.api.OrderService
import io.github.harshk160.limen.server.orders.api.PaymentGateResult
import io.github.harshk160.limen.server.orders.api.PlaceOrderResult
import io.github.harshk160.limen.server.orders.api.TransitionResult
import io.github.harshk160.limen.server.shops.api.ShopService
import io.github.harshk160.limen.server.users.api.UserService
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

internal data class OrderAuditEntry(
    val from: OrderStatus,
    val to: OrderStatus,
    val actor: TransitionActor,
    val atMillis: Long,
)

internal class InMemoryOrderStore(
    private val shopService: ShopService,
    private val userService: UserService,
    private val clock: ServerClock,
    private val timeoutPolicy: TimeoutPolicy,
    private val secureRandom: SecureRandom = SecureRandom(),
) : OrderService {
    private class OrderRecord(
        val id: String,
        val sequence: Long,
        val shopId: String,
        val shopName: String,
        val buyerId: String,
        val buyerName: String,
        var status: OrderStatus,
        val lines: List<OrderLine>,
        val amounts: OrderAmounts,
        val createdAtMillis: Long,
        var statusSinceMillis: Long,
        var otp: String? = null,
        var failedOtpAttempts: Int = 0,
        val auditLog: MutableList<OrderAuditEntry> = mutableListOf(),
    )

    private val lock = Any()
    private val ordersById = LinkedHashMap<String, OrderRecord>()
    private val listeners = mutableListOf<OrderEventListener>()
    private var nextSequence = 0L

    override fun placeOrder(
        buyerId: String,
        request: PlaceOrderRequest,
    ): PlaceOrderResult {
        val shop = shopService.getShop(request.shopId) ?: return PlaceOrderResult.ShopNotFound
        if (shop.status == ShopStatus.PAUSED) {
            return PlaceOrderResult.ShopNotAccepting
        }
        if (request.items.isEmpty()) {
            return PlaceOrderResult.InvalidItem("Order must contain at least one item")
        }
        if (request.items.size > MAX_ORDER_LINES) {
            return PlaceOrderResult.InvalidItem("Order cannot exceed $MAX_ORDER_LINES lines")
        }

        val mergedQuantities = LinkedHashMap<String, Int>()
        for (item in request.items) {
            if (item.quantity !in MIN_ITEM_QUANTITY..MAX_ITEM_QUANTITY) {
                return PlaceOrderResult.InvalidQuantity
            }
            val updatedQty = (mergedQuantities[item.menuItemId] ?: 0) + item.quantity
            if (updatedQty > MAX_ITEM_QUANTITY) {
                return PlaceOrderResult.InvalidQuantity
            }
            mergedQuantities[item.menuItemId] = updatedQty
        }

        val orderLines = mutableListOf<OrderLine>()
        for ((menuItemId, quantity) in mergedQuantities) {
            val menuItem =
                shopService.findMenuItem(shop.id, menuItemId)
                    ?: return PlaceOrderResult.InvalidItem("Unknown menu item: $menuItemId")
            if (!menuItem.available) {
                return PlaceOrderResult.InvalidItem("Menu item is not available: $menuItemId")
            }
            orderLines +=
                OrderLine(
                    menuItemId = menuItem.id,
                    name = menuItem.name,
                    unitPrice = menuItem.price,
                    quantity = quantity,
                )
        }

        val amounts = calculateOrderAmounts(orderLines)
        val buyerName = userService.findById(buyerId)?.displayName ?: buyerId

        val dto =
            synchronized(lock) {
                val now = clock.nowMillis()
                expireDueLocked(now)
                val record =
                    OrderRecord(
                        id = "ord-${UUID.randomUUID()}",
                        sequence = ++nextSequence,
                        shopId = shop.id,
                        shopName = shop.name,
                        buyerId = buyerId,
                        buyerName = buyerName,
                        status = OrderStatus.CREATED,
                        lines = orderLines.toList(),
                        amounts = amounts,
                        createdAtMillis = now,
                        statusSinceMillis = now,
                    )
                ordersById[record.id] = record
                toDtoLocked(record, now, visibleToBuyerId = buyerId)
            }

        return PlaceOrderResult.Placed(dto)
    }

    override fun getOrderForBuyer(
        orderId: String,
        buyerId: String,
    ): OrderDto? = synchronized(lock) {
        val now = clock.nowMillis()
        expireDueLocked(now)
        val record = ordersById[orderId] ?: return@synchronized null
        if (record.buyerId != buyerId) return@synchronized null
        toDtoLocked(record, now, visibleToBuyerId = buyerId)
    }

    override fun listOrdersForBuyer(buyerId: String): List<OrderDto> = synchronized(lock) {
        val now = clock.nowMillis()
        expireDueLocked(now)
        ordersById.values
            .filter { it.buyerId == buyerId }
            .sortedWith(compareByDescending<OrderRecord> { it.createdAtMillis }.thenByDescending { it.sequence })
            .map { toDtoLocked(it, now, visibleToBuyerId = buyerId) }
    }

    override fun listOrdersForShop(shopId: String): List<OrderDto> = synchronized(lock) {
        val now = clock.nowMillis()
        expireDueLocked(now)
        ordersById.values
            .filter { it.shopId == shopId }
            .sortedWith(compareByDescending<OrderRecord> { it.createdAtMillis }.thenByDescending { it.sequence })
            .map { toDtoLocked(it, now, visibleToBuyerId = null) }
    }

    override fun getOrderForShop(
        orderId: String,
        shopId: String,
    ): OrderDto? = synchronized(lock) {
        val now = clock.nowMillis()
        expireDueLocked(now)
        val record = ordersById[orderId] ?: return@synchronized null
        if (record.shopId != shopId) return@synchronized null
        toDtoLocked(record, now, visibleToBuyerId = null)
    }

    override fun applyTransition(
        orderId: String,
        actor: TransitionActor,
        to: OrderStatus,
        actorBuyerId: String?,
        actorShopId: String?,
    ): TransitionResult {
        var cancelledAfterPaymentDto: OrderDto? = null
        var listenersSnapshot: List<OrderEventListener> = emptyList()

        val result =
            synchronized(lock) {
                val now = clock.nowMillis()
                expireDueLocked(now)
                val record = ordersById[orderId] ?: return@synchronized TransitionResult.NotFound

                val visibleToBuyerId =
                    when (actor) {
                        TransitionActor.BUYER -> {
                            if (actorBuyerId == null || record.buyerId != actorBuyerId) {
                                return@synchronized TransitionResult.NotFound
                            }
                            actorBuyerId
                        }

                        TransitionActor.SELLER -> {
                            if (actorShopId == null || record.shopId != actorShopId) {
                                return@synchronized TransitionResult.NotFound
                            }
                            null
                        }

                        TransitionActor.SYSTEM -> {
                            return@synchronized TransitionResult.NotAllowed(record.status, to)
                        }
                    }

                // Idempotency: repeating the same transition when already in the target status succeeds unchanged.
                if (record.status == to && record.auditLog.lastOrNull()?.actor == actor) {
                    return@synchronized TransitionResult.Ok(
                        toDtoLocked(record, now, visibleToBuyerId = visibleToBuyerId),
                    )
                }

                val from = record.status
                if (!OrderStateMachine.isAllowed(from, to, actor)) {
                    return@synchronized TransitionResult.NotAllowed(from = from, to = to)
                }

                record.status = to
                record.statusSinceMillis = now
                record.auditLog += OrderAuditEntry(from = from, to = to, actor = actor, atMillis = now)

                val dto = toDtoLocked(record, now, visibleToBuyerId = visibleToBuyerId)
                if (to == OrderStatus.CANCELLED &&
                    (from == OrderStatus.PAYMENT_CONFIRMED || from == OrderStatus.PREPARING)
                ) {
                    cancelledAfterPaymentDto = toDtoLocked(record, now, visibleToBuyerId = null)
                    listenersSnapshot = listeners.toList()
                }
                TransitionResult.Ok(dto)
            }

        val notifyDto = cancelledAfterPaymentDto
        if (notifyDto != null) {
            for (listener in listenersSnapshot) {
                listener.onOrderCancelledAfterPayment(notifyDto)
            }
        }
        return result
    }

    override fun complete(
        orderId: String,
        shopId: String,
        otp: String,
    ): CompleteResult {
        var completedDto: OrderDto? = null
        var listenersSnapshot: List<OrderEventListener> = emptyList()

        val result =
            synchronized(lock) {
                val now = clock.nowMillis()
                expireDueLocked(now)
                val record = ordersById[orderId] ?: return@synchronized CompleteResult.NotFound
                if (record.shopId != shopId) return@synchronized CompleteResult.NotFound

                if (record.status != OrderStatus.READY) {
                    return@synchronized CompleteResult.NotReady
                }
                if (record.failedOtpAttempts >= MAX_OTP_ATTEMPTS) {
                    return@synchronized CompleteResult.Locked
                }

                val expectedOtp = record.otp
                val otpMatches =
                    expectedOtp != null &&
                        MessageDigest.isEqual(
                            expectedOtp.toByteArray(Charsets.UTF_8),
                            otp.toByteArray(Charsets.UTF_8),
                        )

                if (!otpMatches) {
                    record.failedOtpAttempts += 1
                    val attemptsLeft = MAX_OTP_ATTEMPTS - record.failedOtpAttempts
                    return@synchronized if (attemptsLeft <= 0) {
                        CompleteResult.Locked
                    } else {
                        CompleteResult.WrongOtp(attemptsLeft = attemptsLeft)
                    }
                }

                if (!OrderStateMachine.isAllowed(record.status, OrderStatus.COMPLETED, TransitionActor.SELLER)) {
                    return@synchronized CompleteResult.NotReady
                }

                val from = record.status
                record.status = OrderStatus.COMPLETED
                record.statusSinceMillis = now
                record.auditLog +=
                    OrderAuditEntry(
                        from = from,
                        to = OrderStatus.COMPLETED,
                        actor = TransitionActor.SELLER,
                        atMillis = now,
                    )

                val dto = toDtoLocked(record, now, visibleToBuyerId = null)
                completedDto = dto
                listenersSnapshot = listeners.toList()
                CompleteResult.Completed(dto)
            }

        val notifyDto = completedDto
        if (notifyDto != null) {
            for (listener in listenersSnapshot) {
                listener.onOrderCompleted(notifyDto)
            }
        }
        return result
    }

    override fun expireDue(): Int = synchronized(lock) {
        expireDueLocked(clock.nowMillis())
    }

    override fun paymentGate(
        orderId: String,
        buyerId: String,
    ): PaymentGateResult = synchronized(lock) {
        val now = clock.nowMillis()
        expireDueLocked(now)
        val record = ordersById[orderId] ?: return@synchronized PaymentGateResult.NotFound
        if (record.buyerId != buyerId) return@synchronized PaymentGateResult.NotFound

        if (canStartPayment(record.status, record.statusSinceMillis, now, timeoutPolicy)) {
            PaymentGateResult.Payable(record.amounts)
        } else {
            PaymentGateResult.NotPayable(record.status)
        }
    }

    override fun onPaymentVerified(orderId: String): TransitionResult = synchronized(lock) {
        val now = clock.nowMillis()
        expireDueLocked(now)
        val record = ordersById[orderId] ?: return@synchronized TransitionResult.NotFound

        if (record.status == OrderStatus.PAYMENT_CONFIRMED &&
            record.auditLog.lastOrNull()?.actor == TransitionActor.SYSTEM
        ) {
            return@synchronized TransitionResult.Ok(toDtoLocked(record, now, visibleToBuyerId = null))
        }

        val from = record.status
        if (!OrderStateMachine.isAllowed(from, OrderStatus.PAYMENT_CONFIRMED, TransitionActor.SYSTEM)) {
            return@synchronized TransitionResult.NotAllowed(from = from, to = OrderStatus.PAYMENT_CONFIRMED)
        }

        record.status = OrderStatus.PAYMENT_CONFIRMED
        record.statusSinceMillis = now
        record.otp = generateOtp()
        record.auditLog +=
            OrderAuditEntry(
                from = from,
                to = OrderStatus.PAYMENT_CONFIRMED,
                actor = TransitionActor.SYSTEM,
                atMillis = now,
            )
        TransitionResult.Ok(toDtoLocked(record, now, visibleToBuyerId = null))
    }

    override fun addListener(listener: OrderEventListener) {
        synchronized(lock) {
            listeners += listener
        }
    }

    internal fun auditLogFor(orderId: String): List<OrderAuditEntry> = synchronized(lock) {
        ordersById[orderId]?.auditLog?.toList().orEmpty()
    }

    private fun expireDueLocked(nowMillis: Long): Int {
        var expiredCount = 0
        for (record in ordersById.values) {
            val expired = expiredStatus(record.status, record.statusSinceMillis, nowMillis, timeoutPolicy)
            if (expired != null && OrderStateMachine.isAllowed(record.status, expired, TransitionActor.SYSTEM)) {
                val from = record.status
                record.status = expired
                record.statusSinceMillis = nowMillis
                record.auditLog +=
                    OrderAuditEntry(
                        from = from,
                        to = expired,
                        actor = TransitionActor.SYSTEM,
                        atMillis = nowMillis,
                    )
                expiredCount += 1
            }
        }
        return expiredCount
    }

    private fun toDtoLocked(
        record: OrderRecord,
        nowMillis: Long,
        visibleToBuyerId: String?,
    ): OrderDto {
        val approvalDeadline =
            if (record.status == OrderStatus.CREATED) {
                record.createdAtMillis + timeoutPolicy.approvalWindowMillis
            } else {
                null
            }
        val paymentDeadline =
            if (record.status == OrderStatus.APPROVED) {
                record.statusSinceMillis + timeoutPolicy.paymentWindowMillis
            } else {
                null
            }
        val visibleOtp =
            if (visibleToBuyerId != null &&
                visibleToBuyerId == record.buyerId &&
                record.status == OrderStatus.READY
            ) {
                record.otp
            } else {
                null
            }

        return OrderDto(
            id = record.id,
            shopId = record.shopId,
            shopName = record.shopName,
            buyerId = record.buyerId,
            buyerName = record.buyerName,
            status = record.status,
            lines = record.lines,
            amounts = record.amounts,
            createdAtMillis = record.createdAtMillis,
            statusSinceMillis = record.statusSinceMillis,
            serverNowMillis = nowMillis,
            approvalDeadlineMillis = approvalDeadline,
            paymentDeadlineMillis = paymentDeadline,
            otp = visibleOtp,
        )
    }

    private fun generateOtp(): String = secureRandom.nextInt(OTP_BOUND).toString().padStart(OTP_LENGTH, '0')

    companion object {
        const val MAX_ORDER_LINES: Int = 20
        const val MIN_ITEM_QUANTITY: Int = 1
        const val MAX_ITEM_QUANTITY: Int = 99
        const val MAX_OTP_ATTEMPTS: Int = 5
        private const val OTP_LENGTH: Int = 4
        private const val OTP_BOUND: Int = 10_000
    }
}
