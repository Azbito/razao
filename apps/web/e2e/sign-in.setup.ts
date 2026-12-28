import { expect, test } from "@playwright/test";
import { ACCOUNTANT, AUDITOR, setRole } from "./support";

test("o administrador libera a equipe", async () => {
  await setRole("admin.tatui", "contador.tatui", "Contador");
  await setRole("admin.tatui", "auditor.tatui", "Auditor");
  await setRole("admin.curitiba", "contador.curitiba", "Contador");
});

for (const { user, file, role } of [
  { user: "contador.tatui", file: ACCOUNTANT, role: "Contador" },
  { user: "auditor.tatui", file: AUDITOR, role: "Auditor" },
]) {
  test(`entra como ${user}`, async ({ page }) => {
    await page.goto("/perfis");
    await expect(page).toHaveURL(/\/login\?returnTo=%2Fperfis/);
    await page.getByRole("button", { name: /^Entrar/ }).click();
    await page.locator("#username").fill(user);
    await page.locator("#password").fill("razao");
    await page.locator("#kc-login").click();
    // Volta para a página que a pessoa queria, não para a inicial.
    await expect(page).toHaveURL(/\/perfis$/);
    await expect(page.getByText(role, { exact: true })).toBeVisible();
    await page.context().storageState({ path: file });
  });
}
