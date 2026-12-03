package io.github.harshk160.limen.server.shops

import io.github.harshk160.limen.core.ErrorResponse
import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.core.dto.MenuItemInput
import io.github.harshk160.limen.core.menu.MenuValidationError
import io.github.harshk160.limen.server.auth.AuthenticatedUser
import io.github.harshk160.limen.server.auth.requireRole
import io.github.harshk160.limen.server.shops.api.MenuChangeResult
import io.github.harshk160.limen.server.shops.api.ShopService
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.post
import io.ktor.server.routing.put

internal fun Route.shopMenuRoutes(shopService: ShopService) {
    requireRole(UserRole.SELLER) {
        post("/shop/menu") {
            val principal = call.requirePrincipalOrRespond() ?: return@post
            val input = call.receive<MenuItemInput>()
            call.respondMenuChange(
                result = shopService.addMenuItem(ownerUserId = principal.userId, input = input),
                changedStatus = HttpStatusCode.Created,
            )
        }

        put("/shop/menu/{itemId}") {
            val principal = call.requirePrincipalOrRespond() ?: return@put
            val itemId = call.parameters["itemId"].orEmpty()
            val input = call.receive<MenuItemInput>()
            call.respondMenuChange(
                result =
                shopService.updateMenuItem(
                    ownerUserId = principal.userId,
                    itemId = itemId,
                    input = input,
                ),
                changedStatus = HttpStatusCode.OK,
            )
        }

        delete("/shop/menu/{itemId}") {
            val principal = call.requirePrincipalOrRespond() ?: return@delete
            val itemId = call.parameters["itemId"].orEmpty()
            call.respondMenuChange(
                result =
                shopService.deleteMenuItem(
                    ownerUserId = principal.userId,
                    itemId = itemId,
                ),
                changedStatus = HttpStatusCode.OK,
            )
        }
    }
}

private suspend fun ApplicationCall.requirePrincipalOrRespond(): AuthenticatedUser? {
    val principal = principal<AuthenticatedUser>()
    if (principal == null) {
        respond(
            HttpStatusCode.Unauthorized,
            ErrorResponse(code = "UNAUTHORIZED", message = "Authentication required"),
        )
    }
    return principal
}

private suspend fun ApplicationCall.respondMenuChange(
    result: MenuChangeResult,
    changedStatus: HttpStatusCode,
) {
    when (result) {
        is MenuChangeResult.Changed -> {
            respond(changedStatus, result.item)
        }

        MenuChangeResult.Deleted -> {
            respond(HttpStatusCode.NoContent)
        }

        MenuChangeResult.NoShop -> {
            respond(
                HttpStatusCode.NotFound,
                ErrorResponse(code = "NOT_FOUND", message = "Shop not found"),
            )
        }

        MenuChangeResult.ItemNotFound -> {
            respond(
                HttpStatusCode.NotFound,
                ErrorResponse(code = "NOT_FOUND", message = "Menu item not found"),
            )
        }

        is MenuChangeResult.Invalid -> {
            respond(
                HttpStatusCode.BadRequest,
                ErrorResponse(
                    code = "INVALID_MENU_ITEM",
                    message = result.error.toApiMessage(),
                ),
            )
        }

        MenuChangeResult.DuplicateName -> {
            respond(
                HttpStatusCode.Conflict,
                ErrorResponse(
                    code = "DUPLICATE_ITEM_NAME",
                    message = "This shop already has an item with that name.",
                ),
            )
        }

        MenuChangeResult.LimitReached -> {
            respond(
                HttpStatusCode.Conflict,
                ErrorResponse(
                    code = "MENU_LIMIT_REACHED",
                    message = "A shop can have at most 50 menu items.",
                ),
            )
        }
    }
}

private fun MenuValidationError.toApiMessage(): String = when (this) {
    MenuValidationError.NameBlank -> "Item name is required."
    MenuValidationError.NameTooLong -> "Item name must be at most 60 characters."
    MenuValidationError.NameHasControlCharacters -> "Item name contains invalid characters."
    MenuValidationError.PriceOutOfRange -> "Price must be between \u20B90.01 and \u20B91000.00."
}
