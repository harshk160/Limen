package io.github.harshk160.limen.server.shops

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.UpdateShopStatusRequest
import io.github.harshk160.limen.server.auth.AuthenticatedUser
import io.github.harshk160.limen.server.auth.JWT_AUTH_NAME
import io.github.harshk160.limen.server.auth.requireRole
import io.github.harshk160.limen.server.shops.api.ShopService
import io.github.harshk160.limen.server.shops.api.UpdateStatusResult
import io.github.harshk160.limen.server.shops.internal.InMemoryShopStore
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.put
import io.ktor.server.routing.routing

fun createShopService(): ShopService = InMemoryShopStore.seeded()

fun Application.shopsModule(shopService: ShopService) {
    routing {
        authenticate(JWT_AUTH_NAME) {
            requireRole(UserRole.BUYER, UserRole.SELLER) {
                get("/shops") {
                    call.respond(HttpStatusCode.OK, shopService.listShops())
                }

                get("/shops/{shopId}") {
                    val shopId = call.parameters["shopId"].orEmpty()
                    val shop = shopService.getShop(shopId)
                    if (shop == null) {
                        call.respond(
                            HttpStatusCode.NotFound,
                            ErrorResponse(code = "NOT_FOUND", message = "Shop not found"),
                        )
                        return@get
                    }
                    call.respond(HttpStatusCode.OK, shop)
                }

                get("/shops/{shopId}/menu") {
                    val shopId = call.parameters["shopId"].orEmpty()
                    val menu = shopService.menuFor(shopId)
                    if (menu == null) {
                        call.respond(
                            HttpStatusCode.NotFound,
                            ErrorResponse(code = "NOT_FOUND", message = "Shop not found"),
                        )
                        return@get
                    }
                    call.respond(HttpStatusCode.OK, menu)
                }
            }

            requireRole(UserRole.SELLER) {
                get("/me/shop") {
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
                    call.respond(HttpStatusCode.OK, shop)
                }

                put("/shops/{shopId}/status") {
                    val principal = call.principal<AuthenticatedUser>()
                    if (principal == null) {
                        call.respond(
                            HttpStatusCode.Unauthorized,
                            ErrorResponse(code = "UNAUTHORIZED", message = "Authentication required"),
                        )
                        return@put
                    }
                    val shopId = call.parameters["shopId"].orEmpty()
                    val request = call.receive<UpdateShopStatusRequest>()
                    when (val result = shopService.updateStatus(shopId, principal.userId, request.status)) {
                        is UpdateStatusResult.Updated -> {
                            call.respond(HttpStatusCode.OK, result.shop)
                        }

                        UpdateStatusResult.NotFound -> {
                            call.respond(
                                HttpStatusCode.NotFound,
                                ErrorResponse(code = "NOT_FOUND", message = "Shop not found"),
                            )
                        }

                        UpdateStatusResult.NotOwner -> {
                            call.respond(
                                HttpStatusCode.Forbidden,
                                ErrorResponse(code = "FORBIDDEN", message = "Not your shop"),
                            )
                        }
                    }
                }
            }
        }

        authenticate(JWT_AUTH_NAME) {
            shopMenuRoutes(shopService)
        }
    }
}
