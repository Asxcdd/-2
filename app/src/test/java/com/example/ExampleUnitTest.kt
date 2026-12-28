package com.example

import com.example.data.AppThemePreset
import com.example.data.AppUpdateConfig
import com.example.data.BYTES_PER_MB
import com.example.data.BlockReason
import com.example.data.DataFormatter
import com.example.data.GiftDefinition
import com.example.data.GiftQuotaEngine
import com.example.data.GiftStatus
import com.example.data.GiftTimeFormatter
import com.example.data.PersistedSession
import com.example.data.QuotaAlertEvaluator
import com.example.data.QuotaAlertLevel
import com.example.data.QuotaGaugeStyle
import com.example.data.QuotaStatusSnapshot
import com.example.data.TopAppUsage
import com.example.data.TopAppsCodec
import com.example.data.UserGift
import com.example.data.UserGiftsCodec
import com.example.data.roundMbTo2Decimals
import com.example.updater.AppUpdateManager
import com.example.updater.RemoteVersionInfo
import com.example.updater.UpdateCheckResult
import com.example.updater.UpdateDialogState
import com.example.updater.canDismissUpdateState
import com.example.vpn.AppDomainCatalog
import com.example.vpn.Ipv4PacketCodec
import com.example.vpn.PacketDomainInspector
import com.example.vpn.TlsSniResult
import com.example.vpn.TokenBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

class ExampleUnitTest {

    @Test
    fun `quota status blocks traffic when used reaches limit or inactive`() {
        val allowed = QuotaStatusSnapshot(
            isLoggedIn = true,
            username = "alex",
            quotaLimitMb = 100L,
            usedBytes = (100L * BYTES_PER_MB) - 1L,
            isActive = true
        )
        assertFalse(allowed.shouldBlockTraffic)
        assertNull(allowed.blockReason)

        val exactLimitReached = allowed.copy(usedBytes = 100L * BYTES_PER_MB)
        assertTrue(exactLimitReached.shouldBlockTraffic)
        assertEquals(BlockReason.QUOTA_EXCEEDED, exactLimitReached.blockReason)

        val pausedByAdmin = allowed.copy(isActive = false)
        assertTrue(pausedByAdmin.shouldBlockTraffic)
        assertEquals(BlockReason.ACCOUNT_DISABLED, pausedByAdmin.blockReason)
    }

    @Test
    fun `persisted session enforces block when logged out and tracks fractional MB`() {
        val loggedOut = PersistedSession(isLoggedIn = false, isActive = true, quotaLimitMb = 500L)
        assertTrue(loggedOut.shouldBlockTraffic)

        val fractional = PersistedSession(
            isLoggedIn = true,
            username = "alex",
            quotaLimitMb = 10L,
            usedMb = 2.54,
            isActive = true
        )
        assertFalse(fractional.shouldBlockTraffic)
        assertEquals(2.54, roundMbTo2Decimals(2.544), 0.001)
    }

    @Test
    fun `data formatter renders Arabic MB and GB cleanly`() {
        assertEquals("50 ميجابايت", DataFormatter.formatMb(50L))
        assertEquals("2.00 جيجابايت", DataFormatter.formatMb(2048L))
        assertEquals("1.50 جيجابايت", DataFormatter.formatBytes(1536L * BYTES_PER_MB))
        assertEquals("2.50 ميجابايت", DataFormatter.formatBytes((2.5 * BYTES_PER_MB).toLong()))
        assertEquals("125.50 ميجابايت", DataFormatter.formatMbDouble(125.5))
    }

    @Test
    fun `quota alert evaluator triggers 75 and 90 once per cycle and resets on new cycle or below 75`() {
        val limit = 100L
        val cycle1 = 1000L

        // Below 75% -> no alert
        val step1 = QuotaAlertEvaluator.evaluate(
            isLoggedIn = true,
            isActive = true,
            quotaLimitMb = limit,
            usedBytes = 70L * BYTES_PER_MB,
            sessionCycleTs = cycle1,
            lastAlertedCycleTs = 0L,
            lastAlertedThresholdPct = 0
        )
        assertNull(step1.alertToSend)

        // Hits 75% -> WARNING_75
        val step2 = QuotaAlertEvaluator.evaluate(
            isLoggedIn = true,
            isActive = true,
            quotaLimitMb = limit,
            usedBytes = 76L * BYTES_PER_MB,
            sessionCycleTs = cycle1,
            lastAlertedCycleTs = step1.updatedCycleTs,
            lastAlertedThresholdPct = step1.updatedThresholdPct
        )
        assertEquals(QuotaAlertLevel.WARNING_75, step2.alertToSend)
        assertEquals(75, step2.updatedThresholdPct)

        // Repeated check at 80% -> no duplicate alert
        val step3 = QuotaAlertEvaluator.evaluate(
            isLoggedIn = true,
            isActive = true,
            quotaLimitMb = limit,
            usedBytes = 80L * BYTES_PER_MB,
            sessionCycleTs = cycle1,
            lastAlertedCycleTs = step2.updatedCycleTs,
            lastAlertedThresholdPct = step2.updatedThresholdPct
        )
        assertNull(step3.alertToSend)

        // Hits 90% -> WARNING_90
        val step4 = QuotaAlertEvaluator.evaluate(
            isLoggedIn = true,
            isActive = true,
            quotaLimitMb = limit,
            usedBytes = 91L * BYTES_PER_MB,
            sessionCycleTs = cycle1,
            lastAlertedCycleTs = step3.updatedCycleTs,
            lastAlertedThresholdPct = step3.updatedThresholdPct
        )
        assertEquals(QuotaAlertLevel.WARNING_90, step4.alertToSend)
        assertEquals(90, step4.updatedThresholdPct)

        // Repeated check at 95% -> no duplicate alert
        val step5 = QuotaAlertEvaluator.evaluate(
            isLoggedIn = true,
            isActive = true,
            quotaLimitMb = limit,
            usedBytes = 95L * BYTES_PER_MB,
            sessionCycleTs = cycle1,
            lastAlertedCycleTs = step4.updatedCycleTs,
            lastAlertedThresholdPct = step4.updatedThresholdPct
        )
        assertNull(step5.alertToSend)

        // New cycle at 78% triggers fresh WARNING_75
        val step6 = QuotaAlertEvaluator.evaluate(
            isLoggedIn = true,
            isActive = true,
            quotaLimitMb = limit,
            usedBytes = 78L * BYTES_PER_MB,
            sessionCycleTs = 2000L,
            lastAlertedCycleTs = step5.updatedCycleTs,
            lastAlertedThresholdPct = step5.updatedThresholdPct
        )
        assertEquals(QuotaAlertLevel.WARNING_75, step6.alertToSend)
        assertEquals(2000L, step6.updatedCycleTs)

        // Admin reduces usage back below 75% -> threshold resets to 0
        val step7 = QuotaAlertEvaluator.evaluate(
            isLoggedIn = true,
            isActive = true,
            quotaLimitMb = limit,
            usedBytes = 20L * BYTES_PER_MB,
            sessionCycleTs = 2000L,
            lastAlertedCycleTs = step6.updatedCycleTs,
            lastAlertedThresholdPct = step6.updatedThresholdPct
        )
        assertNull(step7.alertToSend)
        assertEquals(0, step7.updatedThresholdPct)
    }

    @Test
    fun `top apps codec encodes and decodes cleanly`() {
        val sample = listOf(
            TopAppUsage("YouTube | Video", "com.google.android.youtube", 312.456),
            TopAppUsage("Chrome", "com.android.chrome", 89.12)
        )
        val encoded = TopAppsCodec.encode(sample)
        val decoded = TopAppsCodec.decode(encoded)
        assertEquals(2, decoded.size)
        assertEquals("com.google.android.youtube", decoded[0].packageName)
        assertEquals("YouTube   Video", decoded[0].appName)
        assertEquals(312.46, decoded[0].usedMb, 0.001)
        assertEquals("com.android.chrome", decoded[1].packageName)
    }

    @Test
    fun `app update manager compares versionCode and parses app_config and version json`() {
        assertTrue(AppUpdateManager.isNewerVersion(remoteVersionCode = 2, installedVersionCode = 1))
        assertFalse(AppUpdateManager.isNewerVersion(remoteVersionCode = 1, installedVersionCode = 1))

        val json = """
            {
              "versionCode": 3,
              "versionName": "1.2.0",
              "apkUrl": "https://github.com/user/repo/releases/download/v1.2.0/app.apk",
              "apkSizeMb": 14.25,
              "releaseNotes": "تحسينات في الأداء",
              "forceUpdate": true
            }
        """.trimIndent()
        val parsed = AppUpdateManager.parseVersionJson(json, installedVersionCode = 2)
        assertTrue(parsed is UpdateCheckResult.UpdateAvailable)
        val info = (parsed as UpdateCheckResult.UpdateAvailable).info
        assertEquals(3, info.versionCode)
        assertEquals("1.2.0", info.versionName)
        assertEquals(14.25, info.apkSizeMb, 0.001)
        assertTrue(info.forceUpdate)

        val sameVersion = AppUpdateManager.parseVersionJson(json, installedVersionCode = 3)
        assertTrue(sameVersion is UpdateCheckResult.UpToDate)

        val firebaseConfig = AppUpdateConfig(
            latestVersionCode = 5,
            latestVersionName = "2.0.0",
            apkUrl = "https://example.com/app-v2.apk",
            apkSizeMb = 18.75,
            updateNotes = "دعم تحديد السرعة وحظر التطبيقات",
            forceUpdate = true
        )
        val fromConfig = AppUpdateManager.fromAppConfig(firebaseConfig, installedVersionCode = 4)
        assertTrue(fromConfig is UpdateCheckResult.UpdateAvailable)
        val configInfo = (fromConfig as UpdateCheckResult.UpdateAvailable).info
        assertEquals(5, configInfo.versionCode)
        assertEquals(18.75, configInfo.apkSizeMb, 0.001)
        assertEquals("دعم تحديد السرعة وحظر التطبيقات", configInfo.releaseNotes)
        assertTrue(configInfo.forceUpdate)
    }

    @Test
    fun `token bucket enforces rate limit and refills with elapsed time`() {
        var fakeNanos = 0L
        val bucket = TokenBucket(
            bytesPerSecond = 20_000L,
            burstBytes = 20_000L,
            nanoTimeProvider = { fakeNanos }
        )

        // Initial burst of 20KB succeeds immediately
        assertEquals(0L, bucket.tryConsumeOrDelayMs(16_000))
        // Next 8KB exceeds remaining 4KB -> needs 4KB / 20KBps = 200ms wait
        val waitMs = bucket.tryConsumeOrDelayMs(8_000)
        assertEquals(200L, waitMs)

        // Advance clock by 200ms -> 4KB refilled, total 8KB now available
        fakeNanos += 200_000_000L
        assertEquals(0L, bucket.tryConsumeOrDelayMs(8_000))
    }

    @Test
    fun `ipv4 packet codec builds and parses tcp and udp packets with valid checksums`() {
        val srcIp = 0x0A000002 // 10.0.0.2
        val dstIp = 0x08080808 // 8.8.8.8
        val payload = "hello-dns".toByteArray()

        val udpRaw = Ipv4PacketCodec.buildUdpPacket(srcIp, dstIp, 51234, 53, payload)
        assertEquals(0, Ipv4PacketCodec.computeIpv4Checksum(udpRaw, 0, 20))
        assertEquals(
            0,
            Ipv4PacketCodec.computeTransportChecksum(
                srcIp = srcIp,
                dstIp = dstIp,
                protocol = Ipv4PacketCodec.PROTO_UDP,
                segment = udpRaw,
                offset = 20,
                length = udpRaw.size - 20
            )
        )
        val parsedUdp = Ipv4PacketCodec.parse(udpRaw, udpRaw.size)
        assertNotNull(parsedUdp)
        assertEquals(Ipv4PacketCodec.PROTO_UDP, parsedUdp!!.protocol)
        assertEquals(51234, parsedUdp.srcPort)
        assertEquals(53, parsedUdp.dstPort)
        assertEquals(payload.size, parsedUdp.payloadLength)

        val tcpRaw = Ipv4PacketCodec.buildTcpPacket(
            srcIp = srcIp,
            dstIp = dstIp,
            srcPort = 40000,
            dstPort = 443,
            seqNum = 123456L,
            ackNum = 789012L,
            flags = Ipv4PacketCodec.TCP_ACK or Ipv4PacketCodec.TCP_PSH,
            payload = payload
        )
        assertEquals(0, Ipv4PacketCodec.computeIpv4Checksum(tcpRaw, 0, 20))
        assertEquals(
            0,
            Ipv4PacketCodec.computeTransportChecksum(
                srcIp = srcIp,
                dstIp = dstIp,
                protocol = Ipv4PacketCodec.PROTO_TCP,
                segment = tcpRaw,
                offset = 20,
                length = tcpRaw.size - 20
            )
        )
        val parsedTcp = Ipv4PacketCodec.parse(tcpRaw, tcpRaw.size)
        assertNotNull(parsedTcp)
        assertEquals(Ipv4PacketCodec.PROTO_TCP, parsedTcp!!.protocol)
        assertEquals(123456L, parsedTcp.tcpSeqNum)
        assertEquals(789012L, parsedTcp.tcpAckNum)
        assertEquals(Ipv4PacketCodec.TCP_ACK or Ipv4PacketCodec.TCP_PSH, parsedTcp.tcpFlags)
        assertEquals(payload.size, parsedTcp.payloadLength)
    }

    @Test
    fun `app domain catalog resolves app websites and avoids false positives`() {
        val ytDomains = AppDomainCatalog.resolveBlockedDomains(
            blockedEntries = setOf("com.google.android.youtube")
        )
        assertTrue(AppDomainCatalog.isDomainBlocked("youtube.com", ytDomains))
        assertTrue(AppDomainCatalog.isDomainBlocked("m.youtube.com", ytDomains))
        assertTrue(AppDomainCatalog.isDomainBlocked("youtu.be", ytDomains))
        assertTrue(AppDomainCatalog.isDomainBlocked("rr3---sn-abc.googlevideo.com", ytDomains))
        assertFalse(AppDomainCatalog.isDomainBlocked("www.google.com", ytDomains))

        val soundcloudDomains = AppDomainCatalog.resolveBlockedDomains(
            blockedEntries = setOf("com.soundcloud.android")
        )
        assertTrue(AppDomainCatalog.isDomainBlocked("m.soundcloud.com", soundcloudDomains))

        val chromeDomains = AppDomainCatalog.resolveBlockedDomains(
            blockedEntries = setOf("com.android.chrome")
        )
        assertFalse(AppDomainCatalog.isDomainBlocked("android.com", chromeDomains))

        val customDomain = AppDomainCatalog.resolveBlockedDomains(
            blockedEntries = setOf("https://Example.Org/video")
        )
        assertTrue(AppDomainCatalog.isDomainBlocked("sub.example.org", customDomain))
    }

    @Test
    fun `packet domain inspector extracts dns qname and builds nxdomain response`() {
        // DNS query for "m.youtube.com" type A (1), class IN (1)
        val dnsQuery = byteArrayOf(
            0x12, 0x34, // txId
            0x01, 0x00, // flags: standard query, RD=1
            0x00, 0x01, // QDCOUNT=1
            0x00, 0x00, // ANCOUNT=0
            0x00, 0x00, // NSCOUNT=0
            0x00, 0x00, // ARCOUNT=0
            0x01, 'm'.code.toByte(),
            0x07, 'y'.code.toByte(), 'o'.code.toByte(), 'u'.code.toByte(), 't'.code.toByte(), 'u'.code.toByte(), 'b'.code.toByte(), 'e'.code.toByte(),
            0x03, 'c'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(),
            0x00,       // root
            0x00, 0x01, // QTYPE A
            0x00, 0x01  // QCLASS IN
        )

        val qname = PacketDomainInspector.extractDnsQueryName(dnsQuery, 0, dnsQuery.size)
        assertEquals("m.youtube.com", qname)

        val nxResponse = PacketDomainInspector.buildDnsNxDomainResponse(dnsQuery, 0, dnsQuery.size)
        assertNotNull(nxResponse)
        assertEquals(0x12, nxResponse!![0].toInt() and 0xFF)
        assertEquals(0x34, nxResponse[1].toInt() and 0xFF)
        assertEquals(0x81, nxResponse[2].toInt() and 0xFF) // QR=1, RD=1
        assertEquals(0x83, nxResponse[3].toInt() and 0xFF) // RA=1, RCODE=3 (NXDOMAIN)
    }

    @Test
    fun `packet domain inspector extracts tls sni across fragmented client hello and http host`() {
        val clientHello = buildSyntheticTlsClientHello("www.youtube.com")
        // Split ClientHello into 2 fragments to verify NeedMoreData + reassembly
        val splitPoint = clientHello.size - 10
        val firstPart = clientHello.copyOfRange(0, splitPoint)
        assertEquals(TlsSniResult.NeedMoreData, PacketDomainInspector.extractTlsSni(firstPart, firstPart.size))

        val sniResult = PacketDomainInspector.extractTlsSni(clientHello, clientHello.size)
        assertEquals(TlsSniResult.Found("www.youtube.com"), sniResult)

        val httpReq = "GET /watch?v=123 HTTP/1.1\r\nHost: M.YouTube.com:80\r\nUser-Agent: test\r\n\r\n"
            .toByteArray(Charsets.US_ASCII)
        assertTrue(PacketDomainInspector.looksLikeHttp(httpReq, httpReq.size))
        assertEquals(
            PacketDomainInspector.HttpHostResult.Found("m.youtube.com"),
            PacketDomainInspector.extractHttpHost(httpReq, httpReq.size)
        )
    }

    private fun buildSyntheticTlsClientHello(hostname: String): ByteArray {
        val hostBytes = hostname.toByteArray(Charsets.US_ASCII)
        val serverNameListLen = 3 + hostBytes.size
        val sniExtPayloadLen = 2 + serverNameListLen
        val totalExtensionsLen = 4 + sniExtPayloadLen

        val body = ByteArrayOutputStream().apply {
            // ClientVersion TLS 1.2 (0x0303)
            write(0x03); write(0x03)
            // Random (32 bytes)
            write(ByteArray(32))
            // SessionID length = 0
            write(0x00)
            // CipherSuites length = 2 (1 suite)
            write(0x00); write(0x02); write(0x13); write(0x01)
            // CompressionMethods length = 1 (null)
            write(0x01); write(0x00)
            // Extensions length
            write((totalExtensionsLen ushr 8) and 0xFF); write(totalExtensionsLen and 0xFF)
            // Extension SNI (0x0000)
            write(0x00); write(0x00)
            write((sniExtPayloadLen ushr 8) and 0xFF); write(sniExtPayloadLen and 0xFF)
            write((serverNameListLen ushr 8) and 0xFF); write(serverNameListLen and 0xFF)
            write(0x00) // host_name type
            write((hostBytes.size ushr 8) and 0xFF); write(hostBytes.size and 0xFF)
            write(hostBytes)
        }.toByteArray()

        val handshakeLen = body.size
        val recordLen = 4 + handshakeLen
        return ByteArrayOutputStream().apply {
            write(0x16) // Handshake record
            write(0x03); write(0x01) // TLS 1.0 record version
            write((recordLen ushr 8) and 0xFF); write(recordLen and 0xFF)
            write(0x01) // ClientHello
            write((handshakeLen ushr 16) and 0xFF)
            write((handshakeLen ushr 8) and 0xFF)
            write(handshakeLen and 0xFF)
            write(body)
        }.toByteArray()
    }

    @Test
    fun `appearance theme and quota gauge presets round trip and fallback safely`() {
        AppThemePreset.entries.forEach { preset ->
            assertEquals(preset, AppThemePreset.fromId(preset.id))
        }
        assertEquals(AppThemePreset.CRISP_DAYLIGHT, AppThemePreset.fromId(null))
        assertEquals(AppThemePreset.CRISP_DAYLIGHT, AppThemePreset.fromId("unknown_theme"))

        assertEquals(QuotaGaugeStyle.DEFAULT, QuotaGaugeStyle.fromId(QuotaGaugeStyle.DEFAULT.id))
        assertEquals(QuotaGaugeStyle.REMAINING_BAR, QuotaGaugeStyle.fromId("remaining_bar"))
        assertEquals(QuotaGaugeStyle.DEFAULT, QuotaGaugeStyle.fromId(null))
        assertEquals(QuotaGaugeStyle.DEFAULT, QuotaGaugeStyle.fromId("unknown_style"))
        assertEquals(QuotaGaugeStyle.DEFAULT, QuotaGaugeStyle.fromId("liquid_tank"))
    }

    @Test
    fun `network mode parses safely and enforces bypass rules across transports`() {
        assertEquals(com.example.data.NetworkMode.ALL, com.example.data.NetworkMode.fromId(null))
        assertEquals(com.example.data.NetworkMode.ALL, com.example.data.NetworkMode.fromId("invalid"))
        assertEquals(com.example.data.NetworkMode.WIFI_ONLY, com.example.data.NetworkMode.fromId("WIFI_ONLY"))
        assertEquals(com.example.data.NetworkMode.MOBILE_ONLY, com.example.data.NetworkMode.fromId("mobile_only"))

        val base = QuotaStatusSnapshot(
            isLoggedIn = true,
            username = "omar",
            quotaLimitMb = 100L,
            usedBytes = 100L * BYTES_PER_MB, // Quota exceeded
            isActive = true,
            isWifiConnected = false,
            isMobileConnected = true,
            networkMode = com.example.data.NetworkMode.WIFI_ONLY,
            blockedPackages = setOf("com.google.android.youtube"),
            speedLimitKbps = 256L
        )
        // WIFI_ONLY on mobile-only bypasses quota/app/speed restrictions
        assertTrue(base.isBypassedByNetworkMode)
        assertFalse(base.isTrackedNetworkConnected)
        assertFalse(base.shouldBlockTraffic)
        assertNull(base.blockReason)
        assertTrue(base.effectiveBlockedPackages.isEmpty())
        assertEquals(0L, base.effectiveSpeedLimitKbps)

        // WIFI_ONLY on Wi-Fi enforces quota/app/speed restrictions
        val wifiActive = base.copy(isWifiConnected = true, isMobileConnected = false)
        assertFalse(wifiActive.isBypassedByNetworkMode)
        assertTrue(wifiActive.isTrackedNetworkConnected)
        assertTrue(wifiActive.shouldBlockTraffic)
        assertEquals(BlockReason.QUOTA_EXCEEDED, wifiActive.blockReason)
        assertEquals(setOf("com.google.android.youtube"), wifiActive.effectiveBlockedPackages)
        assertEquals(256L, wifiActive.effectiveSpeedLimitKbps)

        // MOBILE_ONLY on Wi-Fi bypasses quota/app/speed restrictions
        val mobileOnlyOnWifi = base.copy(
            networkMode = com.example.data.NetworkMode.MOBILE_ONLY,
            isWifiConnected = true,
            isMobileConnected = false
        )
        assertTrue(mobileOnlyOnWifi.isBypassedByNetworkMode)
        assertFalse(mobileOnlyOnWifi.shouldBlockTraffic)
        assertTrue(mobileOnlyOnWifi.effectiveBlockedPackages.isEmpty())
        assertEquals(0L, mobileOnlyOnWifi.effectiveSpeedLimitKbps)

        // Disabled account still blocks even when bypassed by network mode
        val disabledAccount = mobileOnlyOnWifi.copy(isActive = false)
        assertTrue(disabledAccount.shouldBlockTraffic)
        assertEquals(BlockReason.ACCOUNT_DISABLED, disabledAccount.blockReason)
    }

    @Test
    fun `quota transfers codec sorts newest first, sanitizes delimiters, and caps cache size`() {
        val records = (1..35).map { idx ->
            com.example.data.QuotaTransferRecord(
                id = "tr_$idx",
                timestamp = idx * 1000L,
                direction = if (idx % 2 == 0) "sent" else "received",
                peerUsername = "user|$idx",
                amountMb = idx * 10.256
            )
        }
        val encoded = com.example.data.QuotaTransfersCodec.encode(records)
        val decoded = com.example.data.QuotaTransfersCodec.decode(encoded)

        assertEquals(30, decoded.size)
        assertEquals("tr_35", decoded.first().id)
        assertEquals("user35", decoded.first().peerUsername)
        assertEquals("received", decoded.first().direction)
        assertEquals(358.96, decoded.first().amountMb, 0.001)
        assertEquals("tr_6", decoded.last().id)
    }

    @Test
    fun `self pause blocks traffic regardless of network mode`() {
        val paused = QuotaStatusSnapshot(
            isLoggedIn = true,
            username = "sara",
            quotaLimitMb = 1024L,
            usedBytes = 100L * BYTES_PER_MB,
            isActive = true,
            isSelfPaused = true,
            isWifiConnected = false,
            isMobileConnected = true,
            networkMode = com.example.data.NetworkMode.WIFI_ONLY
        )
        assertTrue(paused.isBypassedByNetworkMode)
        assertTrue(paused.shouldBlockTraffic)
        assertEquals(BlockReason.SELF_PAUSED, paused.blockReason)
    }

    @Test
    fun `app quotas codec sanitizes firebase keys, round-trips rules, and enforces exceeded blocks`() {
        assertEquals(
            "com_google_android_youtube",
            com.example.data.AppQuotasCodec.firebaseKeyForPackage("com.google.android.youtube")
        )
        assertEquals(
            "app_unknown",
            com.example.data.AppQuotasCodec.firebaseKeyForPackage("...")
        )

        val rules = listOf(
            com.example.data.AppQuotaRule(
                packageName = "com.google.android.youtube",
                appName = "YouTube",
                quotaMb = 250.0,
                usedMb = 250.0
            ),
            com.example.data.AppQuotaRule(
                packageName = "com.whatsapp",
                appName = "WhatsApp",
                quotaMb = 500.0,
                usedMb = 120.5
            )
        )
        val encoded = com.example.data.AppQuotasCodec.encode(rules)
        val decoded = com.example.data.AppQuotasCodec.decode(encoded)
        assertEquals(2, decoded.size)

        val snapshot = QuotaStatusSnapshot(
            isLoggedIn = true,
            username = "omar",
            quotaLimitMb = 5000L,
            usedBytes = 370L * BYTES_PER_MB,
            isActive = true,
            isWifiConnected = true,
            networkMode = com.example.data.NetworkMode.ALL,
            blockedPackages = setOf("com.zhiliaoapp.musically"),
            appQuotas = decoded
        )
        assertFalse(snapshot.shouldBlockTraffic)
        assertEquals(setOf("com.google.android.youtube"), snapshot.exceededAppQuotaPackages)
        assertEquals(
            setOf("com.zhiliaoapp.musically", "com.google.android.youtube"),
            snapshot.effectiveBlockedPackages
        )
    }

    @Test
    fun `update signing digest check detects mismatch and allows matching or empty sets`() {
        assertFalse(
            AppUpdateManager.areSigningDigestsMismatched(
                installedDigests = setOf("abc123"),
                archiveDigests = setOf("abc123")
            )
        )
        assertTrue(
            AppUpdateManager.areSigningDigestsMismatched(
                installedDigests = setOf("abc123"),
                archiveDigests = setOf("def456")
            )
        )
        assertFalse(
            AppUpdateManager.areSigningDigestsMismatched(
                installedDigests = emptySet(),
                archiveDigests = setOf("def456")
            )
        )
        assertFalse(
            AppUpdateManager.areSigningDigestsMismatched(
                installedDigests = setOf("abc123"),
                archiveDigests = emptySet()
            )
        )
    }

    @Test
    fun `force update dialog never traps user on error, cancelled install, or permission denial`() {
        val forcedInfo = RemoteVersionInfo(
            versionCode = 5,
            versionName = "1.5",
            apkUrl = "https://example.com/app.apk",
            releaseNotes = "تحديث إلزامي",
            forceUpdate = true
        )
        val optionalInfo = forcedInfo.copy(forceUpdate = false)

        // Available respects forceUpdate flag
        assertFalse(canDismissUpdateState(UpdateDialogState.Available(forcedInfo)))
        assertTrue(canDismissUpdateState(UpdateDialogState.Available(optionalInfo)))

        // Downloading uses explicit cancel button instead of outside dismissal
        assertFalse(
            canDismissUpdateState(
                UpdateDialogState.Downloading(forcedInfo, 100L, 1000L, 0.1f)
            )
        )

        // Error, signature mismatch, cancelled installer, and install permission are ALWAYS dismissible
        assertTrue(
            canDismissUpdateState(
                UpdateDialogState.Error(forcedInfo, "تعذر التثبيت", isSignatureMismatch = true)
            )
        )
        assertTrue(
            canDismissUpdateState(
                UpdateDialogState.InstallerLaunched(
                    forcedInfo,
                    File("update.apk"),
                    statusMessage = "لم يكتمل التثبيت"
                )
            )
        )
        assertTrue(
            canDismissUpdateState(
                UpdateDialogState.NeedsInstallPermission(forcedInfo, File("update.apk"))
            )
        )
    }

    @Test
    fun `gift merge claim expiration fifo deduction and codec work end to end`() {
        val baseTime = 1_700_000_000_000L
        val giftForAll = GiftDefinition(
            id = "gift_weekend",
            title = "هدية نهاية الأسبوع",
            occasionMessage = "عطلة سعيدة!",
            quotaMb = 100.0,
            targetType = "all",
            targetUser = "",
            claimDurationMinutes = 60L,
            usageDurationHours = 2.0,
            createdAt = baseTime,
            claimExpiresAt = baseTime + 60L * 60_000L
        )
        val giftForOther = GiftDefinition(
            id = "gift_other",
            title = "للمستخدم الآخر",
            occasionMessage = "خاصة",
            quotaMb = 200.0,
            targetType = "user",
            targetUser = "sara",
            claimDurationMinutes = 30L,
            usageDurationHours = 1.0,
            createdAt = baseTime,
            claimExpiresAt = baseTime + 30L * 60_000L
        )

        val mergedForOmar = GiftQuotaEngine.mergeGiftsForUser(
            username = "omar",
            definitions = listOf(giftForAll, giftForOther),
            userGiftStates = emptyMap(),
            nowMs = baseTime + 60_000L
        )
        assertEquals(1, mergedForOmar.size)
        val unclaimed = mergedForOmar.first()
        assertEquals(GiftStatus.UNCLAIMED, unclaimed.status)
        assertTrue(unclaimed.isClaimable(baseTime + 60_000L))

        // Claim fails after claim_expires_at
        val lateClaim = GiftQuotaEngine.claimGift(unclaimed, giftForAll.claimExpiresAt + 1L)
        assertTrue(lateClaim.isFailure)

        // Evaluation marks unclaimed past claim_expires_at as EXPIRED with 0 remainingMb
        val expiredEval = GiftQuotaEngine.evaluateExpirations(listOf(unclaimed), giftForAll.claimExpiresAt + 1L)
        assertEquals(GiftStatus.EXPIRED, expiredEval.gifts.first().status)
        assertEquals(0.0, expiredEval.gifts.first().remainingMb, 0.0001)

        // Claim succeeds before deadline
        val claimTime = baseTime + 120_000L
        val claimed = GiftQuotaEngine.claimGift(unclaimed, claimTime).getOrThrow()
        assertEquals(GiftStatus.CLAIMED, claimed.status)
        assertEquals(100.0, claimed.remainingMb, 0.0001)
        assertEquals(claimTime + 2L * 3_600_000L, claimed.quotaExpiresAt)
        assertTrue(claimed.isActiveQuota(claimTime + 1_000L))

        // Second gift expiring SOONER should be deducted FIRST (FIFO by earliest quotaExpiresAt)
        val urgentGift = claimed.copy(
            giftId = "gift_urgent",
            quotaMb = 40.0,
            remainingMb = 40.0,
            quotaExpiresAt = claimTime + 30L * 60_000L
        )

        // Deduct 65 MB: 40 MB absorbed from urgentGift (becomes CONSUMED), 25 MB from claimed (75 MB left), 0 overflow
        val deduction1 = GiftQuotaEngine.deductUsageMb(
            gifts = listOf(claimed, urgentGift),
            deltaMb = 65.0,
            nowMs = claimTime + 10_000L
        )
        assertEquals(65.0, deduction1.absorbedMb, 0.0001)
        assertEquals(0.0, deduction1.overflowMb, 0.0001)
        val updatedUrgent = deduction1.updatedGifts.first { it.giftId == "gift_urgent" }
        val updatedWeekend = deduction1.updatedGifts.first { it.giftId == "gift_weekend" }
        assertEquals(GiftStatus.CONSUMED, updatedUrgent.status)
        assertEquals(0.0, updatedUrgent.remainingMb, 0.0001)
        assertEquals(GiftStatus.CLAIMED, updatedWeekend.status)
        assertEquals(75.0, updatedWeekend.remainingMb, 0.0001)

        // Deduct 90 MB more: 75 MB absorbed from weekend gift, 15 MB overflows to main quota
        val deduction2 = GiftQuotaEngine.deductUsageMb(
            gifts = deduction1.updatedGifts,
            deltaMb = 90.0,
            nowMs = claimTime + 20_000L
        )
        assertEquals(75.0, deduction2.absorbedMb, 0.0001)
        assertEquals(15.0, deduction2.overflowMb, 0.0001)
        assertEquals(GiftStatus.CONSUMED, deduction2.updatedGifts.first { it.giftId == "gift_weekend" }.status)

        // Unconsumed claimed gift expires completely once now >= quotaExpiresAt
        val expiryEval = GiftQuotaEngine.evaluateExpirations(listOf(updatedWeekend), claimed.quotaExpiresAt)
        assertEquals(GiftStatus.QUOTA_EXPIRED, expiryEval.gifts.first().status)
        assertEquals(0.0, expiryEval.gifts.first().remainingMb, 0.0001)

        // UserGiftsCodec round-trip
        val encoded = UserGiftsCodec.encode(listOf(claimed, updatedUrgent))
        val decoded = UserGiftsCodec.decode(encoded)
        assertEquals(2, decoded.size)
        assertEquals(claimed.giftId, decoded[0].giftId)
        assertEquals(claimed.occasionMessage, decoded[0].occasionMessage)
        assertEquals(GiftStatus.CONSUMED, decoded[1].status)
        assertEquals("05:00", GiftTimeFormatter.formatCountdown(300_000L))
    }

    @Test
    fun `active claimed gift keeps internet unblocked even when main quota is exhausted`() {
        val futureExpiry = System.currentTimeMillis() + 3_600_000L
        val activeGift = UserGift(
            giftId = "g1",
            title = "هدية",
            quotaMb = 250.0,
            claimedAt = System.currentTimeMillis() - 10_000L,
            quotaExpiresAt = futureExpiry,
            remainingMb = 120.0,
            status = GiftStatus.CLAIMED
        )
        val snapshotWithGift = QuotaStatusSnapshot(
            isLoggedIn = true,
            username = "omar",
            quotaLimitMb = 100L,
            usedBytes = 100L * BYTES_PER_MB, // main quota reached 100%
            isActive = true,
            isWifiConnected = true,
            userGifts = listOf(activeGift)
        )
        assertFalse(snapshotWithGift.shouldBlockTraffic)
        assertNull(snapshotWithGift.blockReason)
        assertEquals(120.0, snapshotWithGift.activeGiftRemainingMb, 0.01)

        // When gift expires, traffic immediately blocks again
        val expiredSnapshot = snapshotWithGift.copy(
            userGifts = listOf(activeGift.copy(quotaExpiresAt = System.currentTimeMillis() - 1_000L))
        )
        assertTrue(expiredSnapshot.shouldBlockTraffic)
        assertEquals(BlockReason.QUOTA_EXCEEDED, expiredSnapshot.blockReason)
    }
}
