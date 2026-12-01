package io.github.harshk160.limen.payment

import io.github.harshk160.limen.core.domain.ReportedUpiResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpiResponseParserTest {
    @Test
    fun parsesStandardSuccessResponseWithTxnRefPreference() {
        val parsed =
            parseUpiResponse(
                activityOk = true,
                response = "txnId=ABC&responseCode=00&Status=SUCCESS&txnRef=ORD1",
            )
        assertEquals(ReportedUpiResult.SUCCESS, parsed.result)
        assertEquals("ORD1", parsed.transactionRef)
    }

    @Test
    fun parsesLowercaseSuccessAndSuccessfulVariants() {
        val lower = parseUpiResponse(activityOk = true, response = "status=success")
        assertEquals(ReportedUpiResult.SUCCESS, lower.result)
        assertNull(lower.transactionRef)

        val successful = parseUpiResponse(activityOk = true, response = "STATUS=SUCCESSFUL&txnId=TX99")
        assertEquals(ReportedUpiResult.SUCCESS, successful.result)
        assertEquals("TX99", successful.transactionRef)
    }

    @Test
    fun parsesFailureFailedAndFailVariants() {
        val failure = parseUpiResponse(activityOk = true, response = "Status=FAILURE&txnId=1")
        assertEquals(ReportedUpiResult.FAILURE, failure.result)
        assertEquals("1", failure.transactionRef)

        assertEquals(
            ReportedUpiResult.FAILURE,
            parseUpiResponse(activityOk = true, response = "Status=FAILED").result,
        )
        assertEquals(
            ReportedUpiResult.FAILURE,
            parseUpiResponse(activityOk = true, response = "Status=fail").result,
        )
    }

    @Test
    fun parsesSubmittedAndPendingVariants() {
        val submitted = parseUpiResponse(activityOk = true, response = "Status=SUBMITTED")
        assertEquals(ReportedUpiResult.SUBMITTED, submitted.result)
        assertNull(submitted.transactionRef)

        val pending = parseUpiResponse(activityOk = true, response = "status=pending&ApprovalRefNo=APP7")
        assertEquals(ReportedUpiResult.SUBMITTED, pending.result)
        assertEquals("APP7", pending.transactionRef)
    }

    @Test
    fun mapsNullEmptyBlankGarbageBlankStatusAndUnknownStatusToNoResponse() {
        val cases =
            listOf(
                parseUpiResponse(activityOk = true, response = null),
                parseUpiResponse(activityOk = false, response = null),
                parseUpiResponse(activityOk = true, response = ""),
                parseUpiResponse(activityOk = true, response = "   "),
                parseUpiResponse(activityOk = true, response = "garbage"),
                parseUpiResponse(activityOk = true, response = "Status="),
                parseUpiResponse(activityOk = true, response = "Status=WEIRD&txnId=T1"),
            )

        cases.forEach { parsed ->
            assertEquals(ReportedUpiResult.NO_RESPONSE, parsed.result)
        }
        assertEquals("T1", cases.last().transactionRef)
        assertNull(cases.first().transactionRef)
    }

    @Test
    fun parsesResponseEvenWhenActivityOkIsFalse() {
        val parsed =
            parseUpiResponse(
                activityOk = false,
                response = "Status=FAILURE&txnId=CANCEL-1",
            )
        assertEquals(ReportedUpiResult.FAILURE, parsed.result)
        assertEquals("CANCEL-1", parsed.transactionRef)
    }

    @Test
    fun duplicateKeysPreferFirstOccurrence() {
        val parsed =
            parseUpiResponse(
                activityOk = true,
                response = "Status=FAILURE&Status=SUCCESS&txnId=FIRST&txnId=SECOND",
            )
        assertEquals(ReportedUpiResult.FAILURE, parsed.result)
        assertEquals("FIRST", parsed.transactionRef)
    }

    @Test
    fun trimsExtraSpacesAndHandlesMixedKeyCasing() {
        val parsed =
            parseUpiResponse(
                activityOk = true,
                response = "  sTaTuS =  sUcCeSs  &  APPROVALREFNO =  APP-42  ",
            )
        assertEquals(ReportedUpiResult.SUCCESS, parsed.result)
        assertEquals("APP-42", parsed.transactionRef)
    }

    @Test
    fun truncatesTransactionRefOver64Characters() {
        val longRef = "R".repeat(100)
        val parsed =
            parseUpiResponse(
                activityOk = true,
                response = "Status=SUCCESS&txnRef=$longRef",
            )
        assertEquals(ReportedUpiResult.SUCCESS, parsed.result)
        assertEquals(64, parsed.transactionRef?.length)
        assertEquals("R".repeat(64), parsed.transactionRef)
    }

    @Test
    fun selectsTransactionRefInPreferenceOrderSkippingBlankValues() {
        // txnRef > txnId > ApprovalRefNo
        val allThree =
            parseUpiResponse(
                activityOk = true,
                response = "ApprovalRefNo=APP1&txnId=TX1&txnRef=REF1&Status=SUCCESS",
            )
        assertEquals("REF1", allThree.transactionRef)

        // Blank txnRef falls through to txnId
        val blankTxnRef =
            parseUpiResponse(
                activityOk = true,
                response = "txnRef=   &ApprovalRefNo=APP1&txnId=TX1&Status=SUCCESS",
            )
        assertEquals("TX1", blankTxnRef.transactionRef)

        // Blank txnRef and absent txnId falls through to ApprovalRefNo
        val onlyApproval =
            parseUpiResponse(
                activityOk = true,
                response = "txnRef=&ApprovalRefNo=APP1&Status=SUCCESS",
            )
        assertEquals("APP1", onlyApproval.transactionRef)
    }

    @Test
    fun launchResultToStringRedactsRawResponse() {
        val returned = UpiLaunchResult.Returned(activityOk = true, response = "Status=SUCCESS&txnId=SECRET99")
        assertFalse(returned.toString().contains("SECRET99"))
        assertTrue(returned.toString().contains("<redacted>"))
    }
}
