package io.github.harshk160.limen.core.dto

import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.money.Money
import io.github.harshk160.limen.core.money.OrderLine
import io.github.harshk160.limen.core.money.calculateOrderAmounts
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OrderDtoTest {
    @Test
    fun placeOrderAndCompleteRequestsRoundTripThroughJson() {
        val placeRequest =
            PlaceOrderRequest(
                shopId = "shop-1",
                items =
                listOf(
                    OrderItemRequest(menuItemId = "shop-1-item-1", quantity = 2),
                    OrderItemRequest(menuItemId = "shop-1-item-4", quantity = 1),
                ),
            )
        val encodedPlace = Json.encodeToString(placeRequest)
        assertEquals(placeRequest, Json.decodeFromString<PlaceOrderRequest>(encodedPlace))

        val completeRequest = CompleteOrderRequest(otp = "0429")
        val encodedComplete = Json.encodeToString(completeRequest)
        assertEquals("""{"otp":"0429"}""", encodedComplete)
        assertEquals(completeRequest, Json.decodeFromString<CompleteOrderRequest>(encodedComplete))
    }

    @Test
    fun orderDtoRoundTripsWithNullableDeadlinesAndOtp() {
        val lines =
            listOf(
                OrderLine(
                    menuItemId = "shop-1-item-2",
                    name = "Masala Dosa",
                    unitPrice = Money(8_000L),
                    quantity = 2,
                ),
            )
        val amounts = calculateOrderAmounts(lines)

        val createdOrder =
            OrderDto(
                id = "ord-1",
                shopId = "shop-1",
                shopName = "Campus Canteen",
                buyerId = "u-buyer-1",
                buyerName = "Buyer One",
                status = OrderStatus.CREATED,
                lines = lines,
                amounts = amounts,
                createdAtMillis = 1_000_000L,
                statusSinceMillis = 1_000_000L,
                serverNowMillis = 1_005_000L,
                approvalDeadlineMillis = 1_180_000L,
                paymentDeadlineMillis = null,
                otp = null,
            )
        val decodedCreated = Json.decodeFromString<OrderDto>(Json.encodeToString(createdOrder))
        assertEquals(createdOrder, decodedCreated)
        assertNull(decodedCreated.paymentDeadlineMillis)
        assertNull(decodedCreated.otp)

        val readyOrder =
            createdOrder.copy(
                status = OrderStatus.READY,
                statusSinceMillis = 1_250_000L,
                serverNowMillis = 1_260_000L,
                approvalDeadlineMillis = null,
                paymentDeadlineMillis = null,
                otp = "0074",
            )
        val decodedReady = Json.decodeFromString<OrderDto>(Json.encodeToString(readyOrder))
        assertEquals(readyOrder, decodedReady)
        assertNull(decodedReady.approvalDeadlineMillis)
        assertNull(decodedReady.paymentDeadlineMillis)
        assertEquals("0074", decodedReady.otp)
    }
}
