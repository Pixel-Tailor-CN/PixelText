package vip.mystery0.pixel.text.domain.service

import org.junit.Assert.assertEquals
import org.junit.Test
import vip.mystery0.pixel.text.domain.service.ServiceMessageSource.*

class ServiceMessageClassifierTest {
    @Test fun manualChoicesWinAgainstEveryCombinationOfLowerPrioritySignals() {
        for (group in listOf(false, true)) for (contact in listOf(false, true)) {
            for (profile in listOf(false, true)) {
                assertEquals(ServiceMessageDecision(true, MANUAL_SERVICE),
                    ServiceMessageClassifier.classify("13800000000", ServiceMessageOverride.SERVICE, group, contact, profile))
                assertEquals(ServiceMessageDecision(false, MANUAL_PERSONAL),
                    ServiceMessageClassifier.classify("10690000001", ServiceMessageOverride.PERSONAL, group, contact, profile))
            }
        }
    }

    @Test fun groupThenContactThenExactProfilePrecedePatterns() {
        assertEquals(ServiceMessageDecision(false, GROUP_CHAT),
            ServiceMessageClassifier.classify("95588", isGroup = true, isContact = true, hasProfile = true))
        assertEquals(ServiceMessageDecision(false, GROUP_CHAT),
            ServiceMessageClassifier.classify("Google", isGroup = true))
        assertEquals(ServiceMessageDecision(false, CONTACT),
            ServiceMessageClassifier.classify("10699", isContact = true, hasProfile = true))
        assertEquals(ServiceMessageDecision(false, CONTACT),
            ServiceMessageClassifier.classify("CMCC", isContact = true))
        assertEquals(ServiceMessageDecision(true, SENDER_PROFILE),
            ServiceMessageClassifier.classify("13800000000", hasProfile = true))
        assertEquals(ServiceMessageDecision(true, SENDER_PROFILE),
            ServiceMessageClassifier.classify("10086", hasProfile = true))
    }

    @Test fun personalNumbersRemainVisible() {
        personal("13000000000", "19900000000", "+86 138-0000-0000", "0086 (186) 0000 0000",
            "010-12345678", "(0755) 1234 5678", "+86 021 12345678", "0086 020 1234567",
            "+1 (415) 555-0100", "+95 123456789", "+12345678901", "00441234567890")
    }

    @Test fun channelsAndExtensionsAreNotLimitedToEightDigits() {
        service("106", "1065", "106800000000", "10690000000000000001", "+86 1069-00000000",
            "0086-10086", "10010", "10000", "1008612345678", "101001234", "95588",
            "9558800000", "96001", "961234567890", "12306", "12315", "12345123456")
    }

    @Test fun shortCodesAndAsciiSenderIds() {
        service("000", "11183", "40012345", "80012345", "Google", "Apple", "CMCC", "BankOfChina", "Bank-42")
        personal("00", "223456788")
    }

    @Test fun landlineLengthEdgesAndUnknownMobileRangesStayPersonal() {
        personal("010123456", "0101234567", "075512345678", "0755123456789", "12912345678")
    }

    @Test fun enterpriseHotlinesRequireTenDigitsBeyondTheShortCodeRange() {
        service("4001234567", "8001234567", "+86 400-123-4567", "0086 800 123 4567")
        personal("400123456", "800123456", "40012345678", "80012345678")
        assertEquals(ServiceMessageDecision(false, CONTACT),
            ServiceMessageClassifier.classify("4001234567", isContact = true))
    }

    @Test fun malformedInputsRemainPersonal() {
        personal("", " ", "- ( )", "++", "+86", "0086", "10/69", "1069#", "95.588", "１２３", "测试")
    }

    private fun personal(vararg addresses: String) = addresses.forEach {
        assertEquals(it, ServiceMessageDecision(false, DEFAULT_PERSONAL), ServiceMessageClassifier.classify(it))
    }

    private fun service(vararg addresses: String) = addresses.forEach {
        assertEquals(it, ServiceMessageDecision(true, NUMBER_PATTERN), ServiceMessageClassifier.classify(it))
    }
}
