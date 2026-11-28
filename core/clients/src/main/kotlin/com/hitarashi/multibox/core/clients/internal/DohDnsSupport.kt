package com.hitarashi.multibox.core.clients.internal

import okhttp3.Cache
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.File
import java.net.InetAddress

/**
 * Provides ISP-block-resilient DNS-over-HTTPS resolvers (Cloudflare + Google) with graceful
 * fallback to [Dns.SYSTEM] for captive portals, offline states, local hosts, and IP literals.
 */
object DohDnsSupport {

    fun createFailSafeDohDns(
        cacheDir: File? = null,
        dohEnabled: () -> Boolean = { true }
    ): Dns {
        val bootstrapBuilder = OkHttpClient.Builder()
        if (cacheDir != null) {
            bootstrapBuilder.cache(Cache(cacheDir, 2L * 1024L * 1024L))
        }
        val bootstrapClient = bootstrapBuilder.build()

        val cloudflare = DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByName("162.159.36.1"),
                InetAddress.getByName("162.159.46.1"),
                InetAddress.getByName("1.1.1.1"),
                InetAddress.getByName("1.0.0.1"),
                InetAddress.getByName("2606:4700:4700::1111"),
                InetAddress.getByName("2606:4700:4700::1001")
            )
            .build()

        val google = DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url("https://dns.google/dns-query".toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByName("8.8.8.8"),
                InetAddress.getByName("8.8.4.4"),
                InetAddress.getByName("2001:4860:4860::8888"),
                InetAddress.getByName("2001:4860:4860::8844")
            )
            .build()

        return FailSafeDohDns(
            resolvers = listOf(cloudflare, google),
            dohEnabled = dohEnabled
        )
    }

    internal class FailSafeDohDns(
        private val resolvers: List<Dns>,
        private val systemDns: Dns = Dns.SYSTEM,
        private val dohEnabled: () -> Boolean = { true }
    ) : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val clean = hostname.trim()
            if (!dohEnabled() || shouldBypassDoh(clean)) {
                return systemDns.lookup(clean)
            }
            for (resolver in resolvers) {
                val resolved = runCatching { resolver.lookup(clean) }.getOrNull()
                if (!resolved.isNullOrEmpty()) return resolved
            }
            return systemDns.lookup(clean)
        }

        internal fun shouldBypassDoh(hostname: String): Boolean {
            if (hostname.isEmpty() || hostname.equals("localhost", ignoreCase = true)) return true
            if ('.' !in hostname || hostname.endsWith(".local", ignoreCase = true)) return true
            if (':' in hostname) return true // IPv6 literal
            return ipv4LiteralRegex.matches(hostname)
        }
    }

    private val ipv4LiteralRegex = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
}
