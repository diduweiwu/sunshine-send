package com.sunshinesend.app.util

import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale

/**
 * 局域网工具类。
 *
 * 使用示例：
 * ```kotlin
 * val ip = PortUtil.lan()                     // "192.168.1.23"，取不到时为 null
 * val url = "http://${ip ?: "127.0.0.1"}:${SimpleServer.PORT}"
 * ```
 *
 * 【本地修复 2026-12-06】原实现返回"第一个非回环 IPv4"，
 * 在康佳 V812 这类同时存在 Wi-Fi Direct 虚拟网卡（p2p0 / 192.168.49.1）的电视上，
 * 会把扫码地址错成 Wi-Fi Direct 的网段，手机扫码根本连不上。
 * 现在改为：先排除虚拟网卡，再按 wlan > eth > ap > br 优先级挑选。
 */
object PortUtil {

    /** 虚拟/隧道/蜂窝网卡前缀：这些地址手机上访问不到，不能拿来生成二维码。 */
    private val VIRTUAL_PREFIXES = arrayOf(
        "p2p", "dummy", "tun", "tap", "rmnet", "ccmni", "ifb", "sit", "ip6tnl", "ppp", "v4-"
    )

    /**
     * 获取本机在局域网中的 IPv4 地址。
     *
     * @return 形如 "192.168.1.23" 的 IP 字符串；获取失败时返回 null
     */
    fun lan(): String? {
        return try {
            val found = mutableListOf<Pair<String, String>>()
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val networkInterface = interfaces.nextElement()
                if (networkInterface.isLoopback || !networkInterface.isUp) continue
                val name = networkInterface.name.lowercase(Locale.ROOT)
                val addresses = networkInterface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val address = addresses.nextElement()
                    if (address is Inet4Address && !address.isLoopbackAddress) {
                        found.add(name to address.hostAddress)
                    }
                }
            }
            // 优先真实网卡；若一台真网卡都没有（极端情况），退回全部候选，避免直接返回 null
            val real = found.filter { isRealLan(it.first) }
            val pool = if (real.isNotEmpty()) real else found
            pool.sortedByDescending { score(it.first) }.firstOrNull()?.second
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /** 不是虚拟网卡才算真实局域网网卡。 */
    private fun isRealLan(name: String): Boolean =
        VIRTUAL_PREFIXES.none { name.startsWith(it) }

    /** 相同条件下，优先选有线的 eth，其次 wlan；ap/br 次之。 */
    private fun score(name: String): Int = when {
        name.startsWith("wlan") -> 4
        name.startsWith("eth") -> 5
        name.startsWith("ap") -> 2
        name.startsWith("br") -> 1
        else -> 0
    }
}
