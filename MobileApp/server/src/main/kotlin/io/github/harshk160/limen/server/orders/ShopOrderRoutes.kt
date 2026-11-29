package io.github.harshk160.limen.server.orders

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.OrderStatus
import io.github.harshk160.limen.core.domain.TransitionActor
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.CompleteOrderRequest
import io.github.harshk160.limen.server.auth.AuthenticatedUser
import io.github.harshk160.limen.server.auth.requireRole
import io.github.harshk160.limen.server.orders.api.CompleteResult
import io.github.harshk160.limen.server.orders.api.OrderService
import io.github.harshk160.limen.server.orders.api.TransitionResult
import io.github.harshk160.limen.server.shops.api.ShopService
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post

internal fun Route.shopOrderRoutes(
    orderService: OrderService,
    shopService: ShopService,
) {
    requireRole(UserRole.SELLER) {
        get("/shop/orders") {
            val shopId = call.resolveSellerShopId(shopService) ?: return@get
            call.respond(HttpStatusCode.OK, orderService.listOrdersForShop(shopId))
        }

        post("/shop/orders/{orderId}/approve") {
            call.handleShopTransition(orderService, shopService, OrderStatus.APPROVED)
        }

        post("/shop/orders/{orderId}/reject") {
            call.handleShopTransition(orderService, shopService, OrderStatus.REJECTED)
        }

        post("/shop/orders/{orderId}/prepare") {
            call.handleShopTransition(orderService, shopService, OrderStatus.PREPARING)
        }

        post("/shop/orders/{orderId}/ready") {
            call.handleShopTransition(orderService, shopService, OrderStatus.READY)
        }

        post("/shop/orders/{orderId}/cancel") {
            call.handleShopTransition(orderService, shopService, OrderStatus.CANCELLED)
        }

        post("/shop/orders/{orderId}/complete") {
            val shopId = call.resolveSellerShopId(shopService) ?: return@post
            val orderId = call.parameters["orderId"].orEmpty()
            val request = call.receive<CompleteOrderRequest>()

            when (val result = orderService.complete(orderId = orderId, shopId = shopId, otp = request.otp)) {
                is CompleteResult.Completed -> {
                    call.respond(HttpStatusCode.OK, result.order)
                }

                CompleteResult.NotFound -> {
                    call.respond(
                        HttpStatusCode.NotFound,
                        ErrorResponse(code = "NOT_FOUND", message = "Order not found"),
                    )
                }

                CompleteResult.NotReady -> {
                    call.respond(
                        HttpStatusCode.Conflict,
                        ErrorResponse(code = "INVALID_TRANSITION", message = "Order is not ready for pickup"),
                    )
                }

                is CompleteResult.WrongOtp -> {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            code = "INVALID_OTP",
                            message = "Invalid OTP (${result.attemptsLeft} attempts left)",
                        ),
                    )
                }

                CompleteResult.Locked -> {
                    call.respond(
                        HttpStatusCode.TooManyRequests,
                        ErrorResponse(
                            code = "OTP_LOCKED",
                            message = "Too many failed OTP attempts; order completion is locked",
                        ),
                    )
                }
            }
        }
    }
}

private suspend fun ApplicationCall.resolveSellerShopId(shopService: ShopService): String? {
    val principal = principal<AuthenticatedUser>()
    if (principal == null) {
        respond(
            HttpStatusCode.Unauthorized,
            ErrorResponse(code = "UNAUTHORIZED", message = "Authentication required"),
        )
        return null
    }
    val shop = shopService.shopOwnedBy(principal.userId)
    if (shop == null) {
        respond(
            HttpStatusCode.NotFound,
            ErrorResponse(code = "NOT_FOUND", message = "Shop not found"),
        )
        return null
    }
    return shop.id
}

private suspend fun ApplicationCall.handleShopTransition(
    orderService: OrderService,
    shopService: ShopService,
    targetStatus: OrderStatus,
) {
    val shopId = resolveSellerShopId(shopService) ?: return
    val orderId = parameters["orderId"].orEmpty()
    val result =
        orderService.applyTransition(
            orderId = orderId,
            actor = TransitionActor.SELLER,
            to = targetStatus,
            actorShopId = shopId,
        )
    when (result) {
        is TransitionResult.Ok -> {
            respond(HttpStatusCode.OK, result.order)
        }

        TransitionResult.NotFound -> {
            respond(
                HttpStatusCode.NotFound,
                ErrorResponse(code = "NOT_FOUND", message = "Order not found"),
            )
        }

        is TransitionResult.NotAllowed -> {
            respond(
                HttpStatusCode.Conflict,
                ErrorResponse(
                    code = "INVALID_TRANSITION",
                    message = "Cannot transition order from ${result.from} to ${result.to}",
                ),
            )
        }
    }
}
