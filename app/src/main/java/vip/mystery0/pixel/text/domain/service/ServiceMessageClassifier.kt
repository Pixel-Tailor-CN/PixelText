package vip.mystery0.pixel.text.domain.service

enum class ServiceMessageSource {
    MANUAL_SERVICE, MANUAL_PERSONAL, GROUP_CHAT, CONTACT, SENDER_PROFILE, NUMBER_PATTERN, DEFAULT_PERSONAL,
}

data class ServiceMessageDecision(val isService: Boolean, val source: ServiceMessageSource)

object ServiceMessageClassifier {
    private val mobile = Regex("1[3-9][0-9]{9}")
    private val landline = Regex("0[1-9][0-9]{8,11}")
    private val service = Regex("106[0-9]*|(?:100|101|123)[0-9]{2,}|9[56][0-9]{3,}|(?:400|800)[0-9]{7}|[0-9]{3,8}")

    fun classify(
        address: String,
        override: ServiceMessageOverride? = null,
        isGroup: Boolean = false,
        isContact: Boolean = false,
        hasProfile: Boolean = false,
    ): ServiceMessageDecision {
        val source = when {
            override == ServiceMessageOverride.SERVICE -> ServiceMessageSource.MANUAL_SERVICE
            override == ServiceMessageOverride.PERSONAL -> ServiceMessageSource.MANUAL_PERSONAL
            isGroup -> ServiceMessageSource.GROUP_CHAT
            isContact -> ServiceMessageSource.CONTACT
            hasProfile -> ServiceMessageSource.SENDER_PROFILE
            matchesPattern(address) -> ServiceMessageSource.NUMBER_PATTERN
            else -> ServiceMessageSource.DEFAULT_PERSONAL
        }
        return ServiceMessageDecision(
            source == ServiceMessageSource.MANUAL_SERVICE || source == ServiceMessageSource.SENDER_PROFILE ||
                source == ServiceMessageSource.NUMBER_PATTERN,
            source,
        )
    }

    private fun matchesPattern(address: String): Boolean {
        val number = address.compactAddress().domesticNumber()
        if (number.startsWith('+') || mobile.matches(number) || landline.matches(number)) return false
        return service.matches(number) || number.any { it in 'A'..'Z' || it in 'a'..'z' }
    }
}
