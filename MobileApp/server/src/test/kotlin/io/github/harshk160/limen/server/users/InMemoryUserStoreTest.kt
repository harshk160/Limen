package io.github.harshk160.limen.server.users

import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.server.users.internal.InMemoryUserStore
import io.github.harshk160.limen.server.users.internal.PasswordHasher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class InMemoryUserStoreTest {
    private val demoPassword = "test-demo-password"
    private val store =
        InMemoryUserStore.seeded(
            passwordHasher = PasswordHasher(iterations = 1_000),
            demoPassword = demoPassword,
        )

    @Test
    fun seededUsersExistWithExpectedIdsAndRoles() {
        val expected =
            listOf(
                Triple("u-buyer-1", "buyer1@limen.demo", setOf(UserRole.BUYER)),
                Triple("u-buyer-2", "buyer2@limen.demo", setOf(UserRole.BUYER)),
                Triple("u-seller-1", "shop1@limen.demo", setOf(UserRole.SELLER)),
                Triple("u-seller-2", "shop2@limen.demo", setOf(UserRole.SELLER)),
                Triple("u-seller-3", "shop3@limen.demo", setOf(UserRole.SELLER)),
            )

        for ((id, email, roles) in expected) {
            val user = store.findById(id)
            assertNotNull(user, "Seeded user $id missing")
            assertEquals(email, user.email)
            assertEquals(roles, user.roles)
        }
        assertNull(store.findById("u-does-not-exist"))
    }

    @Test
    fun authenticateSucceedsFailsAndHandlesUnknownEmail() {
        val authenticated = store.authenticate("buyer1@limen.demo", demoPassword)
        assertNotNull(authenticated)
        assertEquals("u-buyer-1", authenticated.id)
        assertEquals(setOf(UserRole.BUYER), authenticated.roles)

        assertNull(store.authenticate("buyer1@limen.demo", "wrong-password"))
        assertNull(store.authenticate("nobody@limen.demo", demoPassword))
    }

    @Test
    fun authenticateMatchesEmailCaseInsensitivelyAndTrimsWhitespace() {
        val user = store.authenticate("  SHOP1@Limen.DEMO  ", demoPassword)
        assertNotNull(user)
        assertEquals("u-seller-1", user.id)
        assertEquals("shop1@limen.demo", user.email)
        assertEquals(setOf(UserRole.SELLER), user.roles)
    }
}
