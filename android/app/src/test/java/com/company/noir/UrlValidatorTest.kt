package com.company.noir

import com.company.noir.core.UrlValidator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlValidatorTest {

    @Test
    fun allowsPublicHttpsAndHttp() {
        assertTrue(UrlValidator.validateHttpUrl("https://v3-cinemeta.strem.io/manifest.json").isValid)
        assertTrue(UrlValidator.validateHttpUrl("http://example.com/stream.m3u8").isValid)
    }

    @Test
    fun blocksPrivateAndMetadataAddressesByDefault() {
        assertFalse(UrlValidator.validateHttpUrl("http://127.0.0.1:8080/test").isValid)
        assertFalse(UrlValidator.validateHttpUrl("http://192.168.1.10/media").isValid)
        assertFalse(UrlValidator.validateHttpUrl("http://169.254.169.254/latest/meta-data").isValid)
        assertFalse(UrlValidator.validateHttpUrl("file:///etc/passwd").isValid)
    }

    @Test
    fun allowsLanWhenOptedInButNeverMetadata() {
        assertTrue(UrlValidator.validateHttpUrl("http://192.168.1.10:8096", allowLan = true).isValid)
        assertFalse(UrlValidator.validateHttpUrl("http://169.254.169.254/latest", allowLan = true).isValid)
    }

    @Test
    fun detectsCloudStreamPackages() {
        assertTrue(UrlValidator.isCloudStreamPackage("https://example.com/plugin.cs3"))
        assertFalse(UrlValidator.isCloudStreamPackage("https://example.com/manifest.json"))
    }
}
