package cc.vastsea.zrll.invokemobileui.invoke

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import io.ktor.utils.io.readBuffer
import kotlinx.io.readByteArray
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class ServerAddress(val value: String, val local: Boolean) {
    val host: String get() = Url(value).host

    companion object {
        fun parse(input: String): ServerAddress {
            val text = input.trim().trimEnd('/')
            require(text.isNotEmpty() && text.none { it.isWhitespace() || it == '\\' }) {
                "Enter a server address, including its port if needed."
            }
            val endpoint = if ("://" in text) text else "https://$text"
            val url = try {
                Url(endpoint)
            } catch (_: IllegalArgumentException) {
                throw IllegalArgumentException("Enter a valid server address.")
            }
            require(url.host.isNotBlank() && url.user == null && url.password == null &&
                url.parameters.isEmpty() && '?' !in text && '#' !in text &&
                url.protocol in setOf(URLProtocol.HTTP, URLProtocol.HTTPS)
            ) { "Use an HTTP or HTTPS server address without credentials, a query, or a fragment." }
            val local = isLocalHost(url.host)
            require(url.protocol == URLProtocol.HTTPS || local) { "Remote connections require HTTPS." }
            return ServerAddress(url.toString().trimEnd('/'), local)
        }
    }
}

private fun isLocalHost(value: String): Boolean {
    val host = value.trim('[', ']').lowercase().trimEnd('.')
    if (host == "localhost" || host.endsWith(".local") || host == "::1") return true
    if (':' in host) return host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80:")
    val ip = host.split('.').mapNotNull(String::toIntOrNull)
    if (ip.size != 4 || ip.any { it !in 0..255 } || host.split('.').any { it.toIntOrNull() == null }) {
        return false
    }
    return ip[0] == 10 || ip[0] == 127 ||
        (ip[0] == 192 && ip[1] == 168) ||
        (ip[0] == 172 && ip[1] in 16..31) ||
        (ip[0] == 169 && ip[1] == 254)
}

@Serializable
internal data class ServerConnection(val address: ServerAddress, val version: String, val token: String? = null) {
    override fun toString(): String = "ServerConnection(${address.host}, InvokeAI $version)"
}

internal data class ServerCheck(val address: ServerAddress, val version: String, val needsLogin: Boolean)

@Serializable
internal data class Project(@SerialName("project_id") val id: String, val name: String)

@Serializable
internal data class Board(
    @SerialName("board_id") val id: String,
    @SerialName("board_name") val name: String,
    @SerialName("project_id") val projectId: String? = null,
    @SerialName("is_inbox") val isInbox: Boolean = false,
)

@Serializable
internal data class GalleryImage(
    @SerialName("image_name") val name: String,
    val width: Int,
    val height: Int,
)

@Serializable
internal data class ImagePage(val items: List<GalleryImage>, val total: Int)

internal data class ImageFile(val bytes: ByteArray, val mimeType: String)

internal class ServerFailure(val status: Int) : Exception()

@Serializable private data class VersionDto(val version: String)
@Serializable private data class AuthDto(
    @SerialName("multiuser_enabled") val enabled: Boolean,
    @SerialName("setup_required") val setupRequired: Boolean,
)
@Serializable private data class LoginDto(
    val email: String,
    val password: String,
    @SerialName("remember_me") val remember: Boolean,
)
@Serializable private data class TokenDto(val token: String)

internal val invokeJson = Json { ignoreUnknownKeys = true }

internal class InvokeApi(private val client: HttpClient) {
    suspend fun check(address: ServerAddress): ServerCheck {
        val version = get<VersionDto>(address, "api/v1/app/version").version
        require(version.substringBefore('.') == "7") {
            "InvokeAI $version is incompatible. This client supports InvokeAI 7."
        }
        val auth = get<AuthDto>(address, "api/v1/auth/status")
        require(!auth.setupRequired) { "Finish server setup in InvokeAI before connecting." }
        return ServerCheck(address, version, auth.enabled)
    }

    suspend fun login(server: ServerCheck, email: String, password: String, remember: Boolean): ServerConnection {
        val response = client.post(server.address.route("api/v1/auth/login")) {
            contentType(ContentType.Application.Json)
            setBody(invokeJson.encodeToString(LoginDto(email, password, remember)))
        }.checked()
        val token = invokeJson.decodeFromString<TokenDto>(response.bodyAsText()).token
        return ServerConnection(server.address, server.version, token)
    }

    suspend fun projects(connection: ServerConnection): List<Project> =
        get(connection.address, "api/v1/projects/", connection.token)

    suspend fun boards(connection: ServerConnection, project: Project): List<Board> =
        get<List<Board>>(connection.address, "api/v1/boards/?all=true", connection.token)
            .filter { it.projectId == project.id }
            .sortedWith(compareByDescending<Board> { it.isInbox }.thenBy { it.name.lowercase() })

    suspend fun createProject(connection: ServerConnection, name: String): Project {
        val response = client.post(connection.address.route("api/v1/projects/")) {
            connection.token?.let { bearerAuth(it) }
            contentType(ContentType.Application.Json)
            setBody(newProjectRequest(name).toString())
        }.checked()
        return invokeJson.decodeFromString(response.bodyAsText())
    }

    suspend fun createBoard(connection: ServerConnection, project: Project, name: String): Board {
        val response = client.post(connection.address.route("api/v1/boards/")) {
            connection.token?.let { bearerAuth(it) }
            parameter("project_id", project.id)
            parameter("board_name", name)
        }.checked()
        return invokeJson.decodeFromString(response.bodyAsText())
    }

    suspend fun images(connection: ServerConnection, board: Board, offset: Int): ImagePage =
        get(connection.address, "api/v1/images/?board_id=${board.id.encodeURLPathPart()}" +
            "&offset=$offset&limit=24&is_intermediate=false", connection.token)

    suspend fun image(connection: ServerConnection, name: String, thumbnail: Boolean): ImageFile {
        val path = "api/v1/images/i/${name.encodeURLPathPart()}/" + if (thumbnail) "thumbnail" else "full"
        val limit = if (thumbnail) 4L * 1024 * 1024 else 48L * 1024 * 1024
        return client.prepareGet(connection.address.route(path)) {
            connection.token?.let { bearerAuth(it) }
        }.execute { response ->
            response.checked()
            val type = response.contentType()?.withoutParameters()?.toString().orEmpty()
            require(type in setOf("image/png", "image/webp", "image/jpeg", "image/gif")) {
                "The server returned an unsupported image format."
            }
            val bytes = response.bodyAsChannel().readBuffer(limit + 1).readByteArray()
            require(bytes.isNotEmpty() && bytes.size <= limit) { "The image is unavailable or too large." }
            ImageFile(bytes, type)
        }
    }

    private suspend inline fun <reified T> get(address: ServerAddress, path: String, token: String? = null): T {
        val response = client.get(address.route(path)) { token?.let { bearerAuth(it) } }.checked()
        return invokeJson.decodeFromString(response.bodyAsText())
    }
}

private fun ServerAddress.route(path: String): String = "$value/$path"

private fun HttpResponse.checked(): HttpResponse {
    if (!status.isSuccess()) throw ServerFailure(status.value)
    return this
}

internal fun connectionError(error: Exception, duringLogin: Boolean = false): String = when (error) {
    is ServerFailure -> when (error.status) {
        HttpStatusCode.Unauthorized.value -> if (duringLogin) "Check your email and password." else "Sign in again to continue."
        HttpStatusCode.Forbidden.value -> "This account does not have access."
        HttpStatusCode.NotFound.value -> "This address does not expose the requested InvokeAI endpoint."
        in 300..399 -> "Enter the server’s final address. Redirects are blocked."
        else -> "InvokeAI returned HTTP ${error.status}. Try again."
    }
    is kotlinx.serialization.SerializationException -> "The server returned an incompatible InvokeAI response."
    is IllegalArgumentException -> error.message ?: "Check your server address."
    else -> "The server could not be reached. Check the address and your network."
}

internal fun createHttpClient(): HttpClient = HttpClient {
    followRedirects = false
    install(HttpTimeout) {
        connectTimeoutMillis = 8_000
        socketTimeoutMillis = 20_000
        requestTimeoutMillis = 40_000
    }
}
