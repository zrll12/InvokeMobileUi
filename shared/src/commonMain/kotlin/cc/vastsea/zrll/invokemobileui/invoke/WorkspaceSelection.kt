package cc.vastsea.zrll.invokemobileui.invoke

import kotlinx.serialization.Serializable

@Serializable
internal data class WorkspaceSelection(val projectId: String, val boardId: String?)
