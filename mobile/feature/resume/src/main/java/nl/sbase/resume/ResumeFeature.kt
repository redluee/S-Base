package nl.sbase.resume

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import nl.sbase.core.app.Core
import nl.sbase.core.app.Feature
import nl.sbase.resume.ui.EditorScreen
import nl.sbase.resume.ui.LibraryScreen
import nl.sbase.resume.ui.ProfileScreen
import nl.sbase.resume.ui.ResumesScreen

class ResumeFeature : Feature {
    override val id = MODULE

    override fun NavGraphBuilder.screens(core: Core) {
        composable("/resume") { ResumesScreen() }
        composable("/resume/profile") { ProfileScreen() }
        composable("/resume/experience") { LibraryScreen(Kind.Experience) }
        composable("/resume/education") { LibraryScreen(Kind.Education) }
        composable("/resume/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
            EditorScreen(it.arguments!!.getLong("id"))
        }
    }

    override fun prefetch() = listOf(ResumeDocs.profile, ResumeDocs.experiences, ResumeDocs.educations, ResumeDocs.resumes)
}
