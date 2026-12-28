import type { ModuleName } from "../../auth/modules";
import type { DashboardGlances } from "../../types/dashboard";
import type { CashflowService } from "../cashflow";
import type { FinanceService } from "../finance";
import type { MinecraftService } from "../minecraft";
import type { MinorService } from "../minor";
import type { MoviesService } from "../movies";
import type { PulseService } from "../pulse";
import type { ResumeService } from "../resume";
import type { TodoService } from "../todo";
import type { WorkoutService } from "../workout";
import { DashboardLayouts } from "./dashboard-layout";
import { DashboardLibrary } from "./dashboard-library";
import { DashboardMoney } from "./dashboard-money";
import { DashboardPhotoLibrary } from "./dashboard-photos";
import { DashboardPlanning } from "./dashboard-planning";
import { DashboardSystem } from "./dashboard-system";

export interface DashboardSources {
  todo: TodoService;
  workout: WorkoutService;
  minor: MinorService;
  finance: FinanceService;
  cashflow: CashflowService;
  movies: MoviesService;
  resume: ResumeService;
  minecraft: MinecraftService;
  pulse: PulseService;
}

export class DashboardService {
  readonly planning: DashboardPlanning;
  readonly money: DashboardMoney;
  readonly library: DashboardLibrary;
  readonly system: DashboardSystem;
  readonly photos = new DashboardPhotoLibrary();
  readonly layouts = new DashboardLayouts();

  constructor(sources: DashboardSources) {
    this.planning = new DashboardPlanning(sources.todo, sources.workout, sources.minor);
    this.money = new DashboardMoney(sources.finance, sources.cashflow);
    this.library = new DashboardLibrary(sources.movies, sources.resume);
    this.system = new DashboardSystem(sources.minecraft, sources.pulse);
  }

  glances(userId: number, modules: string[], now: Date = new Date()): DashboardGlances {
    const has = (module: ModuleName) => modules.includes(module);
    const read = <T>(allowed: boolean, name: string, load: () => T): T | undefined => {
      if (!allowed) return undefined;
      try {
        return load();
      } catch (error) {
        console.error(`[Dashboard] ${name} glance failed:`, error);
        return undefined;
      }
    };
    return {
      todo: read(has("todo"), "todo", () => this.planning.todo(userId, now)),
      workout: read(has("workout"), "workout", () => this.planning.workout(userId, now)),
      minor: read(has("minor"), "minor", () => this.planning.minor(userId, now)),
      finance: read(has("finance"), "finance", () => this.money.finance(userId, now)),
      cashflow: read(has("cashflow"), "cashflow", () => this.money.cashflow(userId, now)),
      lists: read(has("lists"), "lists", () => this.library.lists(userId)),
      movies: read(has("movies"), "movies", () => this.library.movies(userId)),
      recipes: read(has("recipes"), "recipes", () => this.library.recipes(userId, now)),
      resume: read(has("resume"), "resume", () => this.library.resume(userId)),
      minecraft: read(has("minecraft") || has("minecraft:monitor"), "minecraft", () =>
        this.system.minecraft(userId, has("minecraft")),
      ),
      pulse: read(has("pulse"), "pulse", () => this.system.pulse()),
      photos: read(has("photos"), "photos", () => this.photos.glance(userId)),
    };
  }
}
