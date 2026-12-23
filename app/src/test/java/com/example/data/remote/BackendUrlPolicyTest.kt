package com.example.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackendUrlPolicyTest {
    @Test fun acceptsHttpsProductionUrl() {
        assertEquals("https://api.joyoapp.com/", BackendUrlPolicy.resolve("https://api.joyoapp.com", false))
    }

    @Test fun preservesAndNormalizesBasePath() {
        assertEquals("https://api.joyoapp.com/v1/", BackendUrlPolicy.resolve("https://api.joyoapp.com/v1", false))
    }

    @Test fun trimsWhitespace() {
        assertEquals("https://api.joyoapp.com/", BackendUrlPolicy.resolve(" https://api.joyoapp.com/ ", false))
    }

    @Test fun preservesPercentEncodedBasePath() {
        assertEquals("https://api.joyoapp.com/my%20api/", BackendUrlPolicy.resolve("https://api.joyoapp.com/my%20api", false))
    }

    @Test fun preservesEncodedSlashInBasePath() {
        assertEquals("https://api.joyoapp.com/v1%2Fprivate/", BackendUrlPolicy.resolve("https://api.joyoapp.com/v1%2Fprivate", false))
    }

    @Test fun acceptsIpv6LoopbackOnlyInDebug() {
        assertEquals("http://[::1]:8080/", BackendUrlPolicy.resolve("http://[::1]:8080", true))
        assertNull(BackendUrlPolicy.resolve("http://[::1]:8080", false))
    }

    @Test fun rejectsOpaqueAndDotOnlyUrls() {
        assertNull(BackendUrlPolicy.resolve("https:api.joyoapp.com", false))
    }

    @Test fun acceptsEmulatorLoopbackHttpOnlyInDebug() {
        assertEquals("http://10.0.2.2:8080/", BackendUrlPolicy.resolve("http://10.0.2.2:8080", true))
        assertNull(BackendUrlPolicy.resolve("http://10.0.2.2:8080", false))
    }

    @Test fun acceptsLocalhostHttpOnlyInDebug() {
        assertEquals("http://localhost:8080/", BackendUrlPolicy.resolve("http://localhost:8080", true))
        assertNull(BackendUrlPolicy.resolve("http://localhost:8080", false))
    }

    @Test fun rejectsPlainHttpForRemoteHost() {
        assertNull(BackendUrlPolicy.resolve("http://api.joyoapp.com", true))
    }

    @Test fun rejectsPlaceholderAndEmptyValues() {
        assertNull(BackendUrlPolicy.resolve("", true))
        assertNull(BackendUrlPolicy.resolve("MY_KARSIMA_API_BASE_URL", true))
    }

    @Test fun rejectsCredentialsInUrl() {
        assertNull(BackendUrlPolicy.resolve("https://user:pass@api.joyoapp.com", false))
    }

    @Test fun rejectsQueryAndFragment() {
        assertNull(BackendUrlPolicy.resolve("https://api.joyoapp.com?token=x", false))
        assertNull(BackendUrlPolicy.resolve("https://api.joyoapp.com/#section", false))
    }

    @Test fun rejectsMalformedOrUnsupportedUrls() {
        assertNull(BackendUrlPolicy.resolve("not a url", false))
        assertNull(BackendUrlPolicy.resolve("ftp://api.joyoapp.com", false))
        assertNull(BackendUrlPolicy.resolve("https:///missing-host", false))
    }

    @Test fun rejectsInvalidPorts() {
        assertNull(BackendUrlPolicy.resolve("https://api.joyoapp.com:0", false))
        assertNull(BackendUrlPolicy.resolve("https://api.joyoapp.com:70000", false))
    }
}
