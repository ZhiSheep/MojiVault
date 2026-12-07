package app.moji.vault

import java.io.*
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Authenticated 64 KiB frames. The final authenticated empty frame binds the end of the file. */
internal object BackupCipher {
    const val APP = "MOJIDAT1"
    const val RSS = "MOJIRSS1"
    const val DEVICE = "MOJILOC1"
    const val APP_LIMIT = 32 * 1024 * 1024
    const val RSS_LIMIT = 128 * 1024 * 1024
    const val RSS_WIRE_LIMIT = RSS_LIMIT + 64 * 1024
    private const val CHUNK = 65536
    private val random = SecureRandom()
    private fun key(pass: CharArray, salt: ByteArray): ByteArray {
        require(pass.size in 8..1024) { "备份口令需要 8 至 1024 个字符" }
        val spec = PBEKeySpec(pass, salt, 600000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
    fun digest(bytes: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(bytes))
    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
    private fun frame(cipher: Cipher, mode: Int, secret: SecretKeySpec, header: ByteArray, salt: ByteArray,
                      sequence: Int, length: Int, bytes: ByteArray): ByteArray {
        val nonce = java.nio.ByteBuffer.allocate(12).put(salt, 0, 8).putInt(sequence).array()
        cipher.init(mode, secret, GCMParameterSpec(128, nonce))
        cipher.updateAAD(header)
        cipher.updateAAD(java.nio.ByteBuffer.allocate(8).putInt(sequence).putInt(length).array())
        return cipher.doFinal(bytes, 0, if (mode == Cipher.ENCRYPT_MODE) length else length + 16)
    }
    fun write(file: File, kind: String, pass: CharArray, body: (DataOutputStream) -> Unit) {
        val salt = ByteArray(16).also(random::nextBytes)
        val material = if (kind == DEVICE) ByteArray(32).also(random::nextBytes) else key(pass, salt)
        val buffer = ByteArray(CHUNK)
        var ok = false
        try {
            val id = kind.toByteArray(Charsets.US_ASCII) + salt
            val header = if (kind == DEVICE) id + DeviceVaultKey.seal(material, id) else id
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val secret = SecretKeySpec(material, "AES")
            FileOutputStream(file).use { fos ->
                val out = DataOutputStream(BufferedOutputStream(fos)); out.write(header)
                var sequence = 0
                var used = 0
                var total = 0L
                val limit = if (kind == RSS) RSS_LIMIT else if (kind == DEVICE) APP_LIMIT * 2 else APP_LIMIT
                fun flushFrame() {
                    total += used
                    require(total <= limit) { "备份数据超过大小上限" }
                    out.writeInt(used)
                    out.write(frame(cipher, Cipher.ENCRYPT_MODE, secret, header, salt, sequence++, used, buffer))
                    used = 0
                }
                val stream = object : OutputStream() {
                    override fun write(b: Int) { buffer[used++] = b.toByte(); if (used == CHUNK) flushFrame() }
                    override fun write(b: ByteArray, off: Int, len: Int) {
                        var pos = off
                        while (pos < off + len) {
                            val n = minOf(CHUNK - used, off + len - pos)
                            b.copyInto(buffer, used, pos, pos + n)
                            used += n; pos += n
                            if (used == CHUNK) flushFrame()
                        }
                    }
                }
                body(DataOutputStream(stream))
                if (used > 0) flushFrame()
                flushFrame()
                out.flush(); fos.fd.sync()
            }
            require(kind != APP || file.length() <= APP_LIMIT) { "加密备份超过 32 MiB" }
            ok = true
        } finally { material.fill(0); buffer.fill(0); if (!ok) file.delete() }
    }
    fun <T> read(file: File, kind: String, pass: CharArray, body: (DataInputStream) -> T): T {
        val limit = if (kind == RSS) RSS_LIMIT else if (kind == DEVICE) APP_LIMIT * 2 else APP_LIMIT
        val wireLimit=if(kind==APP)APP_LIMIT.toLong() else limit.toLong()+65536
        require(file.length() in 1..wireLimit) { "备份大小无效" }
        DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
            val id = ByteArray(24).also(input::readFully)
            require(id.copyOfRange(0, 8).contentEquals(kind.toByteArray(Charsets.US_ASCII))) { "备份类型或格式版本不匹配" }
            val salt = id.copyOfRange(8, 24)
            val sealed = if (kind == DEVICE) ByteArray(DeviceVaultKey.SEALED_SIZE).also(input::readFully) else byteArrayOf()
            val material = if (kind == DEVICE) DeviceVaultKey.open(sealed, id) else key(pass, salt)
            val header = id + sealed
            val secret = SecretKeySpec(material, "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            var clear = byteArrayOf()
            try {
                val raw = object : InputStream() {
                    var sequence = 0
                    var index = 0
                    var total = 0L
                    var ended = false
                    var lastDataFrame = false
                    private fun availableFrame(): Boolean {
                        if (index < clear.size) return true
                        if (ended) return false
                        val length = input.readInt()
                        require(length in 0..CHUNK && total + length <= limit && (!lastDataFrame || length==0)) { "备份内容长度无效" }
                        lastDataFrame=length<CHUNK
                        val encrypted = ByteArray(length + 16).also(input::readFully)
                        clear.fill(0)
                        clear = try { frame(cipher, Cipher.DECRYPT_MODE, secret, header, salt, sequence++, length, encrypted) }
                        catch (e: javax.crypto.BadPaddingException) { throw IOException("备份口令错误或文件已损坏", e) }
                        index = 0; total += length
                        if (length == 0) { require(input.read() == -1) { "备份末尾有多余数据" }; ended = true }
                        return !ended
                    }
                    override fun read(): Int = if (availableFrame()) clear[index++].toInt() and 255 else -1
                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        if (len == 0) return 0
                        if (!availableFrame()) return -1
                        val n = minOf(len, clear.size - index)
                        clear.copyInto(b, off, index, index+n); index += n
                        return n
                    }
                }
                val stream = DataInputStream(raw)
                val result = body(stream)
                require(stream.read() == -1) { "备份内容不完整或有多余数据" }
                return result
            } finally { material.fill(0); clear.fill(0) }
        }
    }
}
