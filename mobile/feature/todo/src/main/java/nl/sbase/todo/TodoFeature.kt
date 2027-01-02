package nl.sbase.todo

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import nl.sbase.core.app.Core
import nl.sbase.core.app.Feature
import nl.sbase.core.store.Doc

class TodoFeature : Feature {
    override val id = "todo"

    override fun NavGraphBuilder.screens(core: Core) {
        composable("/todo?add={add}&text={text}&task={task}", listOf(optional("add"), optional("text"), optional("task"))) { entry ->
            val arguments = entry.arguments
            TodoScreen(
                openTask = arguments?.getString("task")?.toLongOrNull(),
                add = arguments?.getString("add") in setOf("1", "true"),
                text = arguments?.getString("text").orEmpty(),
            )
        }
        composable("/todo/history?category={category}&project={project}", listOf(optional("category"), optional("project"))) { entry ->
            val arguments = entry.arguments
            HistoryScreen(Selection(arguments?.getString("category")?.toLongOrNull(), arguments?.getString("project")?.toLongOrNull()))
        }
        composable("/todo/categories") { TodoScreen(manage = Managing.List) }
        composable("/todo/categories/new") { TodoScreen(manage = Managing.New) }
        composable("/todo/categories/{id}") { entry ->
            TodoScreen(manage = entry.arguments?.getString("id")?.toLongOrNull()?.let(Managing::Edit) ?: Managing.List)
        }
    }

    private fun optional(name: String) = navArgument(name) {
        type = NavType.StringType
        nullable = true
        defaultValue = null
    }

    override fun prefetch(): List<Doc<*>> = listOf(TodoDocs.snapshot, TodoDocs.history(), TodoDocs.pulse())
}
