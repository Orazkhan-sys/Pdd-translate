package com.example.pddtranslator

import org.junit.Assert.*
import org.junit.Test

/** Regression checks for the Play-facing disclosure and public policy URL. */
class PlayPolicyTest {
    @Test fun accessibilityConsentMentionsScopeAndPurpose() {
        val msg = AccessibilityDisclosure.message
        assertTrue(msg.contains("AccessibilityService"))
        assertTrue(msg.contains("Pinduoduo"))
        assertTrue(msg.contains("китайских и английских"))
        assertTrue(msg.contains("имена"))
        assertTrue(msg.contains("адреса"))
        assertTrue(msg.contains("снимок"))
        assertTrue(msg.contains("не сохраняются"))
        assertTrue(msg.contains("русский перевод"))
    }

    @Test fun userCanRefuseAndRevokeAccess() {
        assertTrue(AccessibilityDisclosure.message.contains("отказаться"))
        assertTrue(AccessibilityDisclosure.message.contains("отключить"))
        assertTrue(AccessibilityDisclosure.message.contains("не отправляется на сервер разработчика"))
    }

    @Test fun inaccessibleOrUnsafePolicyUrlCannotBeShownAsOfficial() {
        for (url in listOf(
            "", " ", "http://example.com/privacy", "javascript:alert(1)",
            "file:///privacy-policy.html", "https://localhost/policy",
            "https://example.local/policy", "https://user:pass@example.com/policy",
            "https://example.com/policy#private", "not a URL"
        )) assertFalse("Unsafe policy URL accepted: " + url,
            PublicPrivacyPolicy.isValidUrl(url))
    }

    @Test fun onlyHttpsPublicAddressesAreEligible() {
        assertTrue(PublicPrivacyPolicy.isValidUrl("https://example.com/privacy-policy"))
        assertTrue(PublicPrivacyPolicy.isValidUrl("HTTPS://example.org/privacy"))
        assertFalse(PublicPrivacyPolicy.isValidUrl("https://"))
    }
}
