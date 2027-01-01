package nl.sbase.app

import nl.sbase.core.app.Feature
import nl.sbase.cashflow.CashflowFeature
import nl.sbase.dashboard.DashboardFeature
import nl.sbase.finance.FinanceFeature
import nl.sbase.lists.ListsFeature
import nl.sbase.minecraft.MinecraftFeature
import nl.sbase.minor.MinorFeature
import nl.sbase.movies.MoviesFeature
import nl.sbase.photos.PhotosFeature
import nl.sbase.pulse.PulseFeature
import nl.sbase.recipes.RecipesFeature
import nl.sbase.resume.ResumeFeature
import nl.sbase.todo.TodoFeature
import nl.sbase.workout.WorkoutFeature

/** Every module that the app shows. */
val allFeatures: List<Feature> = listOf(
    DashboardFeature(),
    TodoFeature(),
    WorkoutFeature(),
    ListsFeature(),
    RecipesFeature(),
    MoviesFeature(),
    PhotosFeature(),
    FinanceFeature(),
    CashflowFeature(),
    MinorFeature(),
    ResumeFeature(),
    MinecraftFeature(),
    PulseFeature(),
)
