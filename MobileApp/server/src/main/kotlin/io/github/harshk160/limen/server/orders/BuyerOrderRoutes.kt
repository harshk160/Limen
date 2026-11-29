package io.github.harshk160.limen.server.orders

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.TransitionActor
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.PlaceOrderRequest
import io.github.harshk160.limen.server.auth.AuthenticatedUser
import io.github.harshk160.limen.server.auth.requireRole
import io.github.harshk160.limen.server.orders.api.OrderService
import io.github.harshk160.limen.server.orders.api.PlaceOrderResult
import io.github.harshk160.limen.server.orders.api.TransitionResult
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post

internal fun Route.buyerOrderRoutes(orderService: OrderService) {
    requireRole(UserRole.BUYER) {
        post("/orders") {
            val principal = call.principal<AuthenticatedUser>()
            if (principal == null) {
                call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse(code = "UNAUTHORIZED", message = "Authentication required"),
                )
                return@post
            }

            val request = call.receive<PlaceOrderRequest>()
            when (val result = orderService.placeOrder(principal.userId, request)) {
                is PlaceOrderResult.Placed -> {
                    call.respond(HttpStatusCode.Created, result.order)
                }

                PlaceOrderResult.ShopNotFound -> {
                    call.respond(
                        HttpStatusCode.NotFound,
                        ErrorResponse(code = "SHOP_NOT_FOUND", message = "Shop not found"),
                    )
                }

                PlaceOrderResult.ShopNotAccepting -> {
                    call.respond(
                        HttpStatusCode.Conflict,
                        ErrorResponse(code = "SHOP_NOT_ACCEPTING", message = "Shop is not accepting orders"),
                    )
                }

                is PlaceOrderResult.InvalidItem -> {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(code = "INVALID_ITEM", message = result.reason),
                    )
                }

                PlaceOrderResult.InvalidQuantity -> {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(code = "INVALID_QUANTITY", message = "Item quantity must be between 1 and 99"),
                    )
                }
            }
        }

        get("/orders") {
            val principal = call.principal<AuthenticatedUser>()
            if (principal == null) {
                call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse(code = "UNAUTHORIZED", message = "Authentication required"),
                )
                return@get
            }
            call.respond(HttpStatusCode.OK, orderService.listOrdersForBuyer(principal.userId))
        }

        get("/orders/{orderId}") {
            val principal = call.principal<AuthenticatedUser>()
            if (principal == null) {
                call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse(code = "UNAUTHORIZED", message = "Authentication required"),
                )
                return@get
            }
            val orderId = call.parameters["orderId"].orEmpty()
            val order = orderService.getOrderForBuyer(orderId, principal.userId)
            if (order == null) {
                call.respond(
                    HttpStatusCode.NotFound,
                    ErrorResponse(code = "NOT_FOUND", message = "Order not found"),
                )
                return@get
            }
            call.respond(HttpStatusCode.OK, order)
        }

        post("/orders/{orderId}/cancel") {
            val principal = call.principal<AuthenticatedUser>()
            if (principal == null) {
                call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse(code = "UNAUTHORIZED", message = "Authentication required"),
                )
                return@post
            }
            val orderId = call.parameters["orderId"].orEmpty()
            val result =
                orderService.applyTransition(
                    orderId = orderId,
                    actor = TransitionActor.BUYER,
                    to = OrderStatus.CANCELLED,
                    actorBuyerId = principal.userId,
                )
            when (result) {
                is TransitionResult.Ok -> {
                    call.respond(HttpStatusCode.OK, result.order)
                }

                TransitionResult.NotFound -> {
                    call.respond(
                        HttpStatusCode.NotFound,
                        ErrorResponse(code = "NOT_FOUND", message = "Order not found"),
                    )
                }

                is TransitionResult.NotAllowed -> {
                    call.respond(
                        HttpStatusCode.Conflict,
                        ErrorResponse(
                            code = "INVALID_TRANSITION",
                            message = "Cannot transition order from ${result.from} to ${result.to}",
                        ),
                    )
                }
            }
        }
    }
}
