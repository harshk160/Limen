package io.github.harshk160.limen.server.users.internal

import io.github.harshk160.limen.core.domain.UserRole
import io.github.harshk160.limen.server.users.api.User
import io.github.harshk160.limen.server.users.api.UserService
import java.util.Locale

internal class InMemoryUserStore(
    private val passwordHasher: PasswordHasher,
    seededUsers: List<Pair<User, String>>,
) : UserService {
    private data class StoredUser(
        val user: User,
        val passwordHash: String,
    )

    private val dummyPasswordHash: String = passwordHasher.hash("limen-dummy-timing-sentinel")
    private val byId: Map<String, StoredUser>
    private val byEmail: Map<String, StoredUser>

    init {
        val records =
            seededUsers.map { (user, rawPassword) ->
                val normalizedEmail = normalizeEmail(user.email)
                StoredUser(
                    user = user.copy(email = normalizedEmail),
                    passwordHash = passwordHasher.hash(rawPassword),
                )
            }
        byId = records.associateBy { it.user.id }
        byEmail = records.associateBy { it.user.email }
    }

    override fun authenticate(
        email: String,
        password: String,
    ): User? {
        val normalized = normalizeEmail(email)
        val record = byEmail[normalized]
        if (record == null) {
            passwordHasher.verify(password, dummyPasswordHash)
            return null
        }
        return if (passwordHasher.verify(password, record.passwordHash)) {
            record.user
        } else {
            null
        }
    }

    override fun findById(id: String): User? = byId[id]?.user

    companion object {
        private fun normalizeEmail(email: String): String = email.trim().lowercase(Locale.ROOT)

        fun seeded(
            passwordHasher: PasswordHasher,
            demoPassword: String,
        ): InMemoryUserStore {
            val users =
                listOf(
                    User(
                        id = "u-buyer-1",
                        email = "buyer1@limen.demo",
                        displayName = "Buyer One",
                        roles = setOf(UserRole.BUYER),
                    ) to demoPassword,
                    User(
                        id = "u-buyer-2",
                        email = "buyer2@limen.demo",
                        displayName = "Buyer Two",
                        roles = setOf(UserRole.BUYER),
                    ) to demoPassword,
                    User(
                        id = "u-seller-1",
                        email = "shop1@limen.demo",
                        displayName = "Campus Chai & Snacks",
                        roles = setOf(UserRole.SELLER),
                    ) to demoPassword,
                    User(
                        id = "u-seller-2",
                        email = "shop2@limen.demo",
                        displayName = "South Spice Express",
                        roles = setOf(UserRole.SELLER),
                    ) to demoPassword,
                    User(
                        id = "u-seller-3",
                        email = "shop3@limen.demo",
                        displayName = "Night Owl Rolls",
                        roles = setOf(UserRole.SELLER),
                    ) to demoPassword,
                )
            return InMemoryUserStore(passwordHasher, users)
        }
    }
}
