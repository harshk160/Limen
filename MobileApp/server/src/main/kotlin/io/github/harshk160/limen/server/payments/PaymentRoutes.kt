package io.github.harshk160.limen.server.payments

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.CreatePaymentResponse
import io.github.harshk160.limen.core.dto.ReportPaymentRequest
import io.github.harshk160.limen.server.auth.AuthenticatedUser
import io.github.harshk160.limen.server.auth.requireRole
import io.github.harshk160.limen.server.payments.api.CreatePaymentResult
import io.github.harshk160.limen.server.payments.api.PaymentService
import io.github.harshk160.limen.server.payments.api.ReportPaymentResult
import io.github.harshk160.limen.server.payments.api.SimulateVerificationResult
import io.github.harshk160.limen.server.shops.api.ShopService
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post

internal fun Route.paymentRoutes(
    paymentService: PaymentService,
    shopService: ShopService,
) {
    requireRole(UserRole.BUYER) {
        post("/orders/{orderId}/payments") {
            val principal = call.principal<AuthenticatedUser>()
            if (principal == null) {
                call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse(code = "UNAUTHORIZED", message = "Authentication required"),
                )
                return@post
            }
            val orderId = call.parameters["orderId"].orEmpty()
            when (val result = paymentService.createAttempt(orderId = orderId, buyerId = principal.userId)) {
                is CreatePaymentResult.Created -> {
                    call.respond(
                        HttpStatusCode.Created,
                        CreatePaymentResponse(payment = result.payment, instructions = result.instructions),
                    )
                }

                is CreatePaymentResult.Existing -> {
                    call.respond(
                        HttpStatusCode.OK,
                        CreatePaymentResponse(payment = result.payment, instructions = result.instructions),
                    )
                }

                CreatePaymentResult.OrderNotFound -> {
                    call.respond(
                        HttpStatusCode.NotFound,
                        ErrorResponse(code = "NOT_FOUND", message = "Order not found"),
                    )
                }

                is CreatePaymentResult.OrderNotPayable -> {
                    call.respond(
                        HttpStatusCode.Conflict,
                        ErrorResponse(
                            code = "ORDER_NOT_PAYABLE",
                            message = "Order is not payable in status ${result.orderStatus}",
                        ),
                    )
                }

                is CreatePaymentResult.AttemptInProgress -> {
                    call.respond(
                        HttpStatusCode.Conflict,
                        ErrorResponse(
                            code = "PAYMENT_ATTEMPT_IN_PROGRESS",
                            message = "A previous attempt may still be processing; check your bank app before retrying",
                        ),
                    )
                }
            }
        }

        get("/orders/{orderId}/payment") {
            val principal = call.principal<AuthenticatedUser>()
            if (principal == null) {
                call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse(code = "UNAUTHORIZED", message = "Authentication required"),
                )
                return@get
            }
            val orderId = call.parameters["orderId"].orEmpty()
            val payment = paymentService.latestForOrder(orderId = orderId, buyerId = principal.userId)
            if (payment == null) {
                call.respond(
                    HttpStatusCode.NotFound,
                    ErrorResponse(code = "NOT_FOUND", message = "Payment not found"),
                )
                return@get
            }
            call.respond(HttpStatusCode.OK, payment)
        }

        post("/payments/{attemptId}/report") {
            val principal = call.principal<AuthenticatedUser>()
            if (principal == null) {
                call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse(code = "UNAUTHORIZED", message = "Authentication required"),
                )
                return@post
            }
            val attemptId = call.parameters["attemptId"].orEmpty()
            val request = call.receive<ReportPaymentRequest>()
            when (val result = paymentService.report(attemptId = attemptId, buyerId = principal.userId, request = request)) {
                is ReportPaymentResult.Updated -> {
                    call.respond(HttpStatusCode.OK, result.payment)
                }

                is ReportPaymentResult.Unchanged -> {
                    call.respond(HttpStatusCode.OK, result.payment)
                }

                is ReportPaymentResult.InvalidInput -> {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(code = "INVALID_INPUT", message = result.reason),
                    )
                }

                ReportPaymentResult.NotFound -> {
                    call.respond(
                        HttpStatusCode.NotFound,
                        ErrorResponse(code = "NOT_FOUND", message = "Payment attempt not found"),
                    )
                }
            }
        }

        post("/payments/{attemptId}/simulate-verification") {
            val principal = call.principal<AuthenticatedUser>()
            if (principal == null) {
                call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse(code = "UNAUTHORIZED", message = "Authentication required"),
                )
                return@post
            }
            val attemptId = call.parameters["attemptId"].orEmpty()
            when (val result = paymentService.simulateVerification(attemptId = attemptId, buyerId = principal.userId)) {
                is SimulateVerificationResult.Verified -> {
                    call.respond(HttpStatusCode.OK, result.payment)
                }

                is SimulateVerificationResult.AlreadyVerified -> {
                    call.respond(HttpStatusCode.OK, result.payment)
                }

                SimulateVerificationResult.Disabled -> {
                    call.respond(
                        HttpStatusCode.Forbidden,
                        ErrorResponse(
                            code = "VERIFICATION_DISABLED",
                            message = "Simulated verification is disabled",
                        ),
                    )
                }

                is SimulateVerificationResult.NotReported -> {
                    call.respond(
                        HttpStatusCode.Conflict,
                        ErrorResponse(
                            code = "NOT_REPORTED",
                            message = "Payment attempt cannot be verified in status ${result.status}",
                        ),
                    )
                }

                is SimulateVerificationResult.OrderNotPayable -> {
                    call.respond(
                        HttpStatusCode.Conflict,
                        ErrorResponse(
                            code = "ORDER_NOT_PAYABLE",
                            message = "Order is not payable in status ${result.orderStatus}",
                        ),
                    )
                }

                SimulateVerificationResult.NotFound -> {
                    call.respond(
                        HttpStatusCode.NotFound,
                        ErrorResponse(code = "NOT_FOUND", message = "Payment attempt not found"),
                    )
                }
            }
        }
    }

    requireRole(UserRole.SELLER) {
        get("/shop/settlements") {
            val principal = call.principal<AuthenticatedUser>()
            if (principal == null) {
                call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse(code = "UNAUTHORIZED", message = "Authentication required"),
                )
                return@get
            }
            val shop = shopService.shopOwnedBy(principal.userId)
            if (shop == null) {
                call.respond(
                    HttpStatusCode.NotFound,
                    ErrorResponse(code = "NOT_FOUND", message = "Shop not found"),
                )
                return@get
            }
            call.respond(HttpStatusCode.OK, paymentService.settlementsForShop(shop.id))
        }
    }
}
