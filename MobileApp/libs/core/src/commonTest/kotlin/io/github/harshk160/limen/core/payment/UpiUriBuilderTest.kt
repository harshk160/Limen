package io.github.harshk160.limen.core.payment

import io.github.harshk160.limen.core.money.Money
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class UpiUriBuilderTest {
    @Test
    fun buildsExactStandardUpiPayUri() {
        val uri =
            buildUpiPayUri(
                payeeUpiId = "demo@upi",
                payeeName = "Limen",
                amount = Money(16_800L),
                note = "Limen order abc123",
            )
        assertEquals(
            "upi://pay?pa=demo@upi&pn=Limen&am=168.00&cu=INR&tn=Limen%20order%20abc123",
            uri,
        )
    }

    @Test
    fun keepsAtSignLiteralInPayeeAddressForExactOrderUri() {
        val uri =
            buildUpiPayUri(
                payeeUpiId = "name@okaxis",
                payeeName = "Limen",
                amount = Money(1_575L),
                note = "Limen order ab12cd",
            )
        assertEquals(
            "upi://pay?pa=name@okaxis&pn=Limen&am=15.75&cu=INR&tn=Limen%20order%20ab12cd",
            uri,
        )
        val paPart = uri.substringAfter("pa=").substringBefore("&")
        assertFalse(paPart.contains("%40"), "pa must not contain %40")
        assertFalse(paPart.contains("%2540"), "pa must not contain %2540")
    }

    @Test
    fun stillEncodesSpecialCharactersInPayeeAddressAndAtSignInOtherFields() {
        val uri =
            buildUpiPayUri(
                payeeUpiId = "user+1%20 test@okbank",
                payeeName = "Shop@Campus",
                amount = Money(1_000L),
                note = "Order @ counter",
            )
        assertEquals(
            "upi://pay?pa=user%2B1%2520%20test@okbank&pn=Shop%40Campus&am=10.00&cu=INR&tn=Order%20%40%20counter",
            uri,
        )
        val paPart = uri.substringAfter("pa=").substringBefore("&")
        assertFalse(paPart.contains("%40"), "pa must not contain %40")
        assertFalse(paPart.contains("%2540"), "pa must not contain %2540")
    }

    @Test
    fun percentEncodesSpacesAmpersandsAndUtf8RupeeSign() {
        val uri =
            buildUpiPayUri(
                payeeUpiId = "shop_1-a.b~c@okbank",
                payeeName = "Chai & Snacks \u20B9",
                amount = Money(25_050L),
                note = "Tea & Bun \u20B9250.50",
            )
        assertEquals(
            "upi://pay?pa=shop_1-a.b~c@okbank&pn=Chai%20%26%20Snacks%20%E2%82%B9&am=250.50&cu=INR&tn=Tea%20%26%20Bun%20%E2%82%B9250.50",
            uri,
        )
    }

    @Test
    fun formatsAmountEdgeCasesUsingIntegerPaiseMath() {
        assertEquals(
            "upi://pay?pa=a@b&pn=P&am=0.05&cu=INR&tn=n",
            buildUpiPayUri("a@b", "P", Money(5L), "n"),
        )
        assertEquals(
            "upi://pay?pa=a@b&pn=P&am=1.00&cu=INR&tn=n",
            buildUpiPayUri("a@b", "P", Money(100L), "n"),
        )
        assertEquals(
            "upi://pay?pa=a@b&pn=P&am=168.00&cu=INR&tn=n",
            buildUpiPayUri("a@b", "P", Money(16_800L), "n"),
        )
        assertEquals(
            "upi://pay?pa=a@b&pn=P&am=100000.00&cu=INR&tn=n",
            buildUpiPayUri("a@b", "P", Money(10_000_000L), "n"),
        )
    }
}
