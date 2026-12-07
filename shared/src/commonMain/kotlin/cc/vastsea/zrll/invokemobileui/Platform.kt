package cc.vastsea.zrll.invokemobileui

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
