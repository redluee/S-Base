import { endSessionsOf, hashPassword } from "../auth";
import { eq } from "drizzle-orm";
import db from "../db/client";
import { users, usermodulepermissions, modules } from "../db/schema";
import { handleError, findUser } from "./user-manager-shared";

export async function listUsers() {
  try {
    const allUsers = db
      .select({ userId: users.userId, username: users.username, email: users.email })
      .from(users)
      .all();
    console.log("\nGebruikers in database:");
    if (allUsers.length === 0) {
      console.log("  (Geen gebruikers gevonden)");
      return;
    }
    for (const u of allUsers) {
      console.log(`  ID: ${u.userId} | Gebruikersnaam: ${u.username}${u.email ? ` | Email: ${u.email}` : ""}`);
    }
  } catch (error) {
    handleError(`Er is een fout opgetreden bij het ophalen van gebruikers: ${error}`);
  }
}

type ModuleRow = typeof modules.$inferSelect;

export function selectModules(allModules: ModuleRow[], selection?: string[]): ModuleRow[] {
  const wanted = new Set(selection?.map((entry) => entry.trim().toLowerCase()).filter(Boolean));
  if (!selection || wanted.has("all")) return allModules;
  return allModules.filter((m) =>
    [m.moduleName, m.moduleAlias ?? "", String(m.moduleId)].some((name) => wanted.has(name.toLowerCase())),
  );
}

export async function createUser(username: string, passwordPlain: string, email?: string, moduleSelection?: string[]) {
  try {
    const existingUser = db.select().from(users).where(eq(users.username, username)).get();

    if (existingUser) {
      handleError(`Fout: Gebruiker met de naam '${username}' bestaat al.`);
      return;
    }

    if (email) {
      const existingEmail = db.select().from(users).where(eq(users.email, email)).get();

      if (existingEmail) {
        handleError(`Fout: Gebruiker met e-mailadres '${email}' bestaat al.`);
        return;
      }
    }

    const passwordHash = await hashPassword(passwordPlain);

    const result = db
      .insert(users)
      .values({
        username,
        pswdHash: passwordHash,
        email: email || null,
      })
      .returning({ insertedId: users.userId })
      .get();

    if (!result) {
      handleError("Fout: Kon de gebruiker niet toevoegen aan de database.");
      return;
    }

    const userId = result.insertedId;
    console.log(`Gebruiker '${username}'${email ? ` (${email})` : ""} succesvol aangemaakt met ID: ${userId}`);

    const allModules = db.select().from(modules).all();

    const targetModules = selectModules(allModules, moduleSelection);
    if (targetModules.length > 0) {
      db.insert(usermodulepermissions)
        .values(targetModules.map(({ moduleId }) => ({ userId, moduleId })))
        .run();
      console.log(`Rechten voor modules (${targetModules.map((m) => m.moduleName).join(", ")}) toegekend.`);
    } else {
      console.log("Geen module-rechten toegekend.");
    }
  } catch (error) {
    handleError(`Er is een fout opgetreden bij het aanmaken van de gebruiker: ${error}`);
  }
}

export async function deleteUser(identifier: string) {
  try {
    const user = findUser(identifier);

    if (!user) {
      handleError(`Fout: Gebruiker '${identifier}' bestaat niet.`);
      return;
    }

    db.delete(users).where(eq(users.userId, user.userId)).run();

    console.log(
      `Gebruiker '${user.username}' (ID: ${user.userId}) en al diens permissies/sessies zijn succesvol verwijderd.`,
    );
  } catch (error) {
    handleError(`Er is een fout opgetreden bij het verwijderen van de gebruiker: ${error}`);
  }
}

export async function changePassword(identifier: string, passwordPlain: string) {
  try {
    const user = findUser(identifier);

    if (!user) {
      handleError(`Fout: Gebruiker '${identifier}' bestaat niet.`);
      return;
    }

    const passwordHash = await hashPassword(passwordPlain);

    db.update(users).set({ pswdHash: passwordHash }).where(eq(users.userId, user.userId)).run();
    endSessionsOf(user.userId);

    console.log(
      `Wachtwoord voor gebruiker '${user.username}' (ID: ${user.userId}) is succesvol gewijzigd. Alle bestaande sessies zijn beëindigd.`,
    );
  } catch (error) {
    handleError(`Er is een fout opgetreden bij het wijzigen van het wachtwoord: ${error}`);
  }
}

export async function setPaused(identifier: string, paused: boolean) {
  try {
    const user = findUser(identifier);

    if (!user) {
      handleError(`Fout: Gebruiker '${identifier}' bestaat niet.`);
      return;
    }

    db.update(users)
      .set({ isPaused: paused ? 1 : 0 })
      .where(eq(users.userId, user.userId))
      .run();
    if (paused) endSessionsOf(user.userId);

    console.log(`Gebruiker '${user.username}' (ID: ${user.userId}) is ${paused ? "gepauzeerd" : "weer actief"}.`);
  } catch (error) {
    handleError(`Er is een fout opgetreden bij het wijzigen van de status: ${error}`);
  }
}

export async function renameUser(identifier: string, newUsername: string) {
  try {
    const user = findUser(identifier);

    if (!user) {
      handleError(`Fout: Gebruiker '${identifier}' bestaat niet.`);
      return;
    }

    if (user.username === newUsername) {
      console.log(`Gebruiker '${user.username}' (ID: ${user.userId}) heeft al de gebruikersnaam '${newUsername}'.`);
      return;
    }

    const existingNewUser = db.select().from(users).where(eq(users.username, newUsername)).get();

    if (existingNewUser && existingNewUser.userId !== user.userId) {
      handleError(`Fout: Een gebruiker met de naam '${newUsername}' bestaat al.`);
      return;
    }

    const oldName = user.username;

    db.update(users).set({ username: newUsername }).where(eq(users.userId, user.userId)).run();

    console.log(
      `Gebruiker '${oldName}' (ID: ${user.userId}) is succesvol hernoemd naar '${newUsername}'. Alle gekoppelde gegevens en permissies blijven behouden.`,
    );
  } catch (error) {
    handleError(`Er is een fout opgetreden bij het hernoemen van de gebruiker: ${error}`);
  }
}

export async function setEmail(identifier: string, email: string) {
  try {
    const user = findUser(identifier);

    if (!user) {
      handleError(`Fout: Gebruiker '${identifier}' bestaat niet.`);
      return;
    }

    const trimmedEmail = email ? email.trim() : "";

    if (trimmedEmail) {
      const existingEmail = db.select().from(users).where(eq(users.email, trimmedEmail)).get();

      if (existingEmail && existingEmail.userId !== user.userId) {
        handleError(`Fout: Een gebruiker met e-mailadres '${trimmedEmail}' bestaat al.`);
        return;
      }
    }

    db.update(users)
      .set({ email: trimmedEmail.length > 0 ? trimmedEmail : null })
      .where(eq(users.userId, user.userId))
      .run();

    console.log(
      `E-mailadres voor gebruiker '${user.username}' (ID: ${user.userId}) is succesvol gewijzigd naar '${trimmedEmail || "(geen)"}'.`,
    );
  } catch (error) {
    handleError(`Er is een fout opgetreden bij het instellen van het e-mailadres: ${error}`);
  }
}
