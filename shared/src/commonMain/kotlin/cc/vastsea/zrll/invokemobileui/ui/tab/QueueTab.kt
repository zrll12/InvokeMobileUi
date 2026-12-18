package cc.vastsea.zrll.invokemobileui.ui.tab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.vastsea.zrll.invokemobileui.i18n.UiMessage
import cc.vastsea.zrll.invokemobileui.i18n.stringResource
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationTask
import cc.vastsea.zrll.invokemobileui.invoke.generation.GenerationQueue
import cc.vastsea.zrll.invokemobileui.invoke.generation.QueueProblem
import cc.vastsea.zrll.invokemobileui.invoke.generation.QueueProgress
import cc.vastsea.zrll.invokemobileui.invoke.generation.QueueStatus
import cc.vastsea.zrll.invokemobileui.ui.component.FormMessage
import cc.vastsea.zrll.invokemobileui.ui.component.GalleryNotice
import cc.vastsea.zrll.invokemobileui.ui.component.QueueProgressPreview
import cc.vastsea.zrll.invokemobileui.ui.component.pageContentPadding
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalWorkspaceTabs
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGallery
import cc.vastsea.zrll.invokemobileui.ui.navigation.LocalGeneration
import cc.vastsea.zrll.invokemobileui.ui.screen.PhotoScreen
import invokemobileui.shared.generated.resources.*
import io.github.hristogochev.vortex.navigator.LocalNavigator
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.launch

internal data object QueueTab : WorkspaceTab {
    override val title get() = Res.string.queue_tab

    @Composable
    override fun Content() {
        val (_, form, queue) = LocalGeneration.current
        val gallery = LocalGallery.current
        val navigator = checkNotNull(LocalNavigator.current)
        val tabs = LocalWorkspaceTabs.current
        val scope = rememberCoroutineScope()

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = pageContentPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            queue.syncError?.let { error ->
                item {
                    GalleryNotice(error, retry = { scope.launch { queue.synchronize() } })
                }
            }
            if (queue.tasks.isEmpty() && queue.syncError == null) item {
                if (queue.loaded) GalleryNotice(UiMessage(Res.string.queue_empty))
                else GalleryNotice(UiMessage(Res.string.queue_loading), busy = true)
            }
            queue.cancelError?.let { error ->
                item { FormMessage(error, error = true) }
            }
            items(queue.tasks, key = { it.key }) { task ->
                QueueCard(
                    task = task,
                    progress = queue.progressFor(task),
                    onOpen = {
                        task.result?.let { navigator.push(PhotoScreen(it.name, it.width, it.height)) }
                    },
                    onFill = {
                        form.fill(task.parameters)
                        gallery.boards.firstOrNull { it.id == task.boardId }?.let(gallery::selectBoard)
                        tabs.select(GenerateTab)
                    },
                    retry = if (task.id == null && queue.canRetrySubmission && !queue.busy) {
                        { queue.retrySubmission() }
                    } else null,
                    cancel = if (task.id != null && task.status in GenerationQueue.CancelableStatuses) {
                        { queue.cancel(task) }
                    } else null,
                    canCancel = queue.canceling == null,
                    submitError = queue.submitError.takeIf { task.id == null },
                )
            }
        }
    }
}

@Composable
private fun QueueCard(
    task: GenerationTask,
    progress: QueueProgress?,
    onOpen: () -> Unit,
    onFill: () -> Unit,
    retry: (() -> Unit)?,
    cancel: (() -> Unit)?,
    canCancel: Boolean,
    submitError: UiMessage?,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val id = task.id
            val status = stringResource(if (id == null) Res.string.queue_waiting_receipt else task.status.label())
            Text(if (id == null) status else stringResource(Res.string.queue_item_status, id, status))
            Text(task.parameters.prompt, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${task.parameters.modelName} · ${task.parameters.dimensions.label}",
                color = COUITheme.colorScheme.labelSecondary,
            )
            if (task.status == QueueStatus.Running) QueueProgressPreview(progress)
            task.problem?.let { FormMessage(UiMessage(it.label()), error = true) }
            submitError?.let { FormMessage(it, error = true) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (task.result != null) Button(onClick = onOpen) { Text(stringResource(Res.string.open_image)) }
                if (id != null) Button(onClick = onFill) { Text(stringResource(Res.string.queue_refill)) }
                if (cancel != null) Button(onClick = cancel, enabled = canCancel) { Text(stringResource(Res.string.queue_cancel_task)) }
                if (retry != null) Button(onClick = retry) { Text(stringResource(Res.string.queue_retry_submission)) }
            }
        }
    }
}

private fun QueueStatus.label() = when (this) {
    QueueStatus.Queued -> Res.string.queue_queued
    QueueStatus.Running -> Res.string.queue_running
    QueueStatus.Completed -> Res.string.queue_completed
    QueueStatus.Failed -> Res.string.queue_failed
    QueueStatus.Canceled -> Res.string.queue_canceled
    QueueStatus.Unavailable -> Res.string.queue_unavailable
    QueueStatus.Unknown -> Res.string.queue_unknown
}

private fun QueueProblem.label() = when (this) {
    QueueProblem.Model -> Res.string.queue_model_error
    QueueProblem.Parameters -> Res.string.queue_parameter_error
    QueueProblem.Memory -> Res.string.queue_memory_error
    QueueProblem.Other -> Res.string.queue_generic_error
}
