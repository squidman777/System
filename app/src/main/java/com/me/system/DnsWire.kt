package com.me.system

/** Only packets addressed to the two virtual resolvers enter this split tunnel. */
object DnsWire {
    const val V4 = "10.111.222.2"
    const val V6 = "fd77:5a11::2"
    val probe = byteArrayOf(42,17,1,0,0,1,0,0,0,0,0,0,7,101,120,97,109,112,108,101,3,111,114,103,0,0,1,0,1)
    fun https(host: String) = when (host) {
        FAMILY -> "https://doh.cleanbrowsing.org/doh/family-filter/"
        ADULT -> "https://doh.cleanbrowsing.org/doh/adult-filter/"
        else -> error("Unknown resolver")
    }
    fun endpoints(host: String): List<String> = when (host) {
        FAMILY -> listOf("185.228.168.168","185.228.169.168","2a0d:2a00:1::","2a0d:2a00:2::")
        ADULT -> listOf("185.228.168.10","185.228.169.11","2a0d:2a00:1::1","2a0d:2a00:2::1")
        else -> error("Unknown resolver")
    }
    fun word(b: ByteArray, i: Int) = (b[i].toInt() and 255) * 256 + (b[i+1].toInt() and 255)
    fun put(b: ByteArray, i: Int, n: Int) {
        b[i] = (n ushr 8).toByte()
        b[i+1] = n.toByte()
    }
    fun checksum(b: ByteArray): Int {
        var result = 0
        for (i in b.indices step 2)
            result += if (i+1 < b.size) word(b,i) else (b[i].toInt() and 255) shl 8
        while (result > 65535) result = (result and 65535) + (result ushr 16)
        return result xor 65535
    }
    fun query(packet: ByteArray): ByteArray? {
        if (packet.size < 40) return null
        val h = when {
            packet[0].toInt() == 0x45 && packet[9].toInt() == 17 && word(packet,6) and 0x3fff == 0 &&
                word(packet,2) == packet.size -> 20
            packet[0].toInt() and 0xf0 == 0x60 && packet[6].toInt() == 17 &&
                word(packet,4)+40 == packet.size -> 40
            else -> return null
        }
        if (packet.size < h+20 || word(packet,h+2) != 53 || word(packet,h+4) != packet.size-h ||
            packet[h+10].toInt() and 128 != 0 || word(packet,h+12) != 1) return null
        return packet.copyOfRange(h+8,packet.size)
    }
    fun valid(q: ByteArray, a: ByteArray) = a.size in 12..4040 && word(q,0) == word(a,0) &&
        a[2].toInt() and 128 != 0
    fun response(packet: ByteArray, answer: ByteArray?): ByteArray {
        val q = requireNotNull(query(packet))
        val h = packet.size - q.size - 8
        val dns = answer?.takeIf { valid(q,it) } ?: q.copyOf().apply {
            this[2] = 0x81.toByte()
            this[3] = 0x82.toByte() // SERVFAIL. Never retry over cleartext.
        }
        val size = dns.size + 8
        val out = packet.copyOf(h+size)
        val from = if (h == 20) 12 else 8
        val offset = (h-from)/2
        packet.copyInto(out,from,from+offset,h)
        packet.copyInto(out,from+offset,from,from+offset)
        if (h == 20) {
            put(out,2,out.size)
            put(out,10,0)
            put(out,10,checksum(out.copyOf(h)))
        } else put(out,4,size)
        put(out,h,53)
        put(out,h+2,word(packet,h))
        put(out,h+4,size)
        put(out,h+6,0)
        dns.copyInto(out,h+8)
        val pseudo = out.copyOfRange(from,h) + byteArrayOf(0,17,(size ushr 8).toByte(),size.toByte())
        val sum = checksum(pseudo + out.copyOfRange(h,out.size))
        put(out,h+6,if (sum == 0) 65535 else sum)
        return out
    }
}
