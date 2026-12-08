package com.example.data.remote

import com.example.data.model.SmbDialectOption
import com.example.util.NaturalSort
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2Dialect
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.mssmb2.SMBApiException
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.security.jce.JceSecurityProvider
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.File
import java.io.FileOutputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.EnumSet
import java.util.concurrent.TimeUnit

class SmbMangaClient {

    companion object {
        private val bcProvider by lazy { BouncyCastleProvider() }
    }

    private data class ResolvedSmbTarget(
        val host: String,
        val port: Int,
        val shareName: String,
        val smbPath: String
    )

    private fun resolveTarget(
        rawHost: String,
        rawPort: Int,
        rawShareName: String,
        rawPath: String
    ): ResolvedSmbTarget {
        var host = rawHost.trim()
        var port = if (rawPort > 0) rawPort else 445
        var share = rawShareName.trim().replace('\\', '/').trim('/')
        var path = rawPath.trim().replace('\\', '/').trim('/')

        // Allow users pasting full SMB URLs like smb://192.168.1.10/manga/comics or \\192.168.1.10\manga
        if (host.startsWith("smb://", ignoreCase = true) || host.startsWith("cifs://", ignoreCase = true)) {
            host = host.substringAfter("://")
        } else if (host.startsWith("\\\\")) {
            host = host.trimStart('\\').replace('\\', '/')
        }

        if (host.contains('/')) {
            val hostPart = host.substringBefore('/')
            val rest = host.substringAfter('/').trim('/')
            host = hostPart
            if (rest.isNotBlank()) {
                if (share.isBlank()) {
                    share = rest.substringBefore('/')
                    val sub = rest.substringAfter('/', "")
                    if (sub.isNotBlank() && path.isBlank()) path = sub
                } else if (path.isBlank()) {
                    path = rest
                }
            }
        }

        if (host.contains(':') && !host.startsWith("[")) {
            val possiblePort = host.substringAfterLast(':').toIntOrNull()
            if (possiblePort != null) {
                port = possiblePort
                host = host.substringBeforeLast(':')
            }
        }

        if (share.contains('/')) {
            val firstSeg = share.substringBefore('/')
            val remainder = share.substringAfter('/').trim('/')
            share = firstSeg
            if (remainder.isNotBlank()) {
                path = if (path.isBlank()) remainder else "$remainder/$path"
            }
        }

        if (share.isBlank() && path.isNotBlank()) {
            share = path.substringBefore('/')
            path = path.substringAfter('/', "")
        }

        if (host.isBlank()) error("请填写 SMB 服务器 IP 或主机名")
        if (share.isBlank()) error("请填写 SMB 共享目录名称 (Share)，例如 manga 或 Public")

        return ResolvedSmbTarget(
            host = host,
            port = port,
            shareName = share,
            smbPath = path.replace('/', '\\')
        )
    }

    private fun buildConfig(host: String, dialectOption: SmbDialectOption): SmbConfig {
        val dialects = when (dialectOption) {
            SmbDialectOption.AUTO_SMB3_1_1 -> listOf(
                SMB2Dialect.SMB_3_1_1,
                SMB2Dialect.SMB_3_0_2,
                SMB2Dialect.SMB_3_0,
                SMB2Dialect.SMB_2_1,
                SMB2Dialect.SMB_2_0_2
            )
            SmbDialectOption.SMB_3_0_2 -> listOf(
                SMB2Dialect.SMB_3_0_2, SMB2Dialect.SMB_3_0, SMB2Dialect.SMB_2_1, SMB2Dialect.SMB_2_0_2
            )
            SmbDialectOption.SMB_3_0 -> listOf(
                SMB2Dialect.SMB_3_0, SMB2Dialect.SMB_2_1, SMB2Dialect.SMB_2_0_2
            )
            SmbDialectOption.SMB_2_1 -> listOf(
                SMB2Dialect.SMB_2_1, SMB2Dialect.SMB_2_0_2
            )
        }
        return SmbConfig.builder()
            .withDialects(dialects)
            .withMultiProtocolNegotiate(true)
            .withSigningRequired(false)
            .withDfsEnabled(true)
            .withSecurityProvider(JceSecurityProvider(bcProvider))
            .withSocketFactory(LanNetworkHelper.createSmbOrFtpSocketFactory(host))
            .withTimeout(15, TimeUnit.SECONDS)
            .withSoTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private fun createAuthContexts(username: String, password: String): List<AuthenticationContext> {
        val trimmedUser = username.trim()
        if (trimmedUser.isBlank()) {
            return listOf(AuthenticationContext.guest(), AuthenticationContext.anonymous())
        }
        return when {
            trimmedUser.contains("\\") -> {
                val domain = trimmedUser.substringBefore("\\")
                val user = trimmedUser.substringAfter("\\")
                listOf(AuthenticationContext(user, password.toCharArray(), domain))
            }
            trimmedUser.contains("/") -> {
                val domain = trimmedUser.substringBefore("/")
                val user = trimmedUser.substringAfter("/")
                listOf(AuthenticationContext(user, password.toCharArray(), domain))
            }
            trimmedUser.contains("@") -> {
                listOf(AuthenticationContext(trimmedUser, password.toCharArray(), ""))
            }
            else -> listOf(
                AuthenticationContext(trimmedUser, password.toCharArray(), ""),
                AuthenticationContext(trimmedUser, password.toCharArray(), "WORKGROUP")
            )
        }
    }

    private fun <T> executeWithSmbShare(
        rawHost: String,
        rawPort: Int,
        rawShareName: String,
        rawPath: String,
        username: String,
        password: String,
        dialect: SmbDialectOption,
        block: (DiskShare, ResolvedSmbTarget) -> T
    ): T {
        val target = resolveTarget(rawHost, rawPort, rawShareName, rawPath)
        val dialectAttempts = if (dialect == SmbDialectOption.AUTO_SMB3_1_1) {
            listOf(SmbDialectOption.AUTO_SMB3_1_1, SmbDialectOption.SMB_2_1)
        } else {
            listOf(dialect)
        }
        val authContexts = createAuthContexts(username, password)

        var lastError: Throwable? = null
        for (dialectTry in dialectAttempts) {
            for (authCtx in authContexts) {
                try {
                    SMBClient(buildConfig(target.host, dialectTry)).use { smbClient ->
                        smbClient.connect(target.host, target.port).use { conn ->
                            conn.authenticate(authCtx).use { sess ->
                                val share = sess.connectShare(target.shareName) as? DiskShare
                                    ?: error("共享「${target.shareName}」不是磁盘共享目录")
                                return share.use { disk -> block(disk, target) }
                            }
                        }
                    }
                } catch (e: SMBApiException) {
                    lastError = e
                    val msg = e.message.orEmpty()
                    // Do not spam retries on clear invalid credentials unless trying WORKGROUP
                    if (msg.contains("STATUS_BAD_NETWORK_NAME", ignoreCase = true)) {
                        throw IllegalStateException("找不到 SMB 共享名「${target.shareName}」，请检查共享名称是否正确", e)
                    }
                } catch (e: UnknownHostException) {
                    throw IllegalStateException("无法解析主机「${target.host}」，请改用局域网 IP 或确认与设备在同一 Wi-Fi 下", e)
                } catch (e: ConnectException) {
                    throw IllegalStateException("无法连接 ${target.host}:${target.port}，请确认 SMB 服务已开启且防火墙放行端口 ${target.port}", e)
                } catch (e: SocketTimeoutException) {
                    throw IllegalStateException("连接 ${target.host}:${target.port} 超时，请确认设备未处于移动数据或隔离访客网络", e)
                } catch (e: Throwable) {
                    lastError = e
                }
            }
        }
        throw translateSmbError(target, lastError)
    }

    private fun translateSmbError(target: ResolvedSmbTarget, error: Throwable?): IllegalStateException {
        val raw = error?.localizedMessage ?: error?.javaClass?.simpleName ?: "未知错误"
        val friendly = when {
            raw.contains("STATUS_LOGON_FAILURE", ignoreCase = true) ->
                "SMB 用户名或密码认证失败（若为 Windows 微软账户，请使用本地账户名或关闭密码保护共享）"
            raw.contains("STATUS_ACCESS_DENIED", ignoreCase = true) ->
                "SMB 权限不足，无法访问「${target.shareName}」"
            raw.contains("STATUS_OBJECT_NAME_NOT_FOUND", ignoreCase = true) ||
                raw.contains("STATUS_OBJECT_PATH_NOT_FOUND", ignoreCase = true) ->
                "找不到子目录或文件「${target.smbPath}」"
            else -> "SMB 连接失败 ($raw)"
        }
        return IllegalStateException(friendly, error)
    }

    suspend fun listDirectory(
        host: String,
        port: Int,
        shareName: String,
        remotePath: String,
        username: String,
        password: String,
        dialect: SmbDialectOption
    ): Result<List<RemoteDirectoryItem>> = withContext(Dispatchers.IO) {
        runCatching {
            executeWithSmbShare(host, port, shareName, remotePath, username, password, dialect) { disk, target ->
                val rawList = disk.list(target.smbPath)
                rawList.mapNotNull { info ->
                    val name = info.fileName
                    if (name == "." || name == ".." || name.startsWith(".")) return@mapNotNull null
                    val isDir = EnumWithValue.EnumUtils.isSet(
                        info.fileAttributes,
                        FileAttributes.FILE_ATTRIBUTE_DIRECTORY
                    )
                    val childPath = if (target.smbPath.isBlank()) name else "${target.smbPath}\\$name"
                    RemoteDirectoryItem(
                        name = name,
                        fullPathOrUrl = childPath.replace('\\', '/'),
                        isDirectory = isDir,
                        sizeBytes = info.endOfFile
                    )
                }.sortedWith(
                    compareByDescending<RemoteDirectoryItem> { it.isDirectory }
                        .thenComparator { a, b -> NaturalSort.compare(a.name, b.name) }
                )
            }
        }
    }

    suspend fun readFileBytes(
        host: String,
        port: Int,
        shareName: String,
        filePath: String,
        username: String,
        password: String,
        dialect: SmbDialectOption
    ): ByteArray = withContext(Dispatchers.IO) {
        executeWithSmbShare(host, port, shareName, filePath, username, password, dialect) { share, target ->
            val file = share.openFile(
                target.smbPath,
                EnumSet.of(AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            )
            file.use { f ->
                f.inputStream.use { it.readBytes() }
            }
        }
    }

    suspend fun downloadFile(
        host: String,
        port: Int,
        shareName: String,
        filePath: String,
        username: String,
        password: String,
        dialect: SmbDialectOption,
        destFile: File,
        onProgress: (Long, Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            executeWithSmbShare(host, port, shareName, filePath, username, password, dialect) { share, target ->
                val fileInfo = share.getFileInformation(target.smbPath).standardInformation
                val totalBytes = fileInfo.endOfFile
                val file = share.openFile(
                    target.smbPath,
                    EnumSet.of(AccessMask.GENERIC_READ),
                    null,
                    SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OPEN,
                    null
                )
                file.use { f ->
                    val tmp = File(destFile.parentFile, "${destFile.name}.part")
                    f.inputStream.use { input ->
                        FileOutputStream(tmp).use { out ->
                            val buffer = ByteArray(32 * 1024)
                            var copied = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                out.write(buffer, 0, read)
                                copied += read
                                onProgress(copied, totalBytes)
                            }
                        }
                    }
                    if (destFile.exists()) destFile.delete()
                    tmp.renameTo(destFile)
                    destFile
                }
            }
        }
    }

    /**
     * Returns true if path exists on share, false if share explicitly reports NotFound,
     * or null if server/network is currently unreachable.
     */
    suspend fun checkExists(
        host: String,
        port: Int,
        shareName: String,
        path: String,
        username: String,
        password: String,
        dialect: SmbDialectOption
    ): Boolean? = withContext(Dispatchers.IO) {
        try {
            executeWithSmbShare(host, port, shareName, path, username, password, dialect) { share, target ->
                if (target.smbPath.isBlank()) true
                else share.fileExists(target.smbPath) || share.folderExists(target.smbPath)
            }
        } catch (e: IllegalStateException) {
            val msg = e.message.orEmpty()
            if (msg.contains("找不到子目录或文件")) false else null
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun openSeekableSource(
        host: String,
        port: Int,
        shareName: String,
        filePath: String,
        username: String,
        password: String,
        dialect: SmbDialectOption
    ): Result<SeekableByteSource> = withContext(Dispatchers.IO) {
        runCatching {
            val target = resolveTarget(host, port, shareName, filePath)
            val dialectAttempts = if (dialect == SmbDialectOption.AUTO_SMB3_1_1) {
                listOf(SmbDialectOption.AUTO_SMB3_1_1, SmbDialectOption.SMB_2_1)
            } else {
                listOf(dialect)
            }
            val authContexts = createAuthContexts(username, password)

            var lastError: Throwable? = null
            for (dialectTry in dialectAttempts) {
                for (authCtx in authContexts) {
                    var smbClient: SMBClient? = null
                    try {
                        smbClient = SMBClient(buildConfig(target.host, dialectTry))
                        val conn = smbClient.connect(target.host, target.port)
                        val sess = conn.authenticate(authCtx)
                        val share = sess.connectShare(target.shareName) as? DiskShare
                            ?: error("共享「${target.shareName}」不是磁盘共享目录")
                        val fileSize = share.getFileInformation(target.smbPath).standardInformation.endOfFile
                        val smbFile = share.openFile(
                            target.smbPath,
                            EnumSet.of(AccessMask.GENERIC_READ),
                            null,
                            SMB2ShareAccess.ALL,
                            SMB2CreateDisposition.FILE_OPEN,
                            null
                        )
                        return@runCatching SmbSeekableByteSource(
                            size = fileSize,
                            initialClient = smbClient,
                            initialConn = conn,
                            initialSession = sess,
                            initialShare = share,
                            initialFile = smbFile,
                            reconnect = {
                                val c = SMBClient(buildConfig(target.host, dialectTry))
                                val cn = c.connect(target.host, target.port)
                                val ss = cn.authenticate(authCtx)
                                val sh = ss.connectShare(target.shareName) as DiskShare
                                val fl = sh.openFile(
                                    target.smbPath,
                                    EnumSet.of(AccessMask.GENERIC_READ),
                                    null,
                                    SMB2ShareAccess.ALL,
                                    SMB2CreateDisposition.FILE_OPEN,
                                    null
                                )
                                SmbHandleBundle(c, cn, ss, sh, fl)
                            }
                        )
                    } catch (e: Throwable) {
                        lastError = e
                        runCatching { smbClient?.close() }
                    }
                }
            }
            throw translateSmbError(target, lastError)
        }
    }

    private data class SmbHandleBundle(
        val client: SMBClient,
        val connection: com.hierynomus.smbj.connection.Connection,
        val session: com.hierynomus.smbj.session.Session,
        val share: DiskShare,
        val file: com.hierynomus.smbj.share.File
    ) {
        fun closeQuietly() {
            runCatching { file.close() }
            runCatching { share.close() }
            runCatching { session.close() }
            runCatching { connection.close() }
            runCatching { client.close() }
        }
    }

    private class SmbSeekableByteSource(
        override val size: Long,
        initialClient: SMBClient,
        initialConn: com.hierynomus.smbj.connection.Connection,
        initialSession: com.hierynomus.smbj.session.Session,
        initialShare: DiskShare,
        initialFile: com.hierynomus.smbj.share.File,
        private val reconnect: () -> SmbHandleBundle
    ) : SeekableByteSource {
        private val lock = Any()
        private var handles: SmbHandleBundle? = SmbHandleBundle(
            initialClient, initialConn, initialSession, initialShare, initialFile
        )

        override suspend fun readRange(offset: Long, length: Int): ByteArray = withContext(Dispatchers.IO) {
            if (length <= 0 || offset >= size) return@withContext ByteArray(0)
            val toRead = minOf(length.toLong(), size - offset).toInt()
            synchronized(lock) {
                try {
                    readFromCurrentHandles(offset, toRead)
                } catch (_: Throwable) {
                    handles?.closeQuietly()
                    handles = reconnect()
                    readFromCurrentHandles(offset, toRead)
                }
            }
        }

        private fun readFromCurrentHandles(offset: Long, toRead: Int): ByteArray {
            val active = handles ?: error("SMB 会话已关闭")
            val out = ByteArray(toRead)
            var total = 0
            while (total < toRead) {
                val chunkSize = minOf(toRead - total, 256 * 1024)
                val chunk = ByteArray(chunkSize)
                val n = active.file.read(chunk, offset + total)
                if (n <= 0) break
                System.arraycopy(chunk, 0, out, total, n)
                total += n
            }
            return if (total == toRead) out else out.copyOf(total)
        }

        override fun close() {
            synchronized(lock) {
                handles?.closeQuietly()
                handles = null
            }
        }
    }
}
