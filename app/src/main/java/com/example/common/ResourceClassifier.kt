package com.example.common

/**
 * Classifies HTTP exchanges into Burp Suite-style resource categories
 * for filtering, visual badges, and toggling static/background resources.
 */
enum class ResourceCategory(
    val labelEn: String,
    val labelAr: String,
    val isStaticOrBackground: Boolean
) {
    DOCUMENT("Document", "مستند", false),
    API_XHR("API / XHR", "API / XHR", false),
    SCRIPT("JS", "JS", true),
    STYLESHEET("CSS", "CSS", true),
    IMAGE("Image", "صورة", true),
    FAVICON("Favicon", "أيقونة", true),
    FONT("Font", "خط", true),
    MEDIA("Media", "وسائط", true),
    OTHER("Other", "أخرى", false)
}

object ResourceClassifier {

    private val SCRIPT_EXT = setOf("js", "mjs", "cjs", "jsx", "ts", "tsx", "map")
    private val STYLE_EXT = setOf("css", "scss", "sass", "less")
    private val IMAGE_EXT = setOf("png", "jpg", "jpeg", "gif", "webp", "svg", "bmp", "avif", "tif", "tiff")
    private val FONT_EXT = setOf("woff", "woff2", "ttf", "otf", "eot")
    private val MEDIA_EXT = setOf("mp4", "webm", "ogg", "mp3", "wav", "m4a", "m3u8", "ts", "aac", "flac", "mov")
    private val DOC_EXT = setOf("html", "htm", "xhtml", "php", "asp", "aspx", "jsp")

    fun classify(
        url: String,
        path: String = "",
        contentType: String = "",
        requestHeaders: String = ""
    ): ResourceCategory {
        val cleanPath = (path.ifBlank {
            url.substringAfter("://", url).substringAfter("/", "")
        }).substringBefore('?').substringBefore('#').lowercase()

        val lastSegment = cleanPath.substringAfterLast('/')
        val ext = if ('.' in lastSegment) lastSegment.substringAfterLast('.') else ""
        val ct = shortMime(contentType)
        val headersLower = requestHeaders.lowercase()

        // Favicon detection first (browsers often request it with empty/image Content-Type)
        if (lastSegment == "favicon.ico" || lastSegment.startsWith("favicon") ||
            cleanPath.contains("/favicon") || ext == "ico" ||
            ct.contains("icon") || ct.contains("x-icon") || ct.contains("vnd.microsoft.icon")
        ) {
            return ResourceCategory.FAVICON
        }

        // Fonts
        if (ext in FONT_EXT || ct.startsWith("font/") || ct.contains("woff") ||
            ct.contains("font-ttf") || ct.contains("font-otf") || ct.contains("opentype")
        ) {
            return ResourceCategory.FONT
        }

        // Scripts
        if (ext in SCRIPT_EXT || ct.contains("javascript") || ct.contains("ecmascript") ||
            headersLower.contains("sec-fetch-dest: script")
        ) {
            return ResourceCategory.SCRIPT
        }

        // Stylesheets
        if (ext in STYLE_EXT || ct == "text/css" ||
            headersLower.contains("sec-fetch-dest: style")
        ) {
            return ResourceCategory.STYLESHEET
        }

        // Images
        if (ext in IMAGE_EXT || ct.startsWith("image/") ||
            headersLower.contains("sec-fetch-dest: image")
        ) {
            return ResourceCategory.IMAGE
        }

        // Media
        if (ext in MEDIA_EXT || ct.startsWith("video/") || ct.startsWith("audio/") ||
            ct == "application/vnd.apple.mpegurl" ||
            headersLower.contains("sec-fetch-dest: video") ||
            headersLower.contains("sec-fetch-dest: audio")
        ) {
            return ResourceCategory.MEDIA
        }

        // API / XHR
        val isAjaxHeader = headersLower.contains("x-requested-with: xmlhttprequest") ||
            headersLower.contains("sec-fetch-mode: cors") && (ct.isEmpty() || ct.contains("json") || ct.contains("xml"))
        if (ct == "application/json" || ct.endsWith("+json") || ct == "application/xml" ||
            ct == "text/xml" || ct.endsWith("+xml") || ct == "application/graphql" ||
            ct == "application/x-www-form-urlencoded" ||
            cleanPath.startsWith("/api/") || cleanPath.contains("/graphql") ||
            cleanPath.contains("/status") && url.contains("callback", ignoreCase = true) ||
            isAjaxHeader
        ) {
            return ResourceCategory.API_XHR
        }

        // Documents (HTML / XHTML / navigation requests)
        if (ct == "text/html" || ct == "application/xhtml+xml" ||
            ext in DOC_EXT ||
            headersLower.contains("sec-fetch-dest: document") ||
            headersLower.contains("accept: text/html") ||
            (cleanPath.isEmpty() || cleanPath == "/") && ct.isEmpty()
        ) {
            return ResourceCategory.DOCUMENT
        }

        return ResourceCategory.OTHER
    }

    /**
     * Normalizes a raw Content-Type header (e.g. "text/html; charset=UTF-8") into lowercase MIME type ("text/html").
     */
    fun shortMime(contentType: String): String {
        return contentType.substringBefore(';').trim().lowercase()
    }
}
