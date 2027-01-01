package space.manus.kinodom

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPFile
import java.io.IOException
import java.io.InputStream
import java.net.URLEncoder

data class FtpServer(
    val name: String,
    val host: String,
    val port: Int,
    val user: String,
    val pass: String
)

data class FtpEntry(
    val name: String,
    val path: String,
    val dir: Boolean,
    val size: Long
)

object FtpCatalog {
    val servers = listOf(
        FtpServer("WHY2025 (кино)", "151.217.181.231", 21, "why", "why2025"),
        FtpServer("Random Stuff", "151.217.176.28", 21, "anonymous", "anon@"),
        FtpServer("Yolocation", "ftp.yolocation.nl", 21, "anonymous", "anon@"),
        FtpServer("Yolocation 24", "151.217.191.250", 21, "anonymous", "anon@"),
        FtpServer("Фильмы 87.240.58.130", "87.240.58.130", 21, "anonymous", "anon@"),
        FtpServer("Аниме/ужасы 213.148", "213.148.30.212", 21, "anonymous", "anon@"),
        FtpServer("Игры/фильмы 85.30", "85.30.192.39", 21, "anonymous", "anon@"),
        FtpServer("Tuapse Media", "ftp.tuapse.ru", 21, "anonymous", "anon@"),
        FtpServer("RootShell", "ftp.goodies.rootshell.ru", 21, "anonymous", "anon@"),
        FtpServer("Iskratelecom", "dyor.iskratelecom.ru", 21, "anonymous", "anon@"),
        FtpServer("StarTrek FTP", "ftp.startrekftp.ru", 21, "anonymous", "anon@"),
        FtpServer("Кино-архив 37.17", "37.17.34.21", 8882, "Films", "j9W8B8Hx"),
        FtpServer("DVD 80.87.145.35", "80.87.145.35", 21, "totaldvd", "uGRInDB2"),
        FtpServer("FinalMov", "202.207.240.119", 21, "finalmov", "finalmov"),
        FtpServer("Archive 219.157", "219.157.126.10", 21, "anonymous", "anon@"),
        FtpServer("Archive 202.102", "202.102.234.88", 21, "anonymous", "anon@"),
        FtpServer("Wolf2000", "ftp.wolf2000.com", 21, "down", "fox**fox**down"),
        FtpServer("Funet", "ftp.funet.fi", 21, "anonymous", "anon@"),
        FtpServer("Lysator", "ftp.lysator.liu.se", 21, "anonymous", "anon@"),
        FtpServer("NLUUG", "ftp.nluug.nl", 21, "anonymous", "anon@"),
        FtpServer("ICM Польша", "ftp.icm.edu.pl", 21, "anonymous", "anon@")
    )

    val videoExt = setOf(
        "mp4", "mkv", "avi", "webm", "m4v", "mov", "mpg", "mpeg",
        "ts", "m2ts", "wmv", "flv", "ogv", "m3u8"
    )

    fun connect(server: FtpServer): FTPClient {
        val client = FTPClient()
        client.connectTimeout = 12000
        client.defaultTimeout = 20000
        client.controlEncoding = "UTF-8"
        client.autodetectUTF8 = true
        client.connect(server.host, server.port)
        client.soTimeout = 20000
        val user = server.user.ifBlank { "anonymous" }
        val pass = server.pass.ifBlank { "anon@" }
        if (!client.login(user, pass)) {
            val reply = client.replyString?.trim().orEmpty()
            client.disconnect()
            throw IOException("Вход отклонён. $reply")
        }
        client.enterLocalPassiveMode()
        client.setFileType(FTP.BINARY_FILE_TYPE)
        return client
    }

    fun list(server: FtpServer, path: String): List<FtpEntry> {
        val client = connect(server)
        try {
            val dir = if (path.isBlank()) "/" else path
            var files = client.listFiles(dir)
            if (files == null || files.isEmpty()) {
                files = client.listFiles(dir.trimEnd('/').ifBlank { "/" })
            }
            if (files == null) {
                throw IOException(client.replyString?.trim() ?: "Сервер не прислал список")
            }
            return files.mapNotNull { file ->
                val name = file.name ?: return@mapNotNull null
                if (name == "." || name == "..") return@mapNotNull null
                val child = join(dir, name)
                val isDir = file.type == FTPFile.DIRECTORY_TYPE
                if (!isDir && !videoExt.contains(ext(name))) return@mapNotNull null
                FtpEntry(name, child, isDir, file.size)
            }.sortedWith(compareBy<FtpEntry> { !it.dir }.thenBy { it.name.lowercase() })
        } finally {
            runCatching { client.logout() }
            runCatching { if (client.isConnected) client.disconnect() }
        }
    }

    fun join(dir: String, name: String): String {
        val base = if (dir.endsWith("/")) dir else "$dir/"
        return base + name
    }

    fun parent(path: String): String {
        val trimmed = path.trimEnd('/')
        val i = trimmed.lastIndexOf('/')
        return if (i <= 0) "/" else trimmed.substring(0, i)
    }

    fun ext(name: String) = name.substringAfterLast('.', "").lowercase()

    fun playUri(server: FtpServer, path: String): String {
        val user = URLEncoder.encode(server.user.ifBlank { "anonymous" }, "UTF-8")
        val pass = URLEncoder.encode(server.pass, "UTF-8")
        val encoded = path.split("/").joinToString("/") { part ->
            if (part.isEmpty()) "" else URLEncoder.encode(part, "UTF-8").replace("+", "%20")
        }
        return "ftp://$user:$pass@${server.host}:${server.port}$encoded"
    }
}

class FtpDataSource : BaseDataSource(true) {
    private var input: InputStream? = null
    private var ftp: FTPClient? = null
    private var openedUri: Uri? = null
    private var bytesRemaining: Long = 0
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        openedUri = dataSpec.uri
        transferInitializing(dataSpec)
        try {
            val uri = dataSpec.uri
            val client = FTPClient()
            client.connectTimeout = 12000
            client.defaultTimeout = 25000
            client.controlEncoding = "UTF-8"
            val port = if (uri.port > 0) uri.port else 21
            client.connect(uri.host, port)
            client.soTimeout = 25000
            val info = uri.userInfo.orEmpty()
            val colon = info.indexOf(':')
            val user = Uri.decode(if (colon >= 0) info.substring(0, colon) else info).ifBlank { "anonymous" }
            val pass = Uri.decode(if (colon >= 0) info.substring(colon + 1) else "")
            if (!client.login(user, pass)) {
                throw IOException("FTP вход: ${client.replyString?.trim()}")
            }
            client.enterLocalPassiveMode()
            client.setFileType(FTP.BINARY_FILE_TYPE)
            val path = Uri.decode(uri.path ?: "/")
            if (dataSpec.position > 0) client.restartOffset = dataSpec.position
            val stream = client.retrieveFileStream(path)
                ?: throw IOException("FTP файл: ${client.replyString?.trim()}")
            ftp = client
            input = stream
            bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                dataSpec.length
            } else {
                C.LENGTH_UNSET.toLong()
            }
            opened = true
            transferStarted(dataSpec)
            return bytesRemaining
        } catch (e: Exception) {
            closeQuiet()
            throw if (e is IOException) e else IOException(e.message, e)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val max = if (bytesRemaining == C.LENGTH_UNSET.toLong()) length
        else minOf(length.toLong(), bytesRemaining).toInt()
        val read = input?.read(buffer, offset, max) ?: return C.RESULT_END_OF_INPUT
        if (read == -1) return C.RESULT_END_OF_INPUT
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) bytesRemaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = openedUri

    override fun close() {
        closeQuiet()
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    private fun closeQuiet() {
        runCatching { input?.close() }
        input = null
        runCatching { ftp?.completePendingCommand() }
        runCatching { ftp?.logout() }
        runCatching { if (ftp?.isConnected == true) ftp?.disconnect() }
        ftp = null
    }
}
